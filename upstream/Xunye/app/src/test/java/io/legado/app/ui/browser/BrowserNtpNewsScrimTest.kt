package io.legado.app.ui.browser

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserNtpNewsScrimTest {
    @Test
    fun onlyPortraitPhonesUseHomeScrimsIncludingAfterRotation() {
        val portrait = Configuration.ORIENTATION_PORTRAIT
        val landscape = Configuration.ORIENTATION_LANDSCAPE
        val layouts = listOf(
            false to portrait, false to landscape, true to landscape, true to portrait,
            false to Configuration.ORIENTATION_UNDEFINED, false to portrait,
        )
        assertEquals(
            listOf(true, false, false, false, false, true),
            layouts.map { (tablet, orientation) -> TabletBrowserLayout.isPhonePortrait(tablet, orientation) },
        )
    }

    @Test
    fun onlyOverlappingNewsFadesInAndScrollingBackClearsTheBar() {
        for (bar in listOf(44f, 90f, 244f)) {
            fun strength(offset: Float) = BrowserUiTokens.newsScrimProgress(bar + offset, bar, 48f)
            assertEquals(0f, strength(Float.POSITIVE_INFINITY), 0f)
            assertEquals(0f, strength(96f), 0f)
            assertEquals(0f, strength(48f), 0f)
            assertEquals(0f, strength(24f), 0f)
            assertEquals(0f, strength(1f), 0f)
            assertEquals(0f, strength(0f), 0f)
            assertEquals(0.5f, strength(-24f), 0f)
            assertEquals(1f, strength(-48f), 0f)
            assertEquals(1f, strength(-1000f), 0f)
            assertEquals(0.25f, strength(-12f), 0f)
            assertEquals(0f, strength(0f), 0f)
            assertEquals(0f, strength(50f), 0f)
        }
    }

    @Test
    fun invalidMeasurementsStayClearAndBottomNavKeepsItsOwnOpacity() {
        assertEquals(0f, BrowserUiTokens.newsScrimProgress(0f, 0f, 48f), 0f)
        assertEquals(0f, BrowserUiTokens.newsScrimProgress(Float.NaN, 90f, 48f), 0f)
        assertEquals(0f, BrowserUiTokens.newsScrimProgress(0f, 90f, 0f), 0f)
        assertEquals(0.52f, BrowserUiTokens.ntpScrimEdgeAlpha(false), 0f)
        assertEquals(0.62f, BrowserUiTokens.ntpScrimEdgeAlpha(true), 0f)
    }
}
