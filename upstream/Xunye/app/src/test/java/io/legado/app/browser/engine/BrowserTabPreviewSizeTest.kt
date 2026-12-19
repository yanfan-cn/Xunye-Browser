package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTabPreviewSizeTest {
    @Test
    fun tabletRequestsEnoughPixelsForLandscapeAndPortraitCards() {
        assertEquals(640, BrowserTabPreviewSize.tabletWidth(2560, 1600, 2400, landscape = true))
        assertEquals(480, BrowserTabPreviewSize.tabletWidth(1600, 2400, 1920, landscape = false))
    }

    @Test
    fun tabletNeverUpscalesSmallSourcesOrExceedsThePixelBudget() {
        assertEquals(320, BrowserTabPreviewSize.tabletWidth(320, 400, 2560, landscape = true))
        val width = BrowserTabPreviewSize.tabletWidth(2400, 4000, 3840, landscape = false)
        val height = 4000L * width / 2400
        assertTrue(width > 360)
        assertTrue(width <= 960)
        assertTrue(width * height <= 1_048_576)
    }

    @Test
    fun phonePreviewDimensionsStayAsBefore() {
        assertEquals(360, BrowserTabPreviewSize.PHONE_WEB_WIDTH)
        assertEquals(3f / 4f, BrowserTabPreviewSize.aspect(false, false), 0f)
        assertEquals(2f, BrowserTabPreviewSize.aspect(false, true), 0f)
    }
}
