package io.legado.app.browser.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPageHealthTest {
    @Test
    fun onlyProbeTheDetailDocument() {
        assertTrue(BrowserPageHealth.isBaiduDetail("https://m.baidu.com/tcx?a=1&page=detail"))
        assertFalse(BrowserPageHealth.isBaiduDetail("https://m.baidu.com/tcx?page=reader"))
        assertFalse(BrowserPageHealth.isBaiduDetail("https://m.baidu.com/tcx?x=page=detail"))
        assertFalse(BrowserPageHealth.isBaiduDetail("https://example.org/tcx?page=detail"))
    }

    @Test
    fun rejectStaleFailuresButAllowDocumentFragments() {
        val page = "https://example.org/path?q=1"
        assertTrue(BrowserPageHealth.matchesPage(page, "$page#section"))
        assertFalse(BrowserPageHealth.matchesPage(page, "https://example.org/path?q=2"))
        assertFalse(BrowserPageHealth.matchesPage("about:blank", ""))
        assertFalse(BrowserPageHealth.matchesPage(null, page))
    }

    @Test
    fun onlyHttpPagesAreEligible() {
        assertTrue(BrowserPageHealth.isEligibleUrl("https://example.com/a"))
        assertTrue(BrowserPageHealth.isEligibleUrl("http://example.com/a"))
        assertFalse(BrowserPageHealth.isEligibleUrl("about:blank"))
        assertFalse(BrowserPageHealth.isEligibleUrl("file:///tmp/a.html"))
        assertFalse(BrowserPageHealth.isEligibleUrl(null))
    }

    @Test
    fun autoReloadHappensOncePerUrl() {
        val url = "https://example.com/blank"
        assertTrue(BrowserPageHealth.shouldAutoReload(url, null))
        assertFalse(BrowserPageHealth.shouldAutoReload(url, url))
        assertTrue(BrowserPageHealth.shouldAutoReload("$url?next=1", url))
    }
}
