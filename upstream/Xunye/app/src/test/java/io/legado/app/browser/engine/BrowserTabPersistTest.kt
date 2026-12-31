package io.legado.app.browser.engine

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserTabPersistTest {
    @Test
    fun legacyPrivateRowCannotBeRestored() {
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("browsesth_browser_tabs", 0).edit()
            .putString("tabs_json", """[{"id":"secret","url":"https://example.org","incognito":true}]""")
            .apply()
        assertTrue(BrowserTabPersist.load(ctx) == null)
    }

    @Test
    fun historyWipeIncludesContinueOfferAtBoundary() {
        val ctx = RuntimeEnvironment.getApplication()
        BrowserContinueStore.init(ctx)
        BrowserContinueStore.record("https://example.org", "Original", false)
        val prefs = ctx.getSharedPreferences("browsesth_browser_continue", 0)
        val saved = prefs.getLong("last_saved_at", 0L)
        val generation = BrowserContinueStore.clears.value
        BrowserContinueStore.clearInRange(saved + 1)
        assertNotNull(BrowserContinueStore.lastPage())
        BrowserContinueStore.clearInRange(saved)
        assertTrue(BrowserContinueStore.lastPage() == null)
        assertTrue(BrowserContinueStore.clears.value > generation)
        BrowserContinueStore.record("https://example.org/again", "Again", false)
        kotlinx.coroutines.runBlocking {
            BrowserClearDataHelper.clear(ctx, setOf(BrowserClearCategory.History), BrowserClearTimeRange.AllTime)
        }
        assertTrue(BrowserContinueStore.lastPage() == null)
    }

    @Test
    fun lockedFlagRoundTripsAndDefaultsFalse() {
        val context = RuntimeEnvironment.getApplication()
        BrowserTabPersist.clear(context)
        val tab = BrowserTab(
            id = "tab-1",
            url = "https://example.com/a",
            title = "A",
            incognito = false,
            locked = true,
        )
        BrowserTabPersist.save(context, listOf(tab), tab.id)
        val loaded = BrowserTabPersist.load(context)
        assertNotNull(loaded)
        assertTrue(loaded!!.first.first().locked)

        // Simulate an old JSON row without the new field.
        val prefs = context.getSharedPreferences("browsesth_browser_tabs", 0)
        prefs.edit().putString(
            "tabs_json",
            """[{"id":"old","url":"https://example.com/b","title":"B","incognito":false,"showHome":false}]""",
        ).putString("active_id", "old").commit()
        val old = BrowserTabPersist.load(context)
        assertFalse(old!!.first.first().locked)
    }

    @Test
    fun incognitoTabsAreNeverPersisted() {
        val context = RuntimeEnvironment.getApplication()
        BrowserTabPersist.clear(context)
        val normal = BrowserTab(
            id = "normal",
            url = "https://example.com/a",
            title = "A",
            incognito = false,
        )
        val incognito = BrowserTab(
            id = "secret",
            url = "https://example.com/secret",
            title = "S",
            incognito = true,
        )
        // active 指向无痕标签时必须回退到常规标签，否则下次启动找不到 active。
        BrowserTabPersist.save(context, listOf(normal, incognito), incognito.id)
        val loaded = BrowserTabPersist.load(context)
        assertNotNull(loaded)
        val (tabs, active) = loaded!!
        assertTrue(tabs.size == 1)
        assertTrue(tabs.first().id == "normal")
        assertTrue(active == "normal")
    }
}
