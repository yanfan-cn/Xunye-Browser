package io.legado.app.browser.reader

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Both reader entry points resolve cache misses on their IO dispatcher. */
internal object WebChapterLoader {
    fun supports(origin: String?, bookUrl: String) =
        origin == WebArticleBookFactory.ORIGIN || bookUrl.startsWith("browsesth-novel://")

    suspend fun load(
        url: String,
        cached: () -> String?,
        fetch: suspend (String) -> String,
        save: (String) -> Unit,
    ): String? {
        cached()?.takeIf { it.isNotBlank() }?.let { return it }
        if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return null
        val html = fetch(url)
        currentCoroutineContext().ensureActive()
        if (html.isBlank()) return null
        val content = WebArticleBookFactory.normalizeMixedHtml(html, url)
        if (content.isBlank()) return null
        save(content)
        return content
    }
}
