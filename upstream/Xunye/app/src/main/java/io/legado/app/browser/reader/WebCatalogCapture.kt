package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocResult

/** One visible directory in one regular tab, retained only until the next document.
 * User-expanded, script-only lists never need replaying the site's form or POST. */
internal class WebCatalogCapture {
    private var generation = 0L
    private var watching: String? = null
    private var pending: Snapshot? = null

    private data class Snapshot(val url: String, val raw: String, val generation: Long)

    fun navigating() {
        generation++
        watching = null
        if (pending?.generation != generation - 1) pending = null
    }

    fun pageReady(url: String, evaluate: (String, (String?) -> Unit) -> Unit) {
        if (!WebPublicHttp.allowed(url, url)) return
        val token = generation
        evaluate(WebTocDiscoverJs.HAS_DIRECTORY) { result ->
            if (token == generation) watching = url.takeIf { result == "true" }
        }
    }

    fun onDown(url: String?, evaluate: (String, (String?) -> Unit) -> Unit) {
        val directory = watching?.takeIf { it == url } ?: return
        val token = generation
        evaluate(WebTocDiscoverJs.DIRECTORY_SCRIPT) { raw ->
            if (generation in token..(token + 1) && !raw.isNullOrBlank() && raw.length <= 2_000_000) {
                pending = Snapshot(directory, raw, token)
            }
        }
    }

    fun evidence(): ((String, TocResult) -> TocResult)? {
        val captured = pending ?: return null
        return { page, live ->
            val rows = WebChapterHttpFetcher.parseToc(captured.raw, captured.url)?.chapters.orEmpty()
            merge(page, live, captured.url, rows)
        }
    }

    companion object {
        fun merge(
            page: String,
            live: TocResult,
            directory: String,
            rows: List<WebChapterHttpFetcher.TocChapter>,
        ): TocResult {
            if (rows.size <= live.chapters.size || !WebPublicHttp.allowed(page, directory)) return live
            if (live.catalogHint.isNotEmpty() && WebSerial.key(live.catalogHint) != WebSerial.key(directory)) return live
            val key = WebSerial.key(page)
            val matching = rows.filter { WebPublicHttp.allowed(page, it.url) && WebSerial.related(page, it.url) }
            if (matching.size <= live.chapters.size || matching.none { WebSerial.key(it.url) == key }) return live
            // Do not turn an unrelated list of recommendations into a directory.
            if (live.catalogHint.isEmpty() && !WebSerial.hasCommonWork(page, directory) &&
                matching.none { it.url == live.prevChapter || it.url == live.nextChapter }) return live
            return live.copy(seriesUrl = WebSerial.key(directory), catalogHint = directory, chapters = matching)
        }
    }
}
