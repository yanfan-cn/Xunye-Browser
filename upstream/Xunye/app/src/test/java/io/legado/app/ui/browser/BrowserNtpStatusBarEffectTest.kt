package io.legado.app.ui.browser

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import io.legado.app.ui.setTestControls
import io.legado.app.ui.theme.LocalAppUiConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserNtpStatusBarEffectTest {
    @Test
    fun scrollAloneUpdatesIconsAndHiddenOrPausedPagesReleaseTheWindow() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val root = activity.window.decorView
            val progress = mutableFloatStateOf(0f)
            val show = mutableStateOf(true)
            var icons: Boolean? = null
            val host = object : NtpStatusBarHost {
                override fun applyHomeStatusBar(darkIcons: Boolean) { icons = darkIcons }
                override fun releaseHomeStatusBar(themeDarkIcons: Boolean) { icons = null }
            }
            val frames = activity.setTestControls {
                val ui = LocalAppUiConfiguration.current
                val shell = ui.appShell.copy(showStatusBar = show.value)
                CompositionLocalProvider(LocalAppUiConfiguration provides ui.copy(appShell = shell)) {
                    NtpStatusBarEffect(0xFF000000.toInt(), 0f, -1, progress, host)
                }
            }
            frames.layout(root)
            assertEquals(false, icons)
            progress.floatValue = 1f
            frames.layout(root)
            assertEquals(true, icons)
            progress.floatValue = 0f
            frames.layout(root)
            assertEquals(false, icons)
            show.value = false
            frames.layout(root)
            assertNull(icons)
            show.value = true
            frames.layout(root)
            assertEquals(false, icons)
            controller.pause()
            frames.layout(root)
            assertNull(icons)
            controller.resume()
            frames.layout(root)
            assertEquals(false, icons)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
