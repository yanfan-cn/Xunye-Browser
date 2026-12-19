package io.legado.app.feature.reader.legacy

import io.legado.app.constant.PageAnim
import io.legado.app.feature.reader.core.layout.ReaderColumnMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderOrientationPageAnimTest {
    @Test
    fun webReaderDefaultKeepsPortraitTabletSingleColumn() {
        val mode = ReaderColumnMode.fromPreference("3", webReader = true)
        assertEquals(1, mode.columnCount(1200, 1800, isTablet = true, isScroll = true))
        assertEquals(1, mode.columnCount(1200, 1800, isTablet = true, isScroll = false))
        assertEquals(2, mode.columnCount(1800, 1200, isTablet = true, isScroll = false))
        assertEquals(2, mode.columnCount(1800, 1200, isTablet = false, isScroll = false))
        assertEquals(1, ReaderColumnMode.fromPreference("0", webReader = true)
            .columnCount(1800, 1200, isTablet = true, isScroll = false))
    }

    @Test
    fun landscapeModesPreferScrollPortraitAndSlideLandscape() {
        assertEquals(
            PageAnim.scrollPageAnim,
            ReaderOrientationPageAnim.preferredPageAnim("3", isLandscape = false),
        )
        assertEquals(
            PageAnim.slidePageAnim,
            ReaderOrientationPageAnim.preferredPageAnim("3", isLandscape = true),
        )
        assertEquals(
            PageAnim.scrollPageAnim,
            ReaderOrientationPageAnim.preferredPageAnim("2", isLandscape = false),
        )
        assertEquals(
            PageAnim.slidePageAnim,
            ReaderOrientationPageAnim.preferredPageAnim("2", isLandscape = true),
        )
    }

    @Test
    fun singleOrAlwaysDoubleDoesNotAutoSwitch() {
        assertNull(ReaderOrientationPageAnim.preferredPageAnim("0", isLandscape = true))
        assertNull(ReaderOrientationPageAnim.preferredPageAnim("1", isLandscape = false))
    }

    @Test
    fun shouldApplyWhenBookScrollBlocksLandscapeSlide() {
        // Config already slide, but book-level scroll makes effective scroll.
        assertEquals(
            true,
            ReaderOrientationPageAnim.shouldApply(
                preferred = PageAnim.slidePageAnim,
                effectivePageAnim = PageAnim.scrollPageAnim,
            ),
        )
        assertEquals(
            false,
            ReaderOrientationPageAnim.shouldApply(
                preferred = PageAnim.slidePageAnim,
                effectivePageAnim = PageAnim.slidePageAnim,
            ),
        )
    }
}
