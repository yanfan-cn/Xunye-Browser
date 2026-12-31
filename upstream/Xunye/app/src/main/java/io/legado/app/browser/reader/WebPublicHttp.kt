package io.legado.app.browser.reader

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Separate HTTP stack. No browser cookies, auth, redirect following, disk cache or proxy. */
internal object WebPublicHttp {
    private val sensitive = Regex("""(?i)(?:^|[/_.?&=-])(login|logout|signout|register|auth|token|password|passwd|session|sid|sessionid|ticket|access_token|api_key|pay|buy|delete|captcha|verify|checkout|oauth)(?:$|[/_.?&=-])""")
    private val client by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .proxy(Proxy.NO_PROXY)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addresses = Dns.SYSTEM.lookup(hostname)
                    if (addresses.isEmpty() || addresses.any { !publicAddress(it) }) throw UnknownHostException()
                    return addresses
                }
            })
            .connectTimeout(3, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    internal fun publicAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
            address.isAnyLocalAddress || address.isMulticastAddress) return false
        val bytes = address.address.map { it.toInt() and 255 }
        if (bytes.size == 16) {
            return bytes[0] in 0x20..0x3f && !(bytes[0] == 0x20 && bytes[1] == 0x02) &&
                !(bytes[0] == 0x20 && bytes[1] == 1 && bytes[2] == 0 && bytes[3] == 0)
        }
        return bytes[0] in 1..223 && !(bytes[0] == 100 && bytes[1] in 64..127) &&
            !(bytes[0] == 198 && bytes[1] in 18..19)
    }

    // Literal addresses can bypass the client's DNS callback. Do not start background
    // work for numeric hosts, intranet suffixes or an origin with embedded credentials.
    private fun publicHost(host: String): Boolean {
        val clean = host.trimEnd('.')
        return '.' in clean && ':' !in clean &&
            !clean.matches(Regex("""(?i)(?:0x[0-9a-f]+|[0-9]+)(?:\.(?:0x[0-9a-f]+|[0-9]+))*""")) &&
            listOf(".local", ".localhost", ".internal", ".lan", ".home.arpa").none { clean.endsWith(it) }
    }

    fun allowed(base: String, url: String): Boolean {
        if (url.length !in 8..2048 || !WebSerial.compatible(base, url)) return false
        val u = url.toHttpUrlOrNull() ?: return false
        return u.port == (if (u.isHttps) 443 else 80) && publicHost(u.host) &&
            !sensitive.containsMatchIn(u.pathSegments.joinToString("/") + "?" + u.query.orEmpty())
    }

    fun request(base: String, url: String): Call? {
        if (!allowed(base, url)) return null
        return client.newCall(Request.Builder().url(url).get().build())
    }

    /** Limit the decoded stream too, including transparent gzip. */
    fun bytes(response: Response, limit: Int): ByteArray? {
        if (response.code != 200 || response.body.contentLength() > limit) return null
        val source = response.body.source()
        if (source.request(limit + 1L)) return null
        return source.readByteArray()
    }

    suspend fun document(base: String, url: String): Document? {
        val call = request(base, url) ?: return null
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = cont.resume(null)
                override fun onResponse(call: Call, response: Response) {
                    val doc = runCatching {
                        response.use {
                            val type = it.body.contentType() ?: return@use null
                            if (type.subtype !in setOf("html", "xhtml+xml")) return@use null
                            val body = bytes(it, 1536 * 1024) ?: return@use null
                            val parsed = Jsoup.parse(body.inputStream(), type.charset()?.name(), url)
                            if (blocked(parsed)) null else parsed
                        }
                    }.getOrNull()
                    cont.resume(doc)
                }
            })
        }
    }

    private val blockedText = Regex("""请先登录|登录后(?:才能|继续|查看|阅读)|付费阅读|购买本章|章节已锁|人机验证|安全验证|验证码验证|access denied|just a moment|verify you are human""", RegexOption.IGNORE_CASE)
    fun blocked(doc: Document) = doc.selectFirst("input[type=password],.paywall,#captcha,.g-recaptcha,iframe[src*=captcha]") != null ||
        blockedText.containsMatchIn(doc.title() + " " + doc.body().text().take(1500))
}
