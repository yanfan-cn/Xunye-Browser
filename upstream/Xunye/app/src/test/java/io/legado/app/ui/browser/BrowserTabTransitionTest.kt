package io.legado.app.ui.browser

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.legado.app.browser.engine.BrowserTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTabTransitionTest {
    private val page = BrowserTab("one", "https://example.org", "Page", false)

    @Test fun ordinaryWebPageIsEligible() {
        assertTrue(canAnimateTab(page))
    }

    @Test fun parkedPageOnlyAnimatesWhenTheCardWillRestoreIt() {
        val parked = page.copy(showHome = true)
        assertFalse(canAnimateTab(parked))
        assertTrue(canAnimateTab(parked, openingCard = true))
        assertFalse(canAnimateTab(parked.copy(incognito = true), openingCard = true))
    }

    @Test fun expansionFitsTheMeasuredViewportWithAMismatchedPreviewAspectRatio() {
        val preview = Size(300f, 600f)
        val viewport = Rect(0f, 60f, 1080f, 1740f)
        val intermediate = Rect(30f, 120f, 960f, 1570f)

        assertEquals(2.8f, tabPreviewScale(preview, viewport, viewport, 0f), 0.001f)
        assertTrue(tabPreviewScale(preview, intermediate, viewport, 0.25f) <= 2.8f)
    }

    @Test fun previewStartsWithTheCardCropWhenItFitsWithinTheFinalScale() {
        val preview = Size(300f, 600f)
        val card = Rect(50f, 100f, 410f, 580f)
        val viewport = Rect(0f, 60f, 1080f, 1980f)

        assertEquals(1.2f, tabPreviewScale(preview, card, viewport, 1f), 0.001f)
    }

    @Test fun neverAnimatePrivateOrHomeSnapshots() {
        assertFalse(canAnimateTab(null))
        assertFalse(canAnimateTab(page.copy(incognito = true)))
        assertFalse(canAnimateTab(page.copy(showHome = true)))
        assertFalse(canAnimateTab(page.copy(url = null)))
    }
}
