package io.legado.app.ui.browser

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import io.legado.app.R
import io.legado.app.browser.engine.BrowserNtpNews.Edition
import io.legado.app.browser.engine.BrowserNtpNews.Source
import io.legado.app.browser.engine.BrowserNtpNews.Topic
import io.legado.app.browser.engine.BrowserNtpNews.SourceFlags
import io.legado.app.browser.engine.BrowserNtpPrefs
import io.legado.app.ui.controlsNamed
import io.legado.app.ui.setTestControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import splitties.init.injectAsAppCtx

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-rCN")
class BrowserNtpNewsSourceDialogTest {
    @Test
    fun multipleEditsAreAppliedTogetherAndCancelledDraftsAreDiscarded() {
        org.robolectric.RuntimeEnvironment.getApplication().injectAsAppCtx()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val prefs = BrowserNtpPrefs(activity)
            val all = SourceFlags.defaults(Edition.Simplified)
            assertEquals(all, prefs.newsSources)
            var visible by mutableStateOf(true)
            var writes = 0
            val frames = activity.setTestControls {
                if (visible) {
                    NtpNewsSourceDialog(
                        initial = prefs.newsSources,
                        onDismiss = { visible = false },
                        onApply = {
                            prefs.newsSources = it
                            writes++
                            visible = false
                        },
                    )
                }
            }
            fun click(label: Int) {
                frames.layout(activity.window.decorView)
                val window = checkNotNull(ShadowDialog.getLatestDialog()).window!!
                frames.layout(window.decorView)
                val button = window.decorView.controlsNamed(activity.getString(label)).single()
                button[SemanticsActions.OnClick].action!!.invoke()
                frames.layout(activity.window.decorView)
            }
            click(Source.Sina.labelRes)
            click(Source.BbcZh.labelRes)
            assertEquals(0, writes)
            click(R.string.cancel)
            assertEquals(all, prefs.newsSources)
            visible = true
            click(R.string.x_browser_a_news_apply)
            assertEquals(0, writes)
            visible = true
            click(Source.Tencent.labelRes)
            click(Source.NetEase.labelRes)
            click(R.string.x_browser_a_news_apply)
            assertEquals(1, writes)
            assertEquals(all.copy(sources = all.sources - Source.Tencent - Source.NetEase, automatic = false), BrowserNtpPrefs(activity).newsSources)
            visible = true
            click(Source.Sina.labelRes)
            click(Source.Sspai.labelRes)
            click(Source.BbcZh.labelRes)
            click(R.string.x_browser_a_news_apply)
            assertEquals(2, writes)
            assertTrue(prefs.newsSources.enabledSources.isEmpty())
            assertTrue(prefs.newsFeedEnabled)
            visible = true
            click(R.string.x_browser_a_news_reset)
            click(R.string.x_browser_a_news_interests)
            click(Topic.Entertainment.labelRes)
            click(Topic.Sport.labelRes)
            click(R.string.x_browser_a_news_apply)
            assertEquals(all.copy(topics = setOf(Topic.Entertainment, Topic.Sport)), prefs.newsSources)
            visible = true
            click(R.string.x_browser_a_news_clear)
            click(R.string.x_browser_a_news_apply)
            assertEquals(all, prefs.newsSources)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun preferencesFollowEffectiveLanguageUntilAnExplicitSelectionAndRespectOldKeys() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        fun prefsFor(language: String): BrowserNtpPrefs {
            val config = android.content.res.Configuration(app.resources.configuration)
            config.setLocale(java.util.Locale.forLanguageTag(language))
            return BrowserNtpPrefs(app.createConfigurationContext(config))
        }
        val en = prefsFor("en")
        val tw = prefsFor("zh-TW")
        val cn = prefsFor("zh-CN")
        assertEquals(SourceFlags.defaults(Edition.English), en.newsSources)
        assertEquals(SourceFlags.defaults(Edition.Taiwan), tw.newsSources)
        val old = app.getSharedPreferences(BrowserNtpPrefs.PREFS_NAME, 0)
        old.edit().putBoolean("news_source_sina", false).apply()
        assertEquals(SourceFlags.defaults(Edition.Simplified).sources - Source.Sina, en.newsSources.sources)
        cn.newsSources = SourceFlags(emptySet())
        assertTrue(tw.newsSources.sources.isEmpty())
        en.newsSources = SourceFlags.defaults(Edition.English).copy(topics = setOf(Topic.Games))
        assertEquals(SourceFlags.defaults(Edition.Simplified).copy(topics = setOf(Topic.Games)), cn.newsSources)
        assertEquals(SourceFlags.defaults(Edition.HongKong).sources, prefsFor("zh-HK").newsSources.sources)
    }
}
