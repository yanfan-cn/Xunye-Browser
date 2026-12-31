package io.legado.app.ui.browser

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.legado.app.browser.engine.BrowserNtpPrefs
import io.legado.app.browser.engine.BrowserSearchEngine
import io.legado.app.browser.engine.BrowserSearchSuggest
import io.legado.app.browser.engine.BrowserSearchSuggestClient
import kotlinx.coroutines.delay

internal data class BrowserSearchOptions(val engine: BrowserSearchEngine, val enabled: Boolean)

@Composable
internal fun rememberSearchOptions(): BrowserSearchOptions {
    val context = LocalContext.current
    val prefs = remember(context) { BrowserNtpPrefs(context) }
    fun read() = BrowserSearchOptions(prefs.searchEngine(), prefs.onlineSuggestions)
    var options by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val unsubscribe = prefs.observeSearch { options = read() }
        options = read()
        onDispose(unsubscribe)
    }
    return options
}

internal class BrowserSearchSuggestions(
    val engine: BrowserSearchEngine,
    val words: List<String>,
    val onEdit: (String) -> Unit,
)

/** Only onValueChange can mark an active edit. A URL restored on focus is never a query. */
@Composable
internal fun rememberBrowserSuggestions(
    text: String,
    focused: Boolean,
    incognito: Boolean,
    session: String? = null,
    options: BrowserSearchOptions = rememberSearchOptions(),
    fetch: suspend (BrowserSearchEngine, String) -> List<String> = BrowserSearchSuggestClient::fetch,
): BrowserSearchSuggestions {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = focused && options.enabled && !incognito && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var edited by remember(active, session) { mutableStateOf<String?>(null) }
    val term = if (active && edited == text) BrowserSearchSuggest.searchTerm(text) else null
    // Discard rows immediately on every key change, even if an earlier request ignores cancellation.
    var words by remember(term, options.engine, session) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(term, options.engine, session) {
        if (term == null) return@LaunchedEffect
        delay(200)
        words = fetch(options.engine, term)
    }
    return BrowserSearchSuggestions(options.engine, words) { next ->
        if (next != text) edited = if (active) next else null
    }
}
