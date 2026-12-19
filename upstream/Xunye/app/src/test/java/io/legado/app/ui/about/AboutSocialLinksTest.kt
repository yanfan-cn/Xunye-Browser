package io.legado.app.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-281: fixed profile destinations and ordering. */
class AboutSocialLinksTest {

    @Test
    fun orderIsFixed() {
        assertEquals(
            listOf("Douyin", "Xiaohongshu", "Coolapk", "Bilibili", "X"),
            AboutSocialPlatform.entries.map { it.name },
        )
    }

    @Test
    fun profileIdsMatchTheConfirmedLinks() {
        assertEquals("https://v.douyin.com/Fof7TwOPMzc/", AboutSocialPlatform.Douyin.webUrl)
        assertEquals("https://x.com/Cjiuzang", AboutSocialPlatform.X.webUrl)
        assertEquals(
            "xhsdiscover://user/68c0d554000000001900c9bf",
            AboutSocialPlatform.Xiaohongshu.appUri,
        )
        assertEquals("coolmarket://u/33979031", AboutSocialPlatform.Coolapk.appUri)
        assertEquals("bilibili://space/109045145", AboutSocialPlatform.Bilibili.appUri)
    }

    @Test
    fun webFallbacksAreHttpsAndNonEmpty() {
        AboutSocialPlatform.entries.forEach { platform ->
            assertTrue(platform.webUrl.startsWith("https://"))
            val internal = platform == AboutSocialPlatform.Douyin || platform == AboutSocialPlatform.X
            assertEquals(internal, platform.appUri.isEmpty())
            assertTrue(platform.labelRes != 0)
            assertTrue(platform.iconRes != 0)
        }
    }
}
