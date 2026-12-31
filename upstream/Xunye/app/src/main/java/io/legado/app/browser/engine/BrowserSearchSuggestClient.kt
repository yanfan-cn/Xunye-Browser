package io.legado.app.browser.engine

import io.legado.app.help.http.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

/** Typed terms never go through the shared client, its interceptors or a redirect. */
object BrowserSearchSuggestClient {
    private const val MAX_BYTES = 64L * 1024
    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun fetch(engine: BrowserSearchEngine, query: String): List<String> {
        val url = BrowserSearchSuggest.suggestUrl(engine, query) ?: return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json,text/javascript,*/*")
                    .header("Cache-Control", "no-store")
                    .build()
                client.newCall(request).await().use { response ->
                    if (!response.isSuccessful) emptyList() else readSuggestions(response.body)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    internal fun readSuggestions(body: ResponseBody): List<String> {
        if (body.contentLength() > MAX_BYTES || body.contentType()?.subtype == "html") return emptyList()
        val source = body.source()
        if (source.request(MAX_BYTES + 1)) return emptyList()
        val bytes = source.readByteArray()
        // Some Chinese engines omit the charset on legacy GBK responses.
        val declared = body.contentType()?.charset()
        val raw = if (declared != null) String(bytes, declared) else try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: java.nio.charset.CharacterCodingException) {
            String(bytes, Charset.forName("GB18030"))
        }
        return BrowserSearchSuggest.parse(raw)
    }
}
