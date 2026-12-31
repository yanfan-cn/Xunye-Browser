package io.legado.app.ui.browser

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.browser.engine.BrowserNtpPrefs
import io.legado.app.browser.engine.BrowserSearchEngine
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserSearchSuggestionsInteractionTest {
    private fun advance(ms: Long = 300L) {
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    }

    @Test
    fun editingDebouncesUsesTheCurrentEngineAndDropsOldResults() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val prefs = BrowserNtpPrefs(activity)
            assertTrue(prefs.onlineSuggestions)
            var text by mutableStateOf("自动回填的标题")
            var session by mutableStateOf("one")
            var incognito by mutableStateOf(false)
            var focused by mutableStateOf(true)
            val requests = mutableListOf<Pair<BrowserSearchEngine, String>>()
            lateinit var suggestions: BrowserSearchSuggestions
            activity.setContent {
                suggestions = rememberBrowserSuggestions(text, focused, incognito, session) { engine, query ->
                    requests += engine to query
                    if (query == "slow") delay(800)
                    listOf(query + "结果")
                }
            }
            fun edit(value: String) {
                suggestions.onEdit(value)
                text = value
            }
            advance()
            edit("https://example.org")
            advance()
            edit("苹")
            advance(90)
            edit("苹果")
            advance(100)
            assertTrue(requests.isEmpty())
            advance()
            assertEquals(listOf(BrowserSearchEngine.Baidu to "苹果"), requests)
            assertEquals(listOf("苹果结果"), suggestions.words)

            prefs.searchEngineId = BrowserSearchEngine.Bing.id
            advance(70)
            assertTrue(suggestions.words.isEmpty())
            advance()
            assertEquals(BrowserSearchEngine.Bing to "苹果", requests.last())
            edit("slow")
            advance()
            edit("new")
            advance(1200)
            assertEquals(listOf("new结果"), suggestions.words)
            assertEquals(4, requests.size)

            edit("private")
            advance(60)
            incognito = true
            advance()
            edit("never")
            advance()
            incognito = false
            advance()
            edit("disabled")
            advance(60)
            prefs.onlineSuggestions = false
            advance()
            edit("also disabled")
            advance()
            prefs.onlineSuggestions = true
            advance()
            edit("other tab")
            advance(60)
            session = "two"
            advance()
            edit("lost focus")
            advance(60)
            focused = false
            advance()
            assertTrue(suggestions.words.isEmpty())
            assertEquals(4, requests.size)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
