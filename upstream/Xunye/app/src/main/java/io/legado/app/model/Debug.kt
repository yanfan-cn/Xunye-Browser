package io.legado.app.model

import android.annotation.SuppressLint
import android.util.Log
import io.legado.app.BuildConfig
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.sortUrls
import io.legado.app.model.rss.Rss
import io.legado.app.utils.HtmlFormatter
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.stackTraceStr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * RSS 规则调试会话。书源解析引擎已移除，这里只保留 RSS 的调试能力。
 */
object Debug {
    private val nextSessionId = AtomicLong()
    private var activeSession: Session? = null
    private var debugSource: String? = null
    private val tasks = mutableListOf<Coroutine<*>>()

    @SuppressLint("ConstantLocale")
    private val debugTimeFormat = SimpleDateFormat("[mm:ss.SSS]", Locale.getDefault())
    private var startTime: Long = System.currentTimeMillis()

    @Synchronized
    fun log(
        sourceUrl: String?,
        msg: String = "",
        print: Boolean = true,
        isHtml: Boolean = false,
        showTime: Boolean = true,
        state: Int = 1
    ) {
        if (BuildConfig.DEBUG) {
            Log.d("sourceDebug", msg)
        }
        //调试信息始终要执行
        val event = Event(
            kind = when (state) {
                -1 -> EventKind.Error
                10 -> EventKind.SearchSource
                20 -> EventKind.InfoSource
                30 -> EventKind.TocSource
                40 -> EventKind.ContentSource
                1000 -> EventKind.Completed
                else -> EventKind.Message
            },
            message = if (isHtml) HtmlFormatter.format(msg) else msg,
            timestamp = System.currentTimeMillis(),
            elapsedMillis = System.currentTimeMillis() - startTime,
        )
        if (debugSource == sourceUrl && print) {
            var printMsg = event.message
            if (showTime) {
                val time = debugTimeFormat.format(Date(System.currentTimeMillis() - startTime))
                printMsg = "$time $printMsg"
            }
            val structuredEvent = event.copy(message = printMsg)
            activeSession?.emit(structuredEvent)
        }
    }

    @Synchronized
    fun log(msg: String?) {
        log(debugSource, if (msg == null) "" else msg, true)
    }

    @Synchronized
    private fun replaceSession(sourceUrl: String): Session {
        tasks.forEach { it.cancel() }
        tasks.clear()
        activeSession?.close()
        debugSource = sourceUrl
        startTime = System.currentTimeMillis()
        return Session(nextSessionId.incrementAndGet(), sourceUrl).also { activeSession = it }
    }

    @Synchronized
    private fun cancel(session: Session) {
        if (activeSession?.id != session.id) return
        tasks.forEach { it.cancel() }
        tasks.clear()
        activeSession = null
        debugSource = null
        session.close()
    }

    val hasActiveSession: Boolean
        @Synchronized get() = activeSession != null

    suspend fun startDebug(scope: CoroutineScope, rssSource: RssSource): Session {
        val session = replaceSession(rssSource.sourceUrl)
        log(debugSource, "︾开始解析")
        val sort = runCatching { rssSource.sortUrls().first() }.getOrElse {
            log(debugSource, it.stackTraceStr, state = -1)
            return session
        }
        Rss.getArticles(scope, sort.first, sort.second, rssSource, 1)
            .onSuccess {
                if (it.first.isEmpty()) {
                    log(debugSource, "⇒列表页解析成功，为空")
                    log(debugSource, "︽解析完成", state = 1000)
                } else {
                    val ruleContent = rssSource.ruleContent
                    if (!rssSource.ruleArticles.isNullOrBlank() && rssSource.ruleDescription.isNullOrBlank()) {
                        log(debugSource, "︽列表页解析完成")
                        log(debugSource, showTime = false)
                        if (ruleContent.isNullOrEmpty()) {
                            log(debugSource, "⇒内容规则为空，默认获取整个网页", state = 1000)
                        } else {
                            rssContentDebug(scope, it.first[0], ruleContent, rssSource)
                        }
                    } else {
                        log(debugSource, "⇒存在描述规则，不解析内容页")
                        log(debugSource, "︽解析完成", state = 1000)
                    }
                }
            }
            .onError {
                log(debugSource, it.stackTraceStr, state = -1)
            }
        return session
    }

    fun startDebug(scope: CoroutineScope, rssSource: RssSource, key: String): Session {
        val session = replaceSession(rssSource.sourceUrl)
        when {
            key.contains("@js:") -> {
                val ruleContent = rssSource.ruleContent
                if (ruleContent.isNullOrEmpty()) {
                    log(debugSource, "⇒内容规则为空，默认获取整个网页", state = 1000)
                } else {
                    val rssArticle = RssArticle()
                    rssArticle.origin = rssSource.sourceUrl
                    rssArticle.link = key
                    log(debugSource, "⇒开始解析@js:链接:$key")
                    rssContentDebug(scope, rssArticle, ruleContent, rssSource)
                }
            }

            key.contains("::") -> {
                val name = key.substringBefore("::")
                val url = key.substringAfter("::")
                log(debugSource, "⇒开始访问分类页:$url")
                log(debugSource, "︾开始解析分类页")
                rssSortDebug(scope, rssSource, name, url)
            }

            key.isAbsUrl() -> {
                val ruleContent = rssSource.ruleContent
                if (!rssSource.ruleArticles.isNullOrBlank() && rssSource.ruleDescription.isNullOrBlank()) {
                    if (ruleContent.isNullOrEmpty()) {
                        log(debugSource, "⇒内容规则为空，默认获取整个网页", state = 1000)
                    } else {
                        val rssArticle = RssArticle()
                        rssArticle.origin = rssSource.sourceUrl
                        rssArticle.link = key
                        log(debugSource, "⇒开始访问内容页:$key")
                        rssContentDebug(scope, rssArticle, ruleContent, rssSource)
                    }
                } else {
                    log(debugSource, "⇒存在描述规则，不解析内容页")
                    log(debugSource, "︽解析完成", state = 1000)
                }
            }

            else -> {
                val searchUrl = rssSource.searchUrl
                if (searchUrl.isNullOrEmpty()) {
                    log(debugSource, "⇒搜索URL为空", state = -1)
                    return session
                }
                log(debugSource, "⇒开始搜索关键字:$key")
                log(debugSource, "︾开始解析搜索页")
                rssSortDebug(scope, rssSource, "搜索", searchUrl, key)
            }
        }
        return session
    }

    private fun rssSortDebug(
        scope: CoroutineScope,
        rssSource: RssSource,
        name: String,
        url: String,
        key: String? = null
    ) {
        Rss.getArticles(scope, name, url, rssSource, 1, key)
            .onSuccess {
                if (it.first.isEmpty()) {
                    log(debugSource, "⇒列表页解析成功，为空")
                    log(debugSource, "︽解析完成", state = 1000)
                } else {
                    val ruleContent = rssSource.ruleContent
                    if (!rssSource.ruleArticles.isNullOrBlank() && rssSource.ruleDescription.isNullOrBlank()) {
                        log(debugSource, "︽列表页解析完成")
                        log(debugSource, showTime = false)
                        if (ruleContent.isNullOrEmpty()) {
                            log(debugSource, "⇒内容规则为空，默认获取整个网页", state = 1000)
                        } else {
                            rssContentDebug(scope, it.first[0], ruleContent, rssSource)
                        }
                    } else {
                        log(debugSource, "⇒存在描述规则，不解析内容页")
                        log(debugSource, "︽解析完成", state = 1000)
                    }
                }
            }
            .onError {
                log(debugSource, it.stackTraceStr, state = -1)
            }
    }

    private fun rssContentDebug(
        scope: CoroutineScope,
        rssArticle: RssArticle,
        ruleContent: String,
        rssSource: RssSource
    ) {
        log(debugSource, "︾开始解析内容页")
        Rss.getContent(scope, rssArticle, ruleContent, rssSource)
            .onSuccess {
                log(debugSource, it)
                log(debugSource, "︽内容页解析完成", state = 1000)
            }
            .onError {
                log(debugSource, it.stackTraceStr, state = -1)
            }
    }

    enum class EventKind {
        Message, SearchSource, InfoSource, TocSource, ContentSource, Error, Completed;

        val isSourcePayload: Boolean
            get() = this == SearchSource || this == InfoSource || this == TocSource || this == ContentSource
        val isTerminal: Boolean get() = this == Error || this == Completed
    }

    data class Event(
        val kind: EventKind,
        val message: String,
        val timestamp: Long,
        val elapsedMillis: Long,
    )

    class Session internal constructor(
        internal val id: Long,
        val sourceUrl: String,
    ) {
        private val channel = Channel<Event>(Channel.UNLIMITED)
        val events: Flow<Event> = channel.receiveAsFlow()

        internal fun emit(event: Event) {
            channel.trySend(event)
            if (event.kind == EventKind.Error || event.kind == EventKind.Completed) {
                if (activeSession?.id == id) {
                    activeSession = null
                    debugSource = null
                }
                close()
            }
        }

        internal fun close() {
            channel.close()
        }

        fun cancel() {
            Debug.cancel(this)
        }
    }
}
