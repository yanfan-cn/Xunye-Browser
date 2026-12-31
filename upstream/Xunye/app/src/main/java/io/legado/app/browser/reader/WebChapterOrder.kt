package io.legado.app.browser.reader

import com.google.gson.JsonParser
import io.legado.app.data.entities.BookChapter

/** A display index never changes the Room key or the on-disk cache name. */
internal object WebChapterOrder {
    const val ORDER = "xunye.web.order"
    const val CATALOG = "xunye.web.catalog"
    const val PUBLIC = "xunye.web.public"
    const val CACHE_TITLE = "xunye.web.generatedTitle"

    fun supports(url: String) = url.startsWith("browsesth-novel://") || url.startsWith("browsesth-manga://")

    fun decode(variable: String?): List<Int>? {
        if (variable == null || ORDER !in variable) return null
        val raw = runCatching { JsonParser.parseString(variable).asJsonObject.get(ORDER)?.asString }.getOrNull()
            ?: return null
        if (raw.length > 180000) return null
        val ids = raw.split(',').map { it.toIntOrNull() ?: return null }
        return ids.takeIf { it.all { id -> id >= 0 } && it.distinct().size == it.size }
    }

    fun display(row: BookChapter, position: Int): BookChapter =
        if (position == row.index) row else row.copy(index = position).also { it.webStorageIndex = row.index }

    fun ordered(rows: List<BookChapter>): List<BookChapter> {
        val first = rows.firstOrNull() ?: return rows
        if (!supports(first.bookUrl)) return rows
        val order = decode(first.variable) ?: return rows
        val byIndex = rows.associateBy { it.index }
        if (order.size != rows.size || !byIndex.keys.containsAll(order)) return rows
        return order.mapIndexed { i, id -> display(byIndex.getValue(id), i) }
    }

    /** Insert only unseen chapters at their nearest common anchor. A partial list cannot
     * delete or reverse an existing book. A complete overlapping list can repair its order. */
    fun merge(old: List<Int>, incoming: List<Int>): List<Int> {
        val known = old.toHashSet()
        val anchors = incoming.filter { it in known }
        if (anchors.size == old.size) return incoming
        if (anchors.isEmpty()) return old + incoming
        val before = mutableMapOf<Int, List<Int>>()
        val pending = mutableListOf<Int>()
        for (id in incoming) {
            if (id !in known) pending.add(id)
            else if (pending.isNotEmpty()) {
                before[id] = pending.toList()
                pending.clear()
            }
        }
        return buildList {
            for (id in old) {
                addAll(before[id].orEmpty())
                add(id)
                if (id == anchors.last()) addAll(pending)
            }
        }
    }
}
