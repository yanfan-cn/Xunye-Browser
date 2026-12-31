package io.legado.app.ui.browser

import io.legado.app.browser.engine.NtpWallpaperIds
import io.legado.app.browser.engine.NtpWallpaperPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserNtpStatusBarTest {
    @Test
    fun darkWallpapersNeedLightGlyphsAndBrightWallpapersNeedDarkGlyphs() {
        for (id in listOf(NtpWallpaperIds.NEON, NtpWallpaperIds.CYBER)) {
            assertFalse(ntpDarkStatusIcons(NtpWallpaperPalette.averageArgb(id), 0.22f, -1, 0f))
        }
        for (id in listOf(NtpWallpaperIds.MIST, NtpWallpaperIds.LINEN, NtpWallpaperIds.GRAD_BLUE)) {
            assertTrue(ntpDarkStatusIcons(NtpWallpaperPalette.averageArgb(id), 0f, -1, 0f))
        }
        assertTrue(ntpDarkStatusIcons(-1, 0.35f, -1, 0f))
        assertFalse(ntpDarkStatusIcons(0xFF141414.toInt(), 0f, -1, 0f))
    }

    @Test
    fun scrollingAcrossLightAndDarkNewsScrimsRestoresTheWallpaperContrast() {
        val black = 0xFF000000.toInt()
        val progress = listOf(0f, 0.1f, 1f, 1f, 0.1f, 0f)
        assertEquals(listOf(false, false, true, true, false, false),
            progress.map { ntpDarkStatusIcons(black, 0f, -1, it) })
        assertEquals(listOf(true, true, false, false, true, true),
            progress.map { ntpDarkStatusIcons(-1, 0f, black, it) })
    }

    @Test
    fun topSampleFollowsCenterCropInsteadOfAveragingTheWholePhoto() {
        val black = 0xFF000000.toInt()
        assertEquals(black, ntpTopSample(400, 200, 100, 200, 20) { x, y ->
            if (x in 150..249 && y < 20) black else -1
        })
        assertEquals(-1, ntpTopSample(100, 400, 100, 200, 20) { _, y ->
            if (y in 100..119) -1 else black
        })
        assertEquals(null, ntpTopSample(0, 0, 100, 200, 20) { _, _ -> error("no bitmap") })
    }
}
