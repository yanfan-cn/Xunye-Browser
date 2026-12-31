package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-279/280: wire format and scripts for page scroll telemetry. */
class BrowserScrollBridgeTest {

    @Test
    fun parsesAValidSampleWithEncodedHref() {
        val metrics = BrowserScrollBridge.parse(
            "1200|2400|-1500|https%3A%2F%2Fexample.com%2Fnovel%3Fp%3D2|0",
        )
        assertNotNull(metrics)
        assertEquals("https://example.com/novel?p=2", metrics!!.url)
        assertEquals(1200, metrics.y)
        assertEquals(2400, metrics.max)
        assertEquals(-1500, metrics.velocity)
        assertFalse(metrics.leaving)
        assertEquals(0.5f, metrics.fraction, 0.0001f)
    }

    @Test
    fun parsesLeaveFlag() {
        val metrics = BrowserScrollBridge.parse("10|20|0|https%3A%2F%2Fa.test%2F|1")
        assertNotNull(metrics)
        assertTrue(metrics!!.leaving)
    }

    @Test
    fun rejectsMalformedOrNonHttpSamples() {
        assertNull(BrowserScrollBridge.parse(""))
        assertNull(BrowserScrollBridge.parse("1|2|3"))
        assertNull(BrowserScrollBridge.parse("x|2|3|https%3A%2F%2Fa.test%2F|0"))
        assertNull(BrowserScrollBridge.parse("1|2|3|ftp%3A%2F%2Fa.test%2F|0"))
        assertNull(BrowserScrollBridge.parse("1|2|3||0"))
    }

    @Test
    fun negativeValuesAreClamped() {
        val metrics = BrowserScrollBridge.parse("-8|-9|-999999|https%3A%2F%2Fa.test%2F|0")
        assertNotNull(metrics)
        assertEquals(0, metrics!!.y)
        assertEquals(0, metrics.max)
        assertEquals(-100_000, metrics.velocity)
        assertEquals(0f, metrics.fraction, 0.0001f)
    }

    @Test
    fun hookReportsRealHrefAndFlushesOnHide() {
        val js = BrowserScrollBridge.HOOK_JS
        assertTrue(js.contains("location.href"))
        assertTrue(js.contains("pagehide"))
        assertTrue(js.contains("visibilitychange"))
        assertTrue(js.contains("scrollRestoration"))
        assertTrue(js.contains(BrowserScrollBridge.STATE_PREFIX))
        assertTrue(js.contains("requestAnimationFrame"))
        assertTrue(js.contains("scrollToFraction"))
        assertTrue(js.contains("__xunyeScrollBridge"))
    }

    @Test
    fun restoreScriptWaitsAndYieldsToTheUser() {
        val js = BrowserScrollBridge.restoreScript(900)
        assertTrue(js.contains("var target=900"))
        assertTrue(js.contains("touchstart"))
        assertTrue(js.contains("wheel"))
        assertTrue(js.contains("keydown"))
        assertTrue(js.contains("2400"))
        // SPEC-279 R3: never write 0 from a stale/unknown document height, and keep
        // correcting for the whole window instead of stopping at the first hit.
        assertTrue(js.contains("function maxNow"))
        assertTrue(js.contains("target>0 && max>8"))
        assertTrue(js.contains("window.addEventListener('scroll'"))
        assertTrue(js.contains("deadline"))
        assertFalse(js.contains("max+3<target"))
    }

    @Test
    fun fractionScriptUsesALocaleIndependentNumberAndBridge() {
        val js = BrowserScrollBridge.scrollToFractionScript(0.5f)
        assertTrue(js.contains("var f=0.50000"))
        assertTrue(js.contains("__xunyeScrollBridge"))
        assertTrue(js.contains("bridge.scrollToFraction(f)"))
    }

    @Test
    fun pageCanVetoOnlyTheCurrentPullWithoutChangingExistingSamples() {
        val sample = "0|200|0|https%3A%2F%2Fa.test%2F|0"
        assertFalse(BrowserScrollBridge.parse(sample)!!.blocksPull)
        val blocked = BrowserScrollBridge.parse("$sample|1")!!
        assertTrue(blocked.blocksPull)
        assertFalse(blocked.leaving)
        assertEquals(0, blocked.y)
    }
}
