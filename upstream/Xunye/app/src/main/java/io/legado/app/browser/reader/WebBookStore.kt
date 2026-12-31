package io.legado.app.browser.reader

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.browser.reader.WebChapterHttpFetcher.TocResult
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.BookHelp
import java.security.MessageDigest
import java.util.concurrent.Callable

/** Writers use immutable storage keys. Readers see a consecutive sequence, including older volumes. */
internal object WebBookStore {
    data class Change(
        val book: Book,
        val current: BookChapter,
        val before: List<Int>,
        val after: List<Int>,
        val titles: List<String>,
        val titlesChanged: Boolean,
    ) {
        fun remap(old: Int) = before.getOrNull(old)?.let { after.indexOf(it) }?.takeIf { it >= 0 } ?: old
    }

    fun open(
        draft: Book,
        page: String,
        title: String,
        chapters: List<TocChapter>,
        discovery: TocResult?,
        content: String,
    ): Change {
        val change = appDb.runInTransaction(Callable {
            val prefix = draft.bookUrl.substringBefore("://") + "://"
            // Reuse an older single-page capture only on an unambiguous exact chapter match.
            val exact = appDb.bookChapterDao.containingWebBooks(page, prefix).singleOrNull()
            val byPage = exact?.let { appDb.bookDao.getBook(it) }
                ?.takeIf { it.origin == draft.origin && WebSerial.compatible(it.customIntro.orEmpty(), page) }
            val bySeries = appDb.bookDao.getBook(draft.bookUrl)
            val prior = when {
                byPage != null -> byPage
                bySeries == null || WebSerial.related(bySeries.customIntro.orEmpty(), page) -> bySeries
                else -> {
                    // A conflicting work already owns the site's generic directory key.
                    val hash = MessageDigest.getInstance("SHA-1").digest(page.toByteArray())
                    draft.bookUrl = prefix + hash.joinToString("") { "%02x".format(it) }.take(16)
                    appDb.bookDao.getBook(draft.bookUrl)
                }
            }
            require(prior == null || prior.origin == draft.origin)
            val book = prior ?: draft
            if (prior == null) book.save()
            val incoming = chapters.filter { WebSerial.compatible(page, it.url) }.take(6000)
            merge(book, page, title, incoming, discovery, prior == null)
        })
        val fresh = BookHelp.getContent(change.book, change.current).isNullOrBlank()
        if (fresh) BookHelp.saveText(change.book, change.current, content)
        WebReaderSession.prepare(change, discovery, if (fresh) content else null)
        return change
    }

    fun expand(bookUrl: String, page: String, chapters: List<TocChapter>, active: () -> Boolean): Change? =
        appDb.runInTransaction(Callable {
            if (!active()) return@Callable null
            val book = appDb.bookDao.getBook(bookUrl) ?: return@Callable null
            val change = merge(book, page, book.name, chapters, null, false)
            if (!active()) throw kotlinx.coroutines.CancellationException()
            change
        })

    private fun merge(
        book: Book,
        page: String,
        title: String,
        chapters: List<TocChapter>,
        discovery: TocResult?,
        isNew: Boolean,
    ): Change {
        val dao = appDb.bookChapterDao
        val old = dao.storedChapters(book.bookUrl)
        val previous = WebChapterOrder.ordered(old).map { it.webStorageIndex ?: it.index }
        val result = WebMangaBookFactory.mergeChapters(book.bookUrl, old, page, title, chapters)
        val all = old + result.additions
        val byId = all.associateBy { it.index }
        val byKey = all.associateBy { WebSerial.key(it.url) }
        val names = chapters.associate { WebSerial.key(it.url) to it.title.trim() }
        // Only titles generated for unlabeled navigation may be corrected. The original
        // name stays in the row for cache lookup even after an actual chapter name arrives.
        for (row in result.additions) {
            if (row.url != page && names[WebSerial.key(row.url)] == "") {
                row.variable = JsonObject().apply { addProperty(WebChapterOrder.CACHE_TITLE, row.title) }.toString()
            }
        }
        val renamed = old.filter { row ->
            if (row.variable?.contains(WebChapterOrder.CACHE_TITLE) != true ||
                row.variableMap[WebChapterOrder.CACHE_TITLE] != row.title) return@filter false
            val name = names[WebSerial.key(row.url)]?.takeIf { it.isNotBlank() && it != row.title }
                ?: return@filter false
            row.title = name
            true
        }
        if (renamed.isNotEmpty()) dao.updateStored(*renamed.toTypedArray())
        val incoming = names.keys.mapNotNull { byKey[it]?.index }.distinct()
        val desired = when {
            result.current.index in incoming -> incoming
            result.current.index in previous -> incoming
            else -> listOf(result.current.index) + incoming
        }
        val order = WebChapterOrder.merge(previous, desired)
        check(order.size == all.size && order.distinct().size == all.size)
        val current = WebChapterOrder.display(result.current, order.indexOf(result.current.index))
        val first = all.first()
        val original = first.variable
        // Rule variables over 10k are normally offloaded outside Room. Keep the entire
        // permutation in this transaction, including 6000-chapter books.
        val metadata = original?.takeIf { it.isNotBlank() }?.let { JsonParser.parseString(it).asJsonObject }
            ?: JsonObject()
        if (order != previous && (order != all.map { it.index } || WebChapterOrder.decode(original) != null)) {
            metadata.addProperty(WebChapterOrder.ORDER, order.joinToString(","))
        }
        if (discovery != null) {
            metadata.addProperty(WebChapterOrder.PUBLIC, "1")
            if (discovery.catalogHint.isNotBlank() && WebSerial.compatible(page, discovery.catalogHint)) {
                metadata.addProperty(WebChapterOrder.CATALOG, discovery.catalogHint)
            }
        } else if (isNew) {
            metadata.addProperty(WebChapterOrder.PUBLIC, "0")
        }
        if (metadata.size() > 0) first.variable = metadata.toString()
        if (result.additions.isNotEmpty()) dao.insert(*result.additions.toTypedArray())
        if (original != first.variable && old.isNotEmpty()) dao.updateStored(first)
        val priorId = previous.getOrNull(book.durChapterIndex)
        if (isNew || priorId == null) book.durChapterIndex = current.index
        else book.durChapterIndex = order.indexOf(priorId)
        val titles = order.map { byId.getValue(it).title }
        if (isNew || order != previous || renamed.isNotEmpty()) {
            book.totalChapterNum = all.size
            book.latestChapterTitle = titles.last()
            book.durChapterTitle = titles[book.durChapterIndex]
            appDb.bookDao.update(book)
        }
        return Change(book, current, previous, order, titles, renamed.isNotEmpty())
    }
}
