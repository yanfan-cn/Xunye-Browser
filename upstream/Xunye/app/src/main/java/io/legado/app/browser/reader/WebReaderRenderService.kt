package io.legado.app.browser.reader

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** Non-exported, dedicated WebView data directory. No JavaScript bridge, file access or user profile. */
internal class WebReaderRenderService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var task: Job? = null
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        val reply = message.replyTo ?: return@Handler true
        val url = message.data.getString("url") ?: return@Handler true
        val directory = message.data.getBoolean("directory")
        task?.cancel()
        task = scope.launch {
            val html = runCatching { withTimeoutOrNull(8500) { render(url, directory) } }.getOrNull()
            val response = Message.obtain(null, 2).apply {
                data = Bundle().apply { putString("html", html?.takeIf { it.length <= 280000 }) }
            }
            runCatching { reply.send(response) }
        }
        true
    })

    override fun onBind(intent: Intent): IBinder = messenger.binder
    override fun onUnbind(intent: Intent): Boolean {
        task?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun render(url: String, directory: Boolean): String? {
        if (!directoryReady) return null
        val html = withContext(Dispatchers.IO) {
            val doc = WebPublicHttp.document(url, url) ?: return@withContext null
            doc.select("base,meta[http-equiv=refresh],iframe,object,embed,link[rel=preconnect],link[rel=dns-prefetch]").remove()
            doc.head().prependElement("meta").attr("http-equiv", "Content-Security-Policy").attr(
                "content", "default-src 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; " +
                    "connect-src 'self'; worker-src 'none'; form-action 'none'; base-uri 'none'; frame-src 'none'"
            )
            doc.outerHtml()
        } ?: return null
        val client = PublicResources(url)
        CookieManager.getInstance().setAcceptCookie(false)
        val view = WebView(this)
        try {
            view.webViewClient = client
            view.setDownloadListener { _, _, _, _, _ -> }
            view.settings.apply {
                blockNetworkLoads = true
                allowFileAccess = false
                allowContentAccess = false
                domStorageEnabled = false
                loadsImagesAutomatically = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                javaScriptCanOpenWindowsAutomatically = false
                setGeolocationEnabled(false)
                javaScriptEnabled = true
            }
            view.layout(0, 0, 900, 1600)
            view.loadDataWithBaseURL(url, html, "text/html", "UTF-8", null)
            var clicked = 0
            var previous = ""
            var stable = 0
            repeat(10) {
                delay(370)
                if (client.gone) return null
                val snapshot = eval(view, SNAPSHOT)
                if (snapshot.length > 280000) return previous.takeIf { it.isNotEmpty() }
                // Leave time for the last asynchronous append before taking the final snapshot.
                val expanded = directory && clicked < 4 && it in 1..7 && it % 2 == 1 && eval(view, MORE) == "yes"
                if (expanded) clicked++
                if (!directory && it < 5) view.evaluateJavascript("window.scrollBy(0,innerHeight||800)", null)
                stable = if (snapshot == previous && !expanded) stable + 1 else 0
                previous = snapshot
                if (it >= 5 && stable >= 3) return previous
            }
            return previous
        } finally {
            client.close()
            if (!client.gone) {
                view.stopLoading()
                view.clearCache(true)
                view.clearHistory()
            }
            view.destroy()
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies(null)
        }
    }

    private suspend fun eval(view: WebView, js: String) = suspendCancellableCoroutine<String> { cont ->
        view.evaluateJavascript(js) { raw ->
            if (cont.isActive) cont.resume(runCatching { JsonParser.parseString(raw).asString }.getOrDefault(""))
        }
    }

    private class PublicResources(private val base: String) : WebViewClient() {
        private val calls = ConcurrentHashMap.newKeySet<Call>()
        private val remaining = AtomicInteger(16)
        @Volatile private var closed = false
        var gone = false

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            gone = true
            close()
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val denied = WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), null)
            if (closed || request.isForMainFrame || request.method != "GET" || remaining.decrementAndGet() < 0) return denied
            val call = WebPublicHttp.request(base, request.url.toString()) ?: return denied
            calls.add(call)
            return try {
                if (closed) return denied
                call.execute().use {
                    val mime = it.body.contentType()?.let { t -> t.type + "/" + t.subtype } ?: return denied
                    if (mime !in setOf("text/javascript", "application/javascript", "application/json", "text/json",
                            "text/css", "text/plain", "text/html")) return denied
                    val bytes = WebPublicHttp.bytes(it, 384 * 1024) ?: return denied
                    WebResourceResponse(mime, "UTF-8", bytes.inputStream())
                }
            } catch (_: Exception) {
                denied
            } finally {
                calls.remove(call)
            }
        }

        fun close() {
            closed = true
            calls.forEach { it.cancel() }
        }
    }

    companion object {
        var directoryReady = false
        private const val SNAPSHOT = """
            (function(){
              if (!document.body) return '';
              const root=document.body.cloneNode(true);
              root.querySelectorAll('noscript,script,style,svg,iframe,object,embed,video,audio,form,footer').forEach(e=>e.remove());
              return root.innerHTML.slice(0,280001);
            })()
        """
        private const val MORE = """
            (function(){
              const controls = 'button,[role=button],a';
              for (const el of document.querySelectorAll(controls + ',span,div')) {
                if (el.children.length>1 || el.disabled || el.getAttribute('aria-disabled') === 'true' ||
                    !el.getClientRects().length || el.querySelector(controls)) continue;
                if ((el.tagName === 'DIV' || el.tagName === 'SPAN') && el.closest(controls)) continue;
                const s=(el.innerText||'').trim().replace(/\s+/g,'');
                if (s.length>18 || !/^(?:(?:大人[，,]?)?(?:点击|加载|查看|展开)?更多(?:章[节節]|[话話章回])(?:点这里)?|loadmorechapters)$/i.test(s)) continue;
                if (el.closest('form,aside,.ad,.ads,[class*=recommend]') || el.querySelector('a[href]')) continue;
                const a=el.closest('a');
                if (a && !/^(?:#|javascript:void\(0\);?)?$/i.test(a.getAttribute('href')||'')) continue;
                const count = document.querySelectorAll('a[href],[data-url],[data-href]').length;
                if (el.dataset && el.dataset.xunyeExpandedAt === String(count)) continue;
                if (el.dataset) el.dataset.xunyeExpandedAt = String(count);
                el.click();
                return 'yes';
              }
              return '';
            })()
        """
    }
}
