package io.legado.app.browser.reader

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WebChapterLoaderTest {
    @Test
    fun jumpFetchesOnceAndPreservesImages() = runBlocking {
        val url = "https://example.org/chapter/18"
        var cache: String? = null
        var requests = 0
        repeat(2) {
            val text = WebChapterLoader.load(url, { cache }, {
                assertEquals(url, it)
                requests++
                """<p>chapter 18</p><img src="https://example.org/p.jpg">"""
            }) { cache = it }
            assertTrue(text!!.contains("chapter 18") && text.contains("p.jpg"))
            assertEquals(cache, text)
        }
        assertEquals(1, requests)
    }

    @Test
    fun emptyAndInvalidResponsesAreNotCached() = runBlocking {
        assertNull(WebChapterLoader.load("https://example.org/404", { null }, { "" }) { fail() })
        assertNull(WebChapterLoader.load("file:///invalid", { null }, { error("unexpected") }) { fail() })
        assertTrue(WebChapterLoader.supports(WebArticleBookFactory.ORIGIN, "chapter"))
        assertTrue(WebChapterLoader.supports("", "browsesth-novel://one"))
        assertFalse(WebChapterLoader.supports("old", "https://example.org/old"))
        assertFalse(WebChapterLoader.supports("loc_book", "/file"))
    }
}
