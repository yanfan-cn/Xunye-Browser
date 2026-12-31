package io.legado.app.browser.engine

import io.legado.app.browser.engine.BrowserNtpNews.Item
import io.legado.app.browser.engine.BrowserNtpNews.Source
import io.legado.app.browser.engine.BrowserNtpNews.Topic
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup

/** Only the selected public section and its own dated story links, never the general roll. */
internal object SinaSections {
    private val sections = mapOf(
        Topic.World to "news.sina.com.cn/world/",
        Topic.Business to "finance.sina.com.cn/",
        Topic.Technology to "tech.sina.com.cn/",
        Topic.Cars to "auto.sina.com.cn/",
        Topic.Entertainment to "ent.sina.com.cn/",
        Topic.Film to "ent.sina.cn/film/",
        Topic.Games to "games.sina.com.cn/",
        Topic.Sport to "sports.sina.com.cn/",
        Topic.Education to "edu.sina.com.cn/",
    ).mapValues { "https://${it.value}".toHttpUrl() }

    private val article = Regex("""/(\d{4}-\d{2}-\d{2})/(?:doc|detail)-[a-zA-Z\d-]+(?:\.d)?\.s?html$""")
    fun supports(topic: Topic) = topic in sections
    fun url(topic: Topic) = sections[topic]

    fun parse(section: HttpUrl, body: ByteArray): List<Item> {
        val topic = sections.entries.firstOrNull { it.value == section }?.key ?: return emptyList()
        val page = Jsoup.parse(body.inputStream(), null, section.toString())
        return page.select("a[href]").asSequence().mapNotNull { a ->
            val title = a.text().trim().takeIf { it.length in 5..256 } ?: return@mapNotNull null
            val link = section.resolve(a.attr("href")) ?: return@mapNotNull null
            if (!link.isHttps || link.port != 443 || link.username.isNotEmpty() || link.password.isNotEmpty()) {
                return@mapNotNull null
            }
            val path = link.encodedPath
            val date = article.find(path)?.groupValues?.get(1) ?: return@mapNotNull null
            val allowed = when (topic) {
                Topic.Technology -> link.host == section.host ||
                    (link.host == "finance.sina.com.cn" && path.startsWith("/tech/"))
                Topic.World -> link.host == section.host && path.startsWith("/w/")
                Topic.Business -> link.host == section.host && !path.startsWith("/tech/")
                else -> link.host == section.host && path.startsWith(section.encodedPath)
            }
            if (!allowed) return@mapNotNull null
            val url = link.newBuilder().query(null).fragment(null).build().toString()
            Item(title, url, Source.Sina, BrowserNtpNews.parsePubDate(date))
        }.distinctBy { it.url }.take(BrowserNtpNews.PAGE_SIZE).toList()
    }
}
