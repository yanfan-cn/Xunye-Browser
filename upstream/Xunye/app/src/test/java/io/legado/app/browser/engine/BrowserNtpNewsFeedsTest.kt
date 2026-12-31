package io.legado.app.browser.engine

import io.legado.app.browser.engine.BrowserNtpNews.Edition
import io.legado.app.browser.engine.BrowserNtpNews.Source
import io.legado.app.browser.engine.BrowserNtpNews.SourceFlags
import io.legado.app.browser.engine.BrowserNtpNews.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BrowserNtpNewsFeedsTest {
    @Test
    fun editionsAndTopicsDoNotShareSelections() {
        val defaults = SourceFlags.defaults(Edition.English)
        assertEquals(setOf(Source.BbcEn, Source.Google, Source.Yahoo, Source.Msn, Source.Guardian), defaults.sources)
        assertEquals(Edition.Taiwan, Edition.forLocale(Locale.forLanguageTag("zh-Hant")))
        assertEquals(Edition.HongKong, Edition.forLocale(Locale.forLanguageTag("zh-HK")))
        assertEquals(Edition.Simplified, Edition.forLocale(Locale.SIMPLIFIED_CHINESE))
        assertTrue(defaults.topics.isEmpty())
        assertEquals(20, Topic.entries.size)
        val all = SourceFlags(Source.entries.toSet())
        Topic.entries.forEach { topic ->
            val chosen = all.copy(topics = setOf(topic))
            assertFalse(chosen == all)
            assertTrue(chosen.enabledSources.contains(Source.Google))
            Source.entries.forEach { source ->
                val requests = NewsFeeds.requests(source, chosen)
                assertEquals(source.supports(topic), requests.isNotEmpty())
                assertTrue(requests.all { it.isHttps && it !in NewsFeeds.requests(source, all) })
            }
        }
    }

    @Test
    fun multipleInterestsUseOnlyTheirOwnSectionsOrDisclosedSearch() {
        val flags = SourceFlags(Source.entries.toSet(), setOf(Topic.Entertainment, Topic.Business), Edition.Taiwan)
        assertTrue(Source.Yahoo in flags.skipped && Source.Tencent in flags.skipped)
        assertTrue(Source.Guardian in flags.partial)
        assertEquals(listOf("/business/rss"), NewsFeeds.requests(Source.Guardian, flags).map { it.encodedPath })
        assertEquals(setOf("ent.sina.com.cn", "finance.sina.com.cn"), NewsFeeds.requests(Source.Sina, flags).map { it.host }.toSet())
        val query = NewsFeeds.requests(Source.Msn, flags).single()
        assertEquals("site:msn.com (財經 OR 娛樂)", query.queryParameter("q"))
        assertEquals("TW:zh-Hant", query.queryParameter("ceid"))
        assertEquals("hk.news.yahoo.com", NewsFeeds.requests(Source.Yahoo, SourceFlags.defaults(Edition.HongKong)).single().host)
        assertTrue(NewsFeeds.requests(Source.Msn, flags.copy(sources = emptySet())).isEmpty())
    }

    @Test
    fun msnNeedsVerifiedPublisherAndSafeStoryLink() {
        val link = "https://news.google.com/rss/articles/a"
        fun rss(host: String, url: String = link) = """<rss><channel><item><title>Story</title><link>$url</link>
            <source url="https://$host">Reporter</source></item></channel></rss>"""
        assertEquals("Reporter", NewsFeeds.parse(rss("www.msn.com"), Source.Msn).single().publisher)
        assertTrue(NewsFeeds.parse(rss("msn.com.example.org"), Source.Msn).isEmpty())
        assertTrue(NewsFeeds.parse(rss("fakemsn.com"), Source.Msn).isEmpty())
        assertTrue(NewsFeeds.parse(rss("msn.com", "https://other.test/story"), Source.Msn).isEmpty())
        assertTrue(NewsFeeds.parse(rss("msn.com", "javascript:go()"), Source.Msn).isEmpty())
        assertEquals(link, NewsFeeds.parse(rss("example.org"), Source.Google).single().url)
        val yahoo = "https://www.yahoo.com/news/articles/report.html"
        assertEquals(yahoo, NewsFeeds.parse(rss("test", "<![CDATA[$yahoo]]>"), Source.Yahoo).single().url)
    }

    @Test
    fun sectionKeepsOnlyDatedArticlesFromTheSelectedChannel() {
        val section = requireNotNull(SinaSections.url(Topic.Entertainment))
        val body = """<a href="/m/2026-12-12/doc-abc1.shtml?from=test">Movie headline</a>
            <a href="/m/2026-12-12/doc-abc1.shtml">Movie headline</a>
            <a href="https://sports.sina.com.cn/2026-12-12/doc-abc1.shtml">Sports headline</a>
            <a href="/m/">Section heading</a>"""
        val story = SinaSections.parse(section, body.toByteArray()).single()
        assertEquals("https://ent.sina.com.cn/m/2026-12-12/doc-abc1.shtml", story.url)
        assertTrue(story.publishedAt > 0)
    }
}
