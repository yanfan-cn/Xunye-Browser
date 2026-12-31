package io.legado.app.browser.engine

import io.legado.app.browser.engine.BrowserNtpNews.Edition
import io.legado.app.browser.engine.BrowserNtpNews.Item
import io.legado.app.browser.engine.BrowserNtpNews.Source
import io.legado.app.browser.engine.BrowserNtpNews.SourceFlags
import io.legado.app.browser.engine.BrowserNtpNews.Topic
import io.legado.app.help.http.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.util.concurrent.TimeUnit

/** Public section pages and RSS. Never forward the browser cookie jar, referer or browsing input. */
internal object NewsFeeds {
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val http by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(7, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val slots = kotlinx.coroutines.sync.Semaphore(6)

    fun requests(source: Source, flags: SourceFlags): List<HttpUrl> {
        if (source !in flags.enabledSources) return emptyList()
        val topics = Topic.entries.filter { it in flags.topics && source.supports(it) }
        return when (source) {
            Source.Sina -> topics.mapNotNull(SinaSections::url)
            Source.BbcEn -> if (topics.isEmpty()) listOf("https://feeds.bbci.co.uk/news/rss.xml".toHttpUrl())
                else topics.map {
                    val path = if (it == Topic.Sport) "sport" else "news/${it.bbc}"
                    "https://feeds.bbci.co.uk/$path/rss.xml".toHttpUrl()
                }
            Source.Guardian -> topics.mapNotNull { it.guardian }.ifEmpty { listOf("international") }
                .map { "https://www.theguardian.com/$it/rss".toHttpUrl() }
            Source.Yahoo -> listOf(when (flags.edition) {
                Edition.Taiwan -> "https://tw.news.yahoo.com/rss"
                Edition.HongKong -> "https://hk.news.yahoo.com/rss"
                else -> "https://news.yahoo.com/rss/topstories"
            }.toHttpUrl())
            Source.Google, Source.Msn -> listOf(google(flags.edition, topics, source == Source.Msn))
            else -> emptyList()
        }
    }

    private fun google(edition: Edition, topics: List<Topic>, msn: Boolean): HttpUrl {
        val region = when (edition) {
            Edition.Taiwan -> "TW"
            Edition.HongKong -> "HK"
            else -> "US"
        }
        val traditional = region != "US"
        val terms = topics.map { if (traditional) it.traditional else it.id }
        val expression = when (terms.size) {
            0 -> null
            1 -> terms.single()
            else -> terms.joinToString(" OR ", "(", ")")
        }
        val query = listOfNotNull("site:msn.com".takeIf { msn }, expression).joinToString(" ")
        return "https://news.google.com/rss".toHttpUrl().newBuilder().apply {
            if (query.isNotEmpty()) addPathSegment("search").addQueryParameter("q", query)
            addQueryParameter("hl", if (traditional) "zh-$region" else "en-US")
            addQueryParameter("gl", region)
            addQueryParameter("ceid", if (traditional) "$region:zh-Hant" else "US:en")
        }.build()
    }

    suspend fun load(source: Source, flags: SourceFlags): List<Item> = coroutineScope {
        requests(source, flags).map { url ->
            async {
                try {
                    // Also bound time spent waiting for a slot when many interests are selected.
                    withTimeoutOrNull(12_000) { slots.withPermit { read(url, source) } }.orEmpty()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }

    private suspend fun read(url: HttpUrl, source: Source): List<Item> {
        val accept = if (source == Source.Sina) "text/html" else "application/rss+xml, application/xml"
        val request = Request.Builder().url(url).header("Accept", accept).header("User-Agent", "Xunye/1.0").build()
        return http.newCall(request).await().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val stream = response.body.source()
            if (stream.request(MAX_BYTES + 1)) return@use emptyList()
            if (source == Source.Sina) {
                SinaSections.parse(url, stream.readByteArray())
            } else {
                parse(stream.readUtf8(), source)
            }
        }
    }

    private fun HttpUrl.on(domain: String) = host == domain || host.endsWith(".$domain")

    private fun String.trustedUrl() = toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
    }

    internal fun parse(xml: String, source: Source): List<Item> {
        val root = Jsoup.parse(xml, "", Parser.xmlParser())
        return root.select("rss > channel > item").asSequence().mapNotNull { entry ->
            val title = entry.selectFirst("title")?.text()?.trim()?.take(512).orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val link = entry.selectFirst("link")?.text()?.trim()?.trustedUrl() ?: return@mapNotNull null
            val credit = entry.selectFirst("source")
            val origin = credit?.attr("url")?.trustedUrl()
            val indexed = link.host == "news.google.com" &&
                (link.encodedPath.startsWith("/rss/articles/") || link.encodedPath.startsWith("/articles/"))
            val matches = when (source) {
                Source.Msn -> link.on("msn.com") || (indexed && origin?.on("msn.com") == true)
                Source.Google -> indexed
                Source.BbcEn -> link.on("bbc.com") || link.on("bbc.co.uk")
                Source.Guardian -> link.on("theguardian.com")
                Source.Yahoo -> link.on("yahoo.com")
                else -> false
            }
            if (!matches) return@mapNotNull null
            val publisher = (credit ?: entry.selectFirst("dc|creator, author"))?.text()?.trim()
                ?.takeIf { it.isNotEmpty() }?.take(100)
            Item(
                title = title,
                url = link.toString(),
                source = source,
                publishedAt = BrowserNtpNews.parsePubDate(entry.selectFirst("pubDate")?.text()),
                publisher = publisher,
            )
        }.take(100).toList()
    }
}
