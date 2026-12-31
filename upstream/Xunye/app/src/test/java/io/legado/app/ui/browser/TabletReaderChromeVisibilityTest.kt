package io.legado.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletReaderChromeVisibilityTest {
    @Test
    fun mangaAlwaysHidesBrowserChromeAndNeverChangesNovelOrWebPolicy() {
        for (hideNovelChrome in listOf(false, true)) {
            fun hidden(kind: TabletEmbeddedReaderKind?) =
                TabletBrowserLayout.readerHidesBrowserChrome(kind, hideNovelChrome)
            assertFalse(hidden(null))
            assertEquals(hideNovelChrome, hidden(TabletEmbeddedReaderKind.Novel))
            assertTrue(hidden(TabletEmbeddedReaderKind.Manga))
            assertFalse(hidden(null))
            assertEquals(hideNovelChrome, hidden(TabletEmbeddedReaderKind.Novel))
        }
    }
}
