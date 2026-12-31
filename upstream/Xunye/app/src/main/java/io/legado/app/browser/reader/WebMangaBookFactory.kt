package io.legado.app.browser.reader

import android.content.Context
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.addType
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonObject
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import java.security.MessageDigest
import splitties.init.appCtx

/**
 * Builds an ephemeral online image book from web-extracted image URLs
 * for [io.legado.app.ui.book.manga.ReadMangaActivity] (SPEC-011/014, SPEC-190).
 */
object WebMangaBookFactory {

    data class AnalyzeResult(
        val kind: Kind,
        val title: String,
        val images: List<String>,
        val candidates: List<WebMangaImageFilter.Candidate> = emptyList(),
        val textLen: Int,
        val imgCount: Int,
        val pageUrl: String = "",
    )

    enum class Kind { Novel, Manga, Unknown }

    // SPEC-151: GSON 反射解析 JS 结果，字段名即 JSON key，R8 混淆需显式注解。
    private data class AnalyzeDto(
        @SerializedName("kind") val kind: String? = null,
        @SerializedName("title") val title: String? = null,
        @SerializedName("textLen") val textLen: Int? = null,
        @SerializedName("imgCount") val imgCount: Int? = null,
    )

    fun parseAnalyzeResult(raw: String?): AnalyzeResult? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val json = unwrapJsString(raw) ?: return null
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val kind = when (root.get("kind")?.asString) {
                "manga" -> Kind.Manga
                "novel" -> Kind.Novel
                else -> Kind.Unknown
            }
            val candidates = parseImageCandidates(root.get("images"))
            val filtered = WebMangaImageFilter.filter(candidates)
            AnalyzeResult(
                kind = kind,
                title = root.get("title")?.asString?.trim().orEmpty().ifBlank {
                    appCtx.getString(R.string.x_web_reader_default_manga_title)
                },
                images = filtered.map { it.url },
                candidates = filtered,
                textLen = root.get("textLen")?.asInt ?: 0,
                imgCount = root.get("imgCount")?.asInt ?: filtered.size,
                pageUrl = root.get("current")?.asString.orEmpty(),
            )
        } catch (_: Throwable) {
            // Fallback for older DTO shape.
            try {
                val o = GSON.fromJsonObject<AnalyzeDto>(json).getOrNull() ?: return null
                AnalyzeResult(
                    kind = when (o.kind) {
                        "manga" -> Kind.Manga
                        "novel" -> Kind.Novel
                        else -> Kind.Unknown
                    },
                    title = o.title?.trim().orEmpty().ifBlank {
                        appCtx.getString(R.string.x_web_reader_default_manga_title)
                    },
                    images = emptyList(),
                    textLen = o.textLen ?: 0,
                    imgCount = o.imgCount ?: 0,
                )
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun parseImageCandidates(el: com.google.gson.JsonElement?): List<WebMangaImageFilter.Candidate> {
        if (el == null || !el.isJsonArray) return emptyList()
        val arr: JsonArray = el.asJsonArray
        val out = ArrayList<WebMangaImageFilter.Candidate>(arr.size())
        for (item in arr) {
            when {
                item.isJsonPrimitive && item.asJsonPrimitive.isString -> {
                    val u = item.asString.trim()
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        out += WebMangaImageFilter.Candidate(url = u)
                    }
                }
                item.isJsonObject -> {
                    val o: JsonObject = item.asJsonObject
                    val u = o.get("url")?.asString?.trim().orEmpty()
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        out += WebMangaImageFilter.Candidate(
                            url = u,
                            width = o.get("w")?.asInt ?: 0,
                            height = o.get("h")?.asInt ?: 0,
                            inPageStrip = o.get("strip")?.asBoolean == true,
                        )
                    }
                }
            }
        }
        return out
    }

    /** Prepare the current page for the reader without replacing a previously saved series. */
    fun prepareReaderUrl(
        context: Context,
        pageUrl: String,
        title: String,
        candidates: List<WebMangaImageFilter.Candidate>,
        seriesKey: String,
        tocChapters: List<WebChapterHttpFetcher.TocChapter>,
        discovery: WebChapterHttpFetcher.TocResult? = null,
    ): String {
        val absolute = candidates.map { candidate ->
            candidate.copy(url = NetworkUtils.getAbsoluteURL(pageUrl, candidate.url))
        }.filter {
            it.url.startsWith("http://") || it.url.startsWith("https://")
        }.distinctBy { it.url }
        val images = WebMangaImageFilter.filter(absolute)
        require(images.isNotEmpty()) { context.getString(R.string.x_browser_b_manga_extract_failed) }

        val identity = seriesKey.ifBlank { pageUrl }.ifBlank { title }
        val bookUrl = "browsesth-manga://" + sha1(identity).take(16)
        val draft = Book(
            bookUrl = bookUrl,
            name = title.ifBlank { context.getString(R.string.x_web_reader_default_manga_title) },
            author = context.getString(R.string.x_web_reader_author_web),
            origin = ORIGIN,
            originName = context.getString(R.string.x_web_reader_origin_browser),
            tocUrl = identity,
            coverUrl = WebMangaImageFilter.pickCoverUrl(images) ?: images.first().url,
            customIntro = pageUrl,
            durChapterTime = System.currentTimeMillis(),
            type = 0,
        ).apply { addType(BookType.image) }
        val html = WebPublicPages.imagesHtml(images.map { it.url })
        val change = WebBookStore.open(draft, pageUrl, title, tocChapters, discovery, html)
        return readerUrl(change.book, change.current.index)
    }

    internal data class ChapterMerge(val current: BookChapter, val additions: List<BookChapter>)

    // Both index and title are part of the chapter cache key. Only insert genuinely new URLs.
    internal fun mergeChapters(
        bookUrl: String,
        existing: List<BookChapter>,
        pageUrl: String,
        title: String,
        tocChapters: List<WebChapterHttpFetcher.TocChapter>,
    ): ChapterMerge {
        val byUrl = existing.associateByTo(mutableMapOf<String, BookChapter>()) {
            WebMangaImageFilter.normalizeUrl(it.url)
        }
        val additions = mutableListOf<BookChapter>()
        val firstIndex = (existing.maxOfOrNull { it.index } ?: -1) + 1
        for (chapter in buildChapterList(pageUrl, title, tocChapters)) {
            val key = WebMangaImageFilter.normalizeUrl(chapter.url)
            if (key in byUrl) continue
            val index = firstIndex + additions.size
            val entity = BookChapter(
                url = chapter.url,
                title = chapter.title.ifBlank {
                    appCtx.getString(R.string.x_web_reader_chapter_index, index + 1)
                },
                bookUrl = bookUrl,
                index = index,
            )
            byUrl[key] = entity
            additions.add(entity)
        }
        val current = existing.firstOrNull { it.url == pageUrl }
            ?: byUrl.getValue(WebMangaImageFilter.normalizeUrl(pageUrl))
        return ChapterMerge(current, additions)
    }

    // Only the launch request carries a chapter. The database and reading history use the base key.
    internal data class ReaderTarget(
        val bookUrl: String,
        val chapterIndex: Int,
        val fromChapter: Int,
        val fromPage: Int,
    ) {
        // The original request can be replayed after a tab switch or activity recreation.
        fun chapterOverride(book: Book, chapterCount: Int): Int? = chapterIndex.takeIf {
            it in 0 until chapterCount && it != book.durChapterIndex &&
                fromChapter == book.durChapterIndex && fromPage == book.durChapterPos
        }
    }

    private val targetPattern = Regex(
        """(browsesth-manga://[0-9a-f]{16})#chapter=([0-9]{1,10})&from=([0-9]{1,10})\.([0-9]{1,10})""",
    )

    internal fun readerUrl(book: Book, currentIndex: Int): String {
        if (book.durChapterIndex == currentIndex) return book.bookUrl
        return "${book.bookUrl}#chapter=$currentIndex&from=${book.durChapterIndex}.${book.durChapterPos}"
    }

    internal fun parseReaderTarget(url: String?): ReaderTarget? {
        val match = targetPattern.matchEntire(url ?: return null) ?: return null
        val (key, index, fromChapter, fromPage) = match.destructured
        return ReaderTarget(
            bookUrl = key,
            chapterIndex = index.toIntOrNull() ?: return null,
            fromChapter = fromChapter.toIntOrNull() ?: return null,
            fromPage = fromPage.toIntOrNull() ?: return null,
        )
    }

    private fun buildChapterList(
        pageUrl: String,
        title: String,
        tocChapters: List<WebChapterHttpFetcher.TocChapter>,
    ): List<WebChapterHttpFetcher.TocChapter> {
        val pageKey = WebMangaImageFilter.normalizeUrl(pageUrl)
        if (tocChapters.size < 2) {
            return listOf(
                WebChapterHttpFetcher.TocChapter(
                    title.ifBlank { appCtx.getString(R.string.x_web_reader_chapter_body) },
                    pageUrl,
                ),
            )
        }
        val normalized = tocChapters
            .map { it.copy(url = it.url.trim()) }
            .filter { it.url.startsWith("http") }
            .distinctBy { WebMangaImageFilter.normalizeUrl(it.url) }
        val hasCurrent = normalized.any {
            WebMangaImageFilter.normalizeUrl(it.url) == pageKey
        }
        return if (!hasCurrent) {
            listOf(
                WebChapterHttpFetcher.TocChapter(
                    title.ifBlank { appCtx.getString(R.string.x_web_reader_current_chapter) },
                    pageUrl,
                ),
            ) + normalized
        } else {
            // Ensure current chapter uses the exact live URL (content was saved under it).
            normalized.map {
                if (WebMangaImageFilter.normalizeUrl(it.url) == pageKey) {
                    it.copy(url = pageUrl, title = title.ifBlank { it.title })
                } else {
                    it
                }
            }
        }
    }

    private fun unwrapJsString(raw: String): String? {
        val s = raw.trim()
        if (s.startsWith("\"") && s.endsWith("\"")) {
            return try {
                GSON.fromJson(s, String::class.java)
            } catch (_: Throwable) {
                s.trim('"')
            }
        }
        return s
    }

    private fun sha1(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    const val ORIGIN = "browsesth://web-manga"
}
