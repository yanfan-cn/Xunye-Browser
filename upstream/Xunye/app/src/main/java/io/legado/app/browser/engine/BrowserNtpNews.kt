package io.legado.app.browser.engine

import android.util.Log
import androidx.annotation.StringRes
import com.google.gson.JsonParser
import io.legado.app.R
import io.legado.app.help.http.newCallStrResponse
import io.legado.app.help.http.okHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.EnumMap
import java.util.EnumSet
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference

/**
 * SPEC-343: load only in a regular home, keyed by sources, interests and edition.
 * SPEC-094: 3h cache TTL; no hard total cap; page/offset load-more until sources exhaust.
 */
object BrowserNtpNews {

    private const val TAG = "XunyeNtpNews"
    internal const val PAGE_SIZE = 20
    private const val CACHE_TTL_MS = 3L * 60L * 60L * 1000L
    private const val FETCH_TIMEOUT_MS = 4_000L

    enum class Source(val id: String, @StringRes val labelRes: Int) {
        Sina("sina", R.string.x_engine_news_sina),
        NetEase("netease", R.string.x_engine_news_netease),
        Tencent("tencent", R.string.x_engine_news_tencent),
        BbcZh("bbc_zh", R.string.x_engine_news_bbc_zh),
        Sspai("sspai", R.string.x_engine_news_sspai),
        BbcEn("bbc_en", R.string.x_engine_news_bbc_en),
        Google("google", R.string.x_engine_news_google),
        Yahoo("yahoo", R.string.x_engine_news_yahoo),
        Msn("msn", R.string.x_engine_news_msn),
        Guardian("guardian", R.string.x_engine_news_guardian),
        ;

        val overseas get() = when (this) {
            BbcEn, Google, Yahoo, Msn, Guardian -> true
            else -> false
        }
        val paged get() = this == Sina || this == NetEase || this == Tencent

        fun supports(topic: Topic) = when (this) {
            Google, Msn -> true
            Sina -> SinaSections.supports(topic)
            BbcEn -> topic.bbc != null
            Guardian -> topic.guardian != null
            else -> false
        }
    }

    enum class Group(@StringRes val labelRes: Int) {
        Current(R.string.x_browser_a_news_current),
        Commerce(R.string.x_browser_a_news_commerce),
        Arts(R.string.x_browser_a_news_arts),
        Daily(R.string.x_browser_a_news_daily),
    }

    enum class Topic(
        val id: String,
        @StringRes val labelRes: Int,
        val group: Group,
        val traditional: String,
        val bbc: String?,
        val guardian: String?,
    ) {
        Politics("politics", R.string.x_engine_topic_politics, Group.Current, "政治", "politics", "politics"),
        World("world", R.string.x_engine_topic_world, Group.Current, "國際", "world", "world"),
        Society("society", R.string.x_engine_topic_society, Group.Current, "社會", null, "society"),
        Military("military", R.string.x_engine_topic_military, Group.Current, "軍事", null, null),
        Business("business", R.string.x_engine_topic_business, Group.Commerce, "財經", "business", "business"),
        Technology("technology", R.string.x_engine_topic_technology, Group.Commerce, "科技", "technology", "technology"),
        Science("science", R.string.x_engine_topic_science, Group.Commerce, "科學", null, "science"),
        Cars("cars", R.string.x_engine_topic_cars, Group.Commerce, "汽車", null, null),
        Entertainment("entertainment", R.string.x_engine_topic_entertainment, Group.Arts, "娛樂", "entertainment_and_arts", null),
        Film("film", R.string.x_engine_topic_film, Group.Arts, "影視", null, "film"),
        Music("music", R.string.x_engine_topic_music, Group.Arts, "音樂", null, "music"),
        Games("games", R.string.x_engine_topic_games, Group.Arts, "遊戲", null, "games"),
        Culture("culture", R.string.x_engine_topic_culture, Group.Arts, "文化", null, "culture"),
        Sport("sport", R.string.x_engine_topic_sport, Group.Daily, "體育", "sport", "sport"),
        Health("health", R.string.x_engine_topic_health, Group.Daily, "健康", "health", null),
        Education("education", R.string.x_engine_topic_education, Group.Daily, "教育", "education", "education"),
        Travel("travel", R.string.x_engine_topic_travel, Group.Daily, "旅遊", null, "travel"),
        Food("food", R.string.x_engine_topic_food, Group.Daily, "美食", null, "food"),
        Lifestyle("lifestyle", R.string.x_engine_topic_lifestyle, Group.Daily, "生活", null, "lifeandstyle"),
        Environment("environment", R.string.x_engine_topic_environment, Group.Daily, "環境", null, "environment"),
    }

    enum class Edition {
        Simplified, English, Taiwan, HongKong;

        companion object {
            fun forLocale(locale: Locale): Edition = when {
                locale.language != "zh" -> English
                locale.script == "Hans" -> Simplified
                locale.country == "HK" || locale.country == "MO" -> HongKong
                locale.script == "Hant" || locale.country == "TW" -> Taiwan
                else -> Simplified
            }
        }
    }

    data class Item(
        val title: String,
        val url: String,
        val source: Source,
        val publishedAt: Long,
        val imageUrl: String? = null,
        val publisher: String? = null,
    )

    data class SourceFlags(
        val sources: Set<Source>,
        val topics: Set<Topic> = emptySet(),
        val edition: Edition = Edition.Simplified,
        val automatic: Boolean = false,
    ) {
        val enabledSources = Source.entries.filter { it in sources && (topics.isEmpty() || topics.any(it::supports)) }
        val partial = enabledSources.filter { source -> topics.any { !source.supports(it) } }
        val skipped = Source.entries.filter { it in sources && it !in enabledSources }

        companion object {
            fun fromIds(ids: Collection<String>) = SourceFlags(Source.entries.filterTo(mutableSetOf()) { it.id in ids })

            fun defaults(edition: Edition) = SourceFlags(
                sources = Source.entries.filterTo(mutableSetOf()) { it.overseas == (edition != Edition.Simplified) },
                edition = edition,
                automatic = true,
            )
        }
    }

    private data class CacheEntry(
        val flags: SourceFlags,
        val items: List<Item>,
        val loadedAt: Long,
        val visible: Int,
        /** Next page index to request (0 = first page already loaded → next is 1). */
        val nextPage: Map<Source, Int>,
        val exhausted: Set<Source>,
    )

    private val cache = AtomicReference<CacheEntry?>(null)
    private val loadMutex = Mutex()

    fun cached(flags: SourceFlags, nowMs: Long = System.currentTimeMillis()): List<Item>? {
        val hit = cache.get() ?: return null
        if (hit.flags != flags || hit.items.isEmpty()) return null
        if (nowMs - hit.loadedAt > CACHE_TTL_MS) return null
        return hit.items.take(hit.visible)
    }

    fun hasMore(flags: SourceFlags): Boolean {
        val hit = cache.get() ?: return false
        if (hit.flags != flags) return false
        return hit.visible < hit.items.size || flags.enabledSources.any { it !in hit.exhausted }
    }

    fun invalidateCache() {
        cache.set(null)
    }

    suspend fun load(flags: SourceFlags, force: Boolean = false): List<Item> =
        withContext(Dispatchers.IO) {
            if (!force) cached(flags)?.let { return@withContext it }
            loadMutex.withLock {
                if (!force) cached(flags)?.let { return@withLock it }
                val batch = fetchPage(flags, pageBySource = emptyMap(), existingUrls = emptySet())
                val next = EnumMap<Source, Int>(Source::class.java)
                val exhausted = EnumSet.noneOf(Source::class.java)
                for (src in flags.enabledSources) {
                    val got = batch.count { it.source == src }
                    if (!src.paged || flags.topics.isNotEmpty() || got < PAGE_SIZE) exhausted += src
                    next[src] = 1
                }
                val items = batch.distinctBy { it.url }.sortedByDescending { it.publishedAt }
                // The home uses a scrolling Column. Expose large RSS batches in local pages.
                val visible = if (flags.topics.isNotEmpty() || flags.enabledSources.any { it.overseas }) PAGE_SIZE else items.size
                cache.set(
                    CacheEntry(
                        flags = flags,
                        items = items,
                        visible = visible,
                        loadedAt = System.currentTimeMillis(),
                        nextPage = next,
                        exhausted = exhausted,
                    ),
                )
                items.take(visible)
            }
        }

    /** Append next page from sources that still have more; returns full merged list. */
    suspend fun loadMore(flags: SourceFlags): List<Item> =
        withContext(Dispatchers.IO) {
            val existing = cache.get()
            if (existing == null || existing.flags != flags) {
                return@withContext load(flags, force = false)
            }
            loadMutex.withLock {
                val hit = cache.get()
                if (hit == null || hit.flags != flags) {
                    return@withLock existing.items.take(existing.visible)
                }
                if (hit.visible < hit.items.size) {
                    val expanded = hit.copy(visible = hit.visible + PAGE_SIZE)
                    cache.set(expanded)
                    return@withLock expanded.items.take(expanded.visible)
                }
                val pending = flags.enabledSources.filter { it !in hit.exhausted }
                if (pending.isEmpty()) return@withLock hit.items
                val batch = fetchPage(
                    flags = flags,
                    pageBySource = hit.nextPage,
                    existingUrls = hit.items.map { it.url }.toSet(),
                    only = pending.toSet(),
                )
                val next = hit.nextPage.toMutableMap()
                val exhausted = hit.exhausted.toMutableSet()
                for (src in pending) {
                    val got = batch.count { it.source == src }
                    val page = hit.nextPage[src] ?: 1
                    next[src] = page + 1
                    if (!src.paged || flags.topics.isNotEmpty() || got < PAGE_SIZE) {
                        exhausted += src
                    }
                }
                val items = (hit.items + batch)
                    .distinctBy { it.url }
                    .sortedByDescending { it.publishedAt }
                cache.set(
                    hit.copy(
                        items = items,
                        visible = items.size,
                        nextPage = next,
                        exhausted = exhausted,
                    ),
                )
                items
            }
        }

    private suspend fun fetchPage(
        flags: SourceFlags,
        pageBySource: Map<Source, Int>,
        existingUrls: Set<String>,
        only: Set<Source>? = null,
    ): List<Item> = coroutineScope {
        val jobs = flags.enabledSources.filter { only == null || it in only }.map { source ->
            async {
                val page = pageBySource[source] ?: 0
                try {
                    if (source.overseas || flags.topics.isNotEmpty()) {
                        NewsFeeds.load(source, flags)
                    } else {
                        withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                            when (source) {
                                Source.Sina -> fetchSina(page + 1)
                                Source.NetEase -> fetchNetEase(page)
                                Source.Tencent -> fetchTencent(page + 1)
                                Source.BbcZh -> fetchBbcZh(flags.edition)
                                Source.Sspai -> fetchSspai()
                                else -> emptyList()
                            }
                        }.orEmpty()
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }
        jobs.flatMap { it.await() }.filter { it.url !in existingUrls }.distinctBy { it.url }
    }

    internal fun parseRssItems(xml: String, source: Source): List<Item> {
        val itemBlocks = Regex(
            "<(?:item|entry)\\b[\\s\\S]*?</(?:item|entry)>",
            RegexOption.IGNORE_CASE,
        ).findAll(xml).map { it.value }.toList()
        val out = ArrayList<Item>(itemBlocks.size.coerceAtMost(200))
        for (block in itemBlocks) {
            val title = firstTagText(block, "title")?.let(::decodeXmlEntities)?.trim().orEmpty()
            val link = extractLink(block)
            if (title.isEmpty() || !link.startsWith("http")) continue
            val pub = firstTagText(block, "pubDate")
                ?: firstTagText(block, "published")
                ?: firstTagText(block, "updated")
                ?: firstTagText(block, "time")
            out += Item(
                title = title,
                url = link,
                source = source,
                publishedAt = parsePubDate(pub),
                imageUrl = extractImageUrl(block),
            )
        }
        return out
    }

    internal fun extractImageUrl(block: String): String? {
        Regex(
            """<media:thumbnail\b[^>]*\burl\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        ).find(block)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.startsWith("http") }
            ?.let { return it }
        Regex(
            """<media:content\b[^>]*\burl\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        ).find(block)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.startsWith("http") && looksLikeImageUrl(it) }
            ?.let { return it }
        Regex(
            """<enclosure\b[^>]*\burl\s*=\s*["']([^"']+)["'][^>]*type\s*=\s*["']image/""",
            RegexOption.IGNORE_CASE,
        ).find(block)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.startsWith("http") }
            ?.let { return it }
        val desc = firstTagText(block, "description")
            ?: firstTagText(block, "content:encoded")
            ?: ""
        Regex(
            """<img\b[^>]*\bsrc\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        ).find(desc)?.groupValues?.getOrNull(1)?.let(::decodeXmlEntities)?.trim()
            ?.takeIf { it.startsWith("http") }
            ?.let { return it }
        return null
    }

    internal fun parseSinaRollJson(json: String): List<Item> {
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull()
            ?: return emptyList()
        val arr = root.getAsJsonObject("result")?.getAsJsonArray("data") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asJsonObject
            val title = o.get("title")?.asString?.trim().orEmpty()
            val url = o.get("url")?.asString?.trim().orEmpty()
                .ifBlank { o.get("wapurl")?.asString?.trim().orEmpty() }
            if (title.isEmpty() || !url.startsWith("http")) return@mapNotNull null
            val img = o.get("img")?.asString?.trim()?.takeIf { it.startsWith("http") }
                ?: o.get("images")?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }
                    ?.asJsonArray?.get(0)?.asString?.trim()?.takeIf { it.startsWith("http") }
            val ctime = o.get("ctime")?.asString?.toLongOrNull()
                ?: o.get("ctime")?.asLong
                ?: 0L
            val ts = if (ctime in 1 until 10_000_000_000L) ctime * 1000L else ctime
            Item(title, url, Source.Sina, ts, img)
        }
    }

    /** NetEase touch list is JSONP: artiList({...}) */
    internal fun parseNetEaseArtiList(body: String): List<Item> {
        val json = body.trim()
            .removePrefix("artiList(")
            .let { if (it.endsWith(")")) it.dropLast(1) else it }
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull()
            ?: return emptyList()
        val arr = root.entrySet().firstOrNull()?.value?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asJsonObject
            val title = o.get("title")?.asString?.trim().orEmpty()
            val url = o.get("url")?.asString?.trim().orEmpty()
                .ifBlank { o.get("url3w")?.asString?.trim().orEmpty() }
            if (title.isEmpty() || !url.startsWith("http")) return@mapNotNull null
            val img = o.get("imgsrc")?.asString?.trim()?.replace(",", ".")
                ?.takeIf { it.startsWith("http") }
            val ptime = o.get("ptime")?.asString
            Item(title, url, Source.NetEase, parsePubDate(ptime), img)
        }
    }

    internal fun parseTencentHotRank(json: String): List<Item> {
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull()
            ?: return emptyList()
        val idlist = root.getAsJsonArray("idlist") ?: return emptyList()
        val first = idlist.firstOrNull()?.asJsonObject ?: return emptyList()
        val arr = first.getAsJsonArray("newslist") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asJsonObject
            val title = o.get("title")?.asString?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val url = o.get("url")?.asString?.trim().orEmpty()
                .ifBlank { o.get("surl")?.asString?.trim().orEmpty() }
                .ifBlank {
                    val id = o.get("id")?.asString?.trim().orEmpty()
                    if (id.isNotEmpty()) "https://view.inews.qq.com/a/$id" else ""
                }
            if (!url.startsWith("http")) return@mapNotNull null
            val img = o.get("thumbnails_qqnews")?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }
                ?.asJsonArray?.get(0)?.asString?.trim()?.takeIf { it.startsWith("http") }
                ?: o.get("tinyimg")?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }
                    ?.asJsonArray?.get(0)?.asString?.trim()?.takeIf { it.startsWith("http") }
                ?: o.get("miniProShareImage")?.asString?.trim()?.takeIf { it.startsWith("http") }
            val ts = o.get("timestamp")?.asLong?.let { sec ->
                if (sec < 10_000_000_000L) sec * 1000L else sec
            } ?: 0L
            Item(title, url, Source.Tencent, ts, img)
        }
    }

    private fun looksLikeImageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains(".jpg") || lower.contains(".jpeg") ||
            lower.contains(".png") || lower.contains(".webp") ||
            lower.contains(".gif") || lower.contains("image")
    }

    private fun extractLink(block: String): String {
        Regex(
            """<link[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*/?>""",
            RegexOption.IGNORE_CASE,
        ).find(block)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.startsWith("http") }
            ?.let { return it }
        return firstTagText(block, "link")?.let(::decodeXmlEntities)?.trim().orEmpty()
    }

    private fun firstTagText(block: String, tag: String): String? {
        val re = Regex(
            "<$tag\\b[^>]*>\\s*(?:<!\\[CDATA\\[([\\s\\S]*?)]]>|([^<]*))\\s*</$tag>",
            RegexOption.IGNORE_CASE,
        )
        val m = re.find(block) ?: return null
        return (m.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() }
            ?: m.groupValues.getOrNull(2)).orEmpty()
    }

    private fun decodeXmlEntities(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#34;", "\"")

    private suspend fun fetchSina(page: Int): List<Item> {
        if (page <= 1) {
            val rss = getText("https://rss.sina.com.cn/news/china/focus15.xml")
            if (!rss.isNullOrBlank()) {
                val items = parseRssItems(rss, Source.Sina)
                if (items.isNotEmpty()) return items
            }
        }
        val json = getText(
            "https://feed.mix.sina.com.cn/api/roll/get?pageid=153&lid=2509&k=&num=$PAGE_SIZE&page=$page",
        ) ?: return emptyList()
        return parseSinaRollJson(json)
    }

    private suspend fun fetchNetEase(pageIndex: Int): List<Item> {
        val start = pageIndex * PAGE_SIZE
        val end = start + PAGE_SIZE
        val body = getText(
            "https://3g.163.com/touch/reconstruct/article/list/BBM54PGAwangning/$start-$end.html",
        ) ?: return emptyList()
        return parseNetEaseArtiList(body)
    }

    private suspend fun fetchTencent(page: Int): List<Item> {
        val body = getText(
            "https://r.inews.qq.com/gw/event/hot_ranking_list?page_size=$PAGE_SIZE&page=$page",
        ) ?: return emptyList()
        return parseTencentHotRank(body)
    }

    private suspend fun fetchBbcZh(edition: Edition): List<Item> {
        val trad = edition == Edition.Taiwan || edition == Edition.HongKong
        for (language in if (trad) listOf("trad", "simp") else listOf("simp", "trad")) {
            val xml = getText("https://feeds.bbci.co.uk/zhongwen/$language/rss.xml") ?: continue
            val items = parseRssItems(xml, Source.BbcZh)
            if (items.isNotEmpty()) return items
        }
        return emptyList()
    }

    private suspend fun fetchSspai(): List<Item> {
        val xml = getText("https://sspai.com/feed") ?: return emptyList()
        return parseRssItems(xml, Source.Sspai)
    }

    private suspend fun getText(url: String): String? = runCatching {
        val response = okHttpClient.newCallStrResponse {
            url(url)
            addHeader(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36",
            )
            addHeader("Accept", "application/rss+xml, application/xml, application/json, text/javascript, text/xml, */*")
            addHeader("Referer", "https://www.qq.com/")
        }
        if (!response.isSuccessful()) {
            Log.w(TAG, "HTTP ${response.code()} $url")
            return@runCatching null
        }
        response.body?.takeIf { it.isNotBlank() }
    }.onFailure {
        Log.w(TAG, "fetch failed $url: ${it.message}")
    }.getOrNull()

    internal fun parsePubDate(raw: String?): Long {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return 0L
        s.toLongOrNull()?.let { n ->
            return if (n < 10_000_000_000L) n * 1000L else n
        }
        val patterns = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
        )
        for (p in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(p, Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.parse(s)?.time?.let { return it }
            }
        }
        return 0L
    }
}
