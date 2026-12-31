package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.browser.reader.WebChapterHttpFetcher.TocResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/** Limits are per open / per requested chapter, never a whole-book crawl. */
internal object WebPublicPages {
    private val slots = Semaphore(3)
    private val strip = ".readerContainer,.main_img,.comic-page,.comic-reader,.manga-reader,.reading-content," +
        "#comicContent,#comicimg,#manga-reading,#readerarea,.chapter-images,.chapter-content-images,.viewer-img,.wt_viewer"
    private val junk = "nav,header,footer,aside,script,style,iframe,.ad,.ads,.advert,.banner,.comment,.comments," +
        "[class*=recommend],.related,.rank,.toolbar,.chapter-nav,.pagination,.catalog"
    private val lazyAttrs = listOf("data-original", "data-src", "data-lazy-src", "data-url", "data-echo",
        "data-lazy", "data-actualsrc", "src")
    private val multi = Regex("""更多(?:章[节節]|[话話章回])|load more chapters""", RegexOption.IGNORE_CASE)
    private val nextId = Regex("""(?i)(?:chapter|episode|cid|chapter_id|episode_no|chapterid|id|ch)""")

    private suspend fun document(base: String, url: String) = slots.withPermit {
        WebPublicHttp.document(base, url)
    }

    private suspend fun dynamic(url: String, directory: Boolean): Document? = try {
        WebReaderRenderer.render(url, directory)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun evidence(doc: Document, directory: Boolean) = WebSerial.inspect(
        doc.location(), doc.selectFirst("h1")?.text() ?: doc.title(), WebSerial.links(doc), directory,
    )

    suspend fun catalog(page: String, hint: String, anchors: Set<String>): List<TocChapter> {
        if (!WebPublicHttp.allowed(page, hint) || WebSerial.key(page) == WebSerial.key(hint)) return emptyList()
        val queue = ArrayDeque<String>()
        val seen = mutableSetOf<String>()
        val lists = mutableListOf<List<TocChapter>>()
        queue.add(hint)
        var rendered = false
        withTimeoutOrNull(18000) {
            while (queue.isNotEmpty() && seen.size < 6 && lists.sumOf { it.size } < 6000) {
                val url = queue.removeFirst()
                if (!seen.add(WebSerial.key(url)) || !WebPublicHttp.allowed(page, url)) continue
                val html = document(page, url) ?: continue
                var info = evidence(html, true)
                if (!rendered && (info.chapters.size < 2 || multi.containsMatchIn(html.body().text()) ||
                        info.chapters.none { WebSerial.key(it.url) in anchors } && info.pages.isEmpty())) {
                    rendered = true
                    // A failed or slow script must not suppress usable static rows.
                    lists += info.chapters.filter { WebPublicHttp.allowed(page, it.url) }
                    val extra = dynamic(url, true)?.let { evidence(it, true) }
                    if (extra != null) {
                        // Prefer the expanded order when it contains the whole initial batch.
                        val keys = extra.chapters.mapTo(hashSetOf()) { WebSerial.key(it.url) }
                        if (info.chapters.all { WebSerial.key(it.url) in keys }) lists.removeAt(lists.lastIndex)
                        info = extra.copy(pages = (info.pages + extra.pages).distinct())
                    }
                }
                val rows = info.chapters.filter { WebPublicHttp.allowed(page, it.url) }
                if (lists.lastOrNull() != rows) lists += rows
                info.pages.filter { WebPublicHttp.allowed(hint, it) }.forEach { queue.add(it) }
            }
        }
        currentCoroutineContext().ensureActive()
        val combined = WebSerial.combine(lists).take(6000)
        // When the current chapter's folder identifies this work, ignore links to sibling
        // works mixed into paginated results. Volume subfolders are handled by the catalog.
        val all = if (combined.count { WebSerial.related(page, it.url) } >= 2) {
            combined.filter { WebSerial.related(page, it.url) || WebSerial.key(it.url) in anchors }
        } else combined
        return all.takeIf { verified(page, anchors, it) }.orEmpty()
    }

    fun verified(page: String, anchors: Set<String>, rows: List<TocChapter>): Boolean {
        val ids = rows.mapTo(hashSetOf()) { WebSerial.key(it.url) }
        return ids.size >= 2 && (WebSerial.key(page) in ids || ids.intersect(anchors).size >= 2)
    }

    fun imagesHtml(urls: List<String>): String = urls.distinct().joinToString("\n") {
        val safe = it.replace("\"", "%22").replace("<", "%3C").replace(">", "%3E")
        """<img src="$safe">"""
    }

    fun images(doc: Document): List<String> {
        val scoped = doc.selectFirst(strip) != null
        val root = doc.body().clone()
        root.select(junk).remove()
        val candidates = root.select("img").asSequence().filter { !scoped || it.closest(strip) != null }
            .mapNotNull { el ->
                val attr = lazyAttrs.firstOrNull { el.attr(it).isNotBlank() && el.absUrl(it).toHttpUrlOrNull() != null }
                    ?: return@mapNotNull null
                val url = el.absUrl(attr)
                val u = url.toHttpUrlOrNull() ?: return@mapNotNull null
                if (u.username.isNotBlank() || u.password.isNotBlank() ||
                    Regex("""(?i)/ads?/|banner|/recommend/""").containsMatchIn(url)) return@mapNotNull null
                val w = el.attr("width").toIntOrNull() ?: 0
                val h = el.attr("height").toIntOrNull() ?: 0
                val lazy = attr != "src" && (w < 10 || h < 10)
                WebMangaImageFilter.Candidate(url, if (lazy) 0 else w, if (lazy) 0 else h, inPageStrip = scoped)
            }.take(400).toList()
        return WebMangaImageFilter.filter(candidates).map { it.url }.distinct()
    }

    fun prose(doc: Document): String {
        val root = doc.selectFirst("#chaptercontent,#chapterContent,.chapter-content,.novel-content,#contentText," +
            "#BookText,#book_text,.read-content,.mw-parser-output,article") ?: doc.selectFirst("#content,main")
            ?: doc.body().takeIf { it.select("p").size >= 3 } ?: return ""
        val clean = root.clone()
        clean.select("$junk,h1,.mw-editsection,.noprint,.navbox,.ws-noexport,.chapter-list,.mulu").remove()
        if (clean.text().length < 40 || clean.select("a").text().length > clean.text().length / 2) return ""
        val html = WebChapterHttpFetcher.extractArticleHtml(clean.html(), doc.location())
        return WebArticleBookFactory.normalizeMixedHtml(html, doc.location())
    }

    fun sameChapter(start: String, candidate: String, nextChapter: String): Boolean {
        if (!WebPublicHttp.allowed(start, candidate) || WebSerial.key(candidate) == WebSerial.key(nextChapter)) return false
        val a = start.toHttpUrlOrNull() ?: return false
        val b = candidate.toHttpUrlOrNull() ?: return false
        if ((a.queryParameterNames + b.queryParameterNames).any {
                nextId.matches(it) && a.queryParameter(it) != b.queryParameter(it)
            }) return false
        fun path(path: String) = path.replace(Regex("""(?:[_-]\d+|/page/\d+)(?=(?:\.\w+)?$)"""), "")
        return path(a.encodedPath) == path(b.encodedPath) ||
            b.encodedPath.matches(Regex(Regex.escape(a.encodedPath.trimEnd('/')) + """/\d+/?"""))
    }

    /** A live first page is already on screen. Only append when a real continuation succeeds. */
    suspend fun chapter(
        start: String,
        manga: Boolean,
        initial: String = "",
        hint: TocResult? = null,
        onNavigation: (TocResult) -> Unit = {},
    ): String {
        val visited = mutableSetOf<String>()
        val parts = linkedSetOf<String>()
        val pages = linkedSetOf<String>()
        if (initial.isNotBlank()) {
            visited += WebSerial.key(start)
            if (manga) Jsoup.parseBodyFragment(initial).select("img[src]").forEach { pages += it.attr("src") }
            else parts += initial
        }
        var url = if (initial.isBlank()) start else hint?.nextPage.orEmpty()
        var next = hint?.nextChapter.orEmpty()
        var rendered = false
        var appended = false
        withTimeoutOrNull(14000) {
            if (manga && initial.isNotEmpty() && hint?.pendingStrip == true) {
                val doc = document(start, start)
                if (doc != null) {
                    var expanded = images(doc)
                    if (expanded.size <= pages.size && doc.selectFirst("script") != null) {
                        rendered = true
                        dynamic(start, false)?.let { expanded = images(it) }
                    }
                    // Never reorder an already visible page or replace it with unrelated images.
                    if (expanded.size > pages.size && expanded.take(pages.size) == pages.toList()) {
                        appended = pages.addAll(expanded)
                    }
                }
            }
            while (visited.size < 6 && url.isNotBlank() && sameChapter(start, url, next) &&
                visited.add(WebSerial.key(url))) {
                var doc = document(start, url) ?: break
                var content = if (manga) images(doc) else listOfNotNull(prose(doc).takeIf { it.isNotBlank() })
                if (content.isEmpty() && !rendered && doc.selectFirst("script") != null) {
                    rendered = true
                    doc = dynamic(url, false) ?: break
                    content = if (manga) images(doc) else listOfNotNull(prose(doc).takeIf { it.isNotBlank() })
                }
                if (content.isEmpty()) break
                if (!(if (manga) pages else parts).addAll(content)) break
                appended = true
                val nav = evidence(doc, false)
                if (url == start) onNavigation(nav)
                next = nav.nextChapter.ifEmpty { next }
                url = nav.nextPage
            }
        }
        currentCoroutineContext().ensureActive()
        if (!appended) return initial
        return if (manga) imagesHtml(pages.take(400)) else parts.joinToString("\n")
    }
}
