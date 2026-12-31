package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.data.entities.BookChapter
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class WebSerialTest {
    private val root = "https://example.org/novels/Book/"
    private fun page(html: String, url: String = root) = Jsoup.parse(html, url)

    @Test
    fun neighborNavigationAndContinuationAreSeparate() {
        val nav = WebPublicPages.evidence(page("""
            <a href="9">上一回</a><a href="./">返回详情</a>
            <a href="10_2">下一页</a><a href="11">下一回</a>
            <aside><a href="/Other/8">第8话</a></aside>
        """, root + "10"), false)
        assertEquals(root, nav.catalogHint)
        assertEquals(listOf("9", "10", "11"), nav.chapters.map { it.url.removePrefix(root) })
        assertEquals(root + "10_2", nav.nextPage)
        assertEquals(root + "11", nav.nextChapter)
    }

    @Test
    fun parentTitleCanLocateNovelAndCurrentIsNotInsertedAtTheFront() {
        val current = root + "529"
        val nav = WebPublicPages.evidence(page("""<a href="/novels/Book">作品名</a><a href="530">下一回</a>""", current), false)
        assertEquals(root.dropLast(1), nav.catalogHint)
        val links = (800 downTo 1).map { WebSerial.Link("第${it}回", root + it) }
        val full = WebSerial.inspect(current, "title", links, true).chapters
        assertEquals(800, full.size)
        assertEquals(current, full[528].url)
        assertTrue(WebPublicPages.verified(current, emptySet(), full))
        assertFalse(WebPublicPages.verified("https://example.org/Other/2", emptySet(), full))
    }

    @Test
    fun newestFirstVolumesAndSpecialsKeepDistinctPages() {
        val doc = page("""
            <div class="chaplist-box">
              <a href="news">更新通知</a><a href="extra">番外</a>
              <a href="3">第526话 意外（下）</a><a href="2">第526话 意外（上）</a>
              <a href="1">525 开始</a><a href="1#top">重复</a>
            </div><div class="recommend"><a href="/other/1">第1话</a></div>
            <a href="?page=2">下一页</a><a href="vol1">第一卷</a>
        """)
        val nav = WebPublicPages.evidence(doc, true)
        assertEquals(listOf("1", "2", "3", "extra"), nav.chapters.map { it.url.removePrefix(root) })
        assertEquals(2, nav.pages.size)
        assertEquals(listOf("第一回","第二回"), WebSerial.ordered(
            listOf(TocChapter("第二回", root + "2"), TocChapter("第一回", root + "1"))
        ).map { it.title })
    }

    @Test
    fun queryIdentityCaseAndHashRoutesSurvive() {
        assertNotEquals(WebSerial.key(root + "A"), WebSerial.key(root + "a"))
        assertNotEquals(WebSerial.key(root + "#/read/10"), WebSerial.key(root + "#/read/11"))
        assertEquals(WebSerial.key(root + "10"), WebSerial.key(root + "10/?utm_source=a#top"))
        assertFalse(WebSerial.compatible(root + "?book_id=1", root + "?book_id=2"))
        assertTrue(WebSerial.related(root + "vol1/1", root + "vol2/2"))
        assertFalse(WebSerial.related(root + "101", "https://example.org/novels/Other/102"))
        assertFalse(WebPublicPages.sameChapter(root + "?cid=1", root + "?cid=2", ""))
        assertTrue(WebPublicPages.sameChapter(root + "10.html", root + "10_2.html", ""))
        assertFalse(WebPublicPages.sameChapter(root + "10", root + "11", root + "11"))
    }

    @Test
    fun storageKeysAndReadingPositionSurvivePrepending() {
        val order = WebChapterOrder.merge(listOf(0, 1, 2), listOf(3, 4, 0, 1, 2, 5))
        assertEquals(3, order.indexOf(1))
        assertEquals(listOf(3, 4, 0, 1, 2, 5), WebChapterOrder.merge(order, listOf(2, 1)))
        assertEquals(listOf(3, 4, 0, 1, 6, 2, 5), WebChapterOrder.merge(order, listOf(1, 6, 2)))
        val long = (5999 downTo 0).toList()
        assertEquals(long, WebChapterOrder.decode("""{"xunye.web.order":"${long.joinToString(",")}"}"""))
    }

    @Test
    fun resolvedNameAndDisplayIndexDoNotChangeTheCacheKey() {
        val original = BookChapter(
            url = root + "49", bookUrl = "browsesth-novel://test", index = 0, title = "Generated",
        )
        val row = original.copy(title = "Chapter 49", variable = """{"xunye.web.generatedTitle":"Generated"}""")
        val projected = WebChapterOrder.display(row, 48)
        assertEquals(48, projected.index)
        assertEquals("Chapter 49", projected.title)
        assertEquals(original.getFileName(), projected.getFileName())
        assertEquals(original.getFontName(), projected.getFontName())
    }

    @Test
    fun emptyStripNeverCollectsRecommendationImages() {
        val doc = page("""<div class="readerContainer"></div><img src="/r.jpg" width=800 height=1200>""")
        assertTrue(WebPublicPages.images(doc).isEmpty())
        doc.selectFirst(".readerContainer")!!.html("""
            <img src="placeholder.gif" data-src="2.webp"><img data-original="1.jpg">
            <img data-original="1.jpg"><img src="/ads/x.jpg"><img src="logo.png">
        """)
        assertEquals(listOf(root + "2.webp", root + "1.jpg"), WebPublicPages.images(doc))
    }

    @Test
    fun publicRequestsFailClosed() {
        for (url in listOf("file:///a", "https://user@example.org/login", "https://other.org/read",
            root + "?token=private", root + "buy/2", "http://example.org/Book/1")) {
            assertFalse(WebPublicHttp.allowed(root, url))
        }
        for (ip in listOf("127.0.0.1", "192.168.0.1", "169.254.169.254", "100.64.0.1", "::1", "fc00::1")) {
            assertFalse(WebPublicHttp.publicAddress(InetAddress.getByName(ip)))
        }
        for (host in listOf("127.0.0.1", "[::1]", "0x7f.0.0.1", "library.local", "app.lan.")) {
            val page = "http://$host/read"
            assertFalse(WebPublicHttp.allowed(page, page))
        }
        assertTrue(WebPublicHttp.blocked(page("<input type='password'>")))
        assertTrue(WebPublicHttp.blocked(page("<h1>请先登录</h1>")))
    }

    @Test
    fun dataLinksWorkButButtonIdsAndWrongBooksCannotBecomeChapters() {
        val navigation = WebPublicPages.evidence(page("""
            <button data-href="./">目 录</button>
            <div data-link="11">下一章</div>
            <select><option value="12">第12章</option></select>
        """, root + "10"), false)
        assertEquals(root, navigation.catalogHint)
        assertEquals(root + "11", navigation.nextChapter)
        assertFalse(navigation.chapters.any { it.url == root + "12" })
        assertFalse(WebSerial.compatible(root + "?gid=42&cid=1", root + "?gid=43&cid=2"))
        val result = WebPublicPages.evidence(page("""
            <div class="chapter-list"><a href="1">第一章</a><a href="2">第二章</a><a href="?page=3">3</a></div>
        """), true)
        assertEquals(2, result.chapters.size)
        assertEquals(listOf(root + "?page=3"), result.pages)
    }

    @Test
    fun expandedDirectoryMustContainTheCurrentChapterInTheSameWork() {
        val current = root + "87"
        val nav = WebPublicPages.evidence(page("""
            <a href="86">上一话</a><a href="./">详情</a><a href="88">下一话</a>
        """, current), false)
        val all = (1..135).map { WebChapterHttpFetcher.TocChapter("第${it}话", root + it) }
        assertEquals(nav, WebCatalogCapture.merge(current, nav, root, all.takeLast(20)))
        assertEquals(nav, WebCatalogCapture.merge(current, nav, "https://other.test/", all))
        assertEquals(nav, WebCatalogCapture.merge(current, nav, root + "other", all))
        val merged = WebCatalogCapture.merge(current, nav, root, all)
        assertEquals(135, merged.chapters.size)
        assertEquals(current, merged.chapters[86].url)
        assertEquals("第87话", merged.chapters[86].title)
        assertEquals(merged, WebCatalogCapture.merge(current, merged, root, all.takeLast(20)))
    }

    @Test
    fun captureExpiresAfterOneNavigationAndRejectsStaleCallbacks() {
        val capture = WebCatalogCapture()
        capture.pageReady(root) { _, reply -> reply("true") }
        var reply: ((String?) -> Unit)? = null
        capture.onDown(root) { _, callback -> reply = callback }
        capture.navigating()
        reply!!("{}")
        assertTrue(capture.evidence() != null)
        capture.navigating()
        reply!!("{}")
        assertTrue(capture.evidence() == null)
    }

    @Test
    fun plainCurrentRowCanOnlyFillTheGapBetweenVerifiedNeighbours() {
        fun nav(after: String) = WebPublicPages.evidence(page("""
            <a href="2">上一章</a><a href="$after">下一章</a>
            <div class="chapter-list"><a href="1">第一章</a><a href="2">第二章</a>
                <span>第三章</span><a href="4">第四章</a><a href="5">第五章</a>
            </div>
        """, root + "3"), false)
        assertEquals((1..5).map { root + it }, nav("4").chapters.map { it.url })
        assertEquals(listOf("2","3","5").map { root + it }, nav("5").chapters.map { it.url })
    }
}
