package io.legado.app.browser.reader

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import splitties.init.appCtx

/** One bounded render at a time. The service never receives the browser or a session token. */
internal object WebReaderRenderer {
    private val slot = Mutex()

    suspend fun render(url: String, directory: Boolean): Document? {
        if (Build.VERSION.SDK_INT < 28 || !WebPublicHttp.allowed(url, url)) return null
        return withTimeoutOrNull(9500) {
            slot.withLock {
                val data = CompletableDeferred<String?>()
                val reply = Messenger(Handler(Looper.getMainLooper()) {
                    data.complete(it.data.getString("html"))
                    true
                })
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName, service: IBinder) {
                        if (!data.isActive) return
                        val msg = Message.obtain(null, 1).apply {
                            replyTo = reply
                            this.data = Bundle().apply {
                                putString("url", url)
                                putBoolean("directory", directory)
                            }
                        }
                        runCatching { Messenger(service).send(msg) }.onFailure { data.complete(null) }
                    }

                    override fun onServiceDisconnected(name: ComponentName) { data.complete(null) }
                    override fun onBindingDied(name: ComponentName) { data.complete(null) }
                    override fun onNullBinding(name: ComponentName) { data.complete(null) }
                }
                val intent = Intent(appCtx, WebReaderRenderService::class.java)
                if (!appCtx.bindService(intent, connection, Context.BIND_AUTO_CREATE)) return@withLock null
                try {
                    val html = data.await() ?: return@withLock null
                    Jsoup.parse(html, url).takeUnless(WebPublicHttp::blocked)
                } finally {
                    data.cancel()
                    appCtx.unbindService(connection)
                }
            }
        }
    }
}
