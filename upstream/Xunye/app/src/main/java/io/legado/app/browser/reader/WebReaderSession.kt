package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.browser.reader.WebChapterHttpFetcher.TocResult
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.book.BookHelp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Owns the extra work for exactly one mounted reader. No background worker or tab survives close. */
internal class WebReaderSession private constructor(
    val bookUrl: String,
    val target: Int,
    private val source: String,
    private val catalog: String,
    private val manga: Boolean,
    private val enabled: Boolean,
    private val opening: Opening?,
) {
    private data class Opening(
        val page: String,
        val hint: TocResult?,
        val initial: String?,
        val fromIndex: Int,
        val fromPos: Int,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean()
    private val changes = Mutex()
    private val navigation = ConcurrentHashMap<String, TocResult>()
    @Volatile private var updateView: ((WebBookStore.Change) -> Unit)? = null
    private val active get() = scope.isActive && current[bookUrl] === this

    fun close() {
        current.remove(bookUrl, this)
        scope.cancel()
        updateView = null
    }

    fun afterFirstPage(onUpdated: (WebBookStore.Change) -> Unit) {
        if (!enabled || !active || !started.compareAndSet(false, true)) return
        updateView = onUpdated
        scope.launch {
            try {
                val dao = appDb.bookChapterDao
                val book = appDb.bookDao.getBook(bookUrl) ?: return@launch
                val row = dao.getChapter(bookUrl, target) ?: return@launch
                val page = row.url
                if (!WebPublicHttp.allowed(source, page)) return@launch
                val hint = opening?.takeIf { WebSerial.key(it.page) == WebSerial.key(page) }?.hint
                val anchors = dao.getChapterList(bookUrl).mapTo(hashSetOf()) { WebSerial.key(it.url) }
                val directory = async {
                    val link = hint?.catalogHint?.takeIf { it.isNotBlank() } ?: catalog
                    if (link.isNotBlank()) {
                        WebPublicPages.catalog(page, link, anchors)
                    } else if (anchors.size > 1 || hint?.chapterButtons == true) {
                        // A first visit can have only neighbours, or a collapsed chapter menu.
                        // Inspect the public HTML too, without probing guessed directory paths.
                        val html = WebPublicHttp.document(source, page) ?: return@async emptyList()
                        val nav = WebPublicPages.evidence(html, false)
                        when {
                            nav.catalogHint.isNotBlank() -> WebPublicPages.catalog(page, nav.catalogHint, anchors)
                            WebPublicPages.verified(page, anchors, nav.chapters) ->
                                nav.chapters.filter { WebPublicHttp.allowed(page, it.url) }
                            else -> emptyList()
                        }
                    } else emptyList()
                }
                var refreshed = false
                val original = opening?.initial
                if (!original.isNullOrBlank() && hint != null && (hint.nextPage.isNotBlank() || manga && hint.pendingStrip)) {
                    val full = WebPublicPages.chapter(page, manga, original, hint)
                    currentCoroutineContext().ensureActive()
                    if (active && full.length > original.length && BookHelp.getContent(book, row) == original) {
                        BookHelp.saveText(book, row, full)
                        refreshed = true
                    }
                }
                val found = directory.await()
                if (!active || !refreshed && found.isEmpty()) return@launch
                publish(page, found, refreshed)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Optional enrichment cannot invalidate an already readable chapter.
            }
        }
    }

    private suspend fun publish(page: String, chapters: List<TocChapter>, refreshed: Boolean) {
        changes.withLock {
            val change = WebBookStore.expand(bookUrl, page, chapters) { active } ?: return
            if (refreshed || change.titlesChanged || change.before != change.after) {
                withContext(Dispatchers.Main.immediate) {
                    if (active) updateView?.invoke(change)
                }
            }
        }
    }

    /** A neighbour-only site grows by one link when the reader actually reaches the edge.
     * Warming an adjacent chapter must never start a chain of speculative requests. */
    private fun reached(index: Int) {
        if (!enabled || !active || updateView == null || navigation.isEmpty()) return
        scope.launch {
            try {
                val dao = appDb.bookChapterDao
                val last = dao.getChapterCount(bookUrl) - 1
                if (index != 0 && index != last) return@launch
                val row = dao.getChapter(bookUrl, index) ?: return@launch
                val nav = navigation.remove(row.url) ?: return@launch
                val known = dao.getChapterList(bookUrl).mapTo(hashSetOf()) { WebSerial.key(it.url) }
                fun extra(url: String) = WebPublicHttp.allowed(source, url) && WebSerial.key(url) !in known
                val links = buildList {
                    if (index == 0 && extra(nav.prevChapter)) add(TocChapter("", nav.prevChapter))
                    add(TocChapter(row.title, row.url))
                    if (index == last && extra(nav.nextChapter)) add(TocChapter("", nav.nextChapter))
                }
                if (links.size > 1) publish(row.url, links, false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the existing window.
            }
        }
    }

    companion object {
        fun visible(bookUrl: String, index: Int) { current[bookUrl]?.reached(index) }

        private val pending = LinkedHashMap<String, Opening>()
        private val current = ConcurrentHashMap<String, WebReaderSession>()
        // A remount (rotation or tablet host change) cannot silently upgrade an offline launch.
        private val offline = ConcurrentHashMap.newKeySet<String>()

        @Synchronized
        fun prepare(change: WebBookStore.Change, hint: TocResult?, initial: String?) {
            val book = change.book
            current[book.bookUrl]?.close()
            if (hint == null) offline.add(book.bookUrl) else offline.remove(book.bookUrl)
            pending[book.bookUrl] = Opening(
                change.current.url, hint, initial?.takeIf { !hint?.nextPage.isNullOrBlank() || hint?.pendingStrip == true },
                book.durChapterIndex, book.durChapterPos,
            )
            while (pending.size > 4) pending.remove(pending.keys.first())
        }

        /** Called on the reader's IO dispatcher, before the first window is requested. */
        fun attach(book: Book, index: Int = book.durChapterIndex): WebReaderSession? {
            val url = book.bookUrl
            if (!WebChapterOrder.supports(url)) return null
            val first = appDb.bookChapterDao.storedChapter(url, 0) ?: return null
            val launch = synchronized(this) { pending.remove(url) }
            val target = if (launch != null && launch.fromIndex == book.durChapterIndex &&
                launch.fromPos == book.durChapterPos) {
                appDb.bookChapterDao.getChapterList(url).indexOfFirst { it.url == launch.page }.takeIf { it >= 0 }
            } else null
            val vars = first.variableMap
            val enabled = url !in offline &&
                (if (launch != null) launch.hint != null else vars[WebChapterOrder.PUBLIC] != "0")
            val session = WebReaderSession(
                url, target ?: index, book.customIntro?.takeIf { it.isNotBlank() } ?: first.url,
                vars[WebChapterOrder.CATALOG].orEmpty(), book.origin == WebMangaBookFactory.ORIGIN, enabled, launch,
            )
            current.put(url, session)?.close()
            return session
        }

        suspend fun fetch(bookUrl: String, url: String): String {
            val owner = current[bookUrl] ?: return ""
            if (!owner.enabled || !owner.active || !WebPublicHttp.allowed(owner.source, url)) return ""
            val request = owner.scope.async {
                WebPublicPages.chapter(url, owner.manga) { nav ->
                    if (owner.navigation.size >= 8) owner.navigation.clear()
                    owner.navigation[url] = nav.copy(chapters = emptyList())
                }
            }
            return try {
                request.await().takeIf { owner.active }.orEmpty()
            } finally {
                request.cancel()
            }
        }
    }
}
