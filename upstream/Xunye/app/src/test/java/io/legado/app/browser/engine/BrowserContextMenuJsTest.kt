package io.legado.app.browser.engine

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

/** SPEC-093/218: context menu hook contract. */
class BrowserContextMenuJsTest {

    @Test
    fun hookContainsContextMenuAndTouchFallback() {
        val js = BrowserContextMenuJs.HOOK_JS
        assertTrue(js.contains(BrowserContextMenuJs.PREFIX))
        assertTrue(js.contains("contextmenu"))
        assertTrue(js.contains("touchstart"))
        assertTrue(js.contains("touchmove"))
        assertTrue(js.contains("touchend"))
        assertTrue(js.contains("520"))
        assertTrue(js.contains("buildFromTarget"))
        assertTrue(js.contains("removeAllRanges"))
    }

    @Test
    fun clearSelectionJsIsIdempotentSnippet() {
        val js = AwContentsHostView.CLEAR_SELECTION_JS
        assertTrue(js.contains("getSelection"))
        assertTrue(js.contains("removeAllRanges"))
        assertTrue(!js.contains("blur"))
    }

    @Test
    fun nativeMenuOnlyAcceptsWebLinksWithAHost() {
        assertTrue(BrowserContextMenuJs.isWebUrl("https://example.org/article"))
        assertFalse(BrowserContextMenuJs.isWebUrl("javascript:void(0)"))
        assertFalse(BrowserContextMenuJs.isWebUrl("https:broken"))
        assertFalse(BrowserContextMenuJs.isWebUrl("file:///private.txt"))
    }

    @Test
    fun retainedClientDeliversOnlyToCurrentBinding() {
        val binding = BrowserContextMenuBinding()
        val events = mutableListOf<String>()
        val disposeOld = binding.bind({ events += "old page change" }) { events += "old hit" }
        val disposeNew = binding.bind({ events += "new page change" }) { events += it }
        disposeOld()
        binding.deliver("new hit")
        binding.onPageStarted()
        disposeNew()
        binding.deliver("after detach")
        binding.onPageStarted()
        assertEquals(listOf("new hit", "new page change"), events)
    }
}
