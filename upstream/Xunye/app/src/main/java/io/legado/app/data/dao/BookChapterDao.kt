package io.legado.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.legado.app.browser.reader.WebChapterOrder
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.model.BookChapterCacheInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Dao
interface BookChapterDao {

    @Query("SELECT * FROM chapters where bookUrl = :bookUrl and title like '%'||:key||'%' order by `index`")
    fun storedSearch(bookUrl: String, key: String): List<BookChapter>

    fun search(bookUrl: String, key: String): List<BookChapter> =
        if (WebChapterOrder.supports(bookUrl)) getChapterList(bookUrl).filter { it.title.contains(key, true) }
        else storedSearch(bookUrl, key)

    @Query("SELECT * FROM chapters where bookUrl = :bookUrl and `index` >= :start and `index` <= :end and title like '%'||:key||'%' order by `index`")
    fun storedSearch(bookUrl: String, key: String, start: Int, end: Int): List<BookChapter>

    fun search(bookUrl: String, key: String, start: Int, end: Int): List<BookChapter> =
        if (WebChapterOrder.supports(bookUrl)) search(bookUrl, key).filter { it.index in start..end }
        else storedSearch(bookUrl, key, start, end)

    @Query("select * from chapters where bookUrl = :bookUrl order by `index`")
    fun storedChapters(bookUrl: String): List<BookChapter>

    fun getChapterList(bookUrl: String): List<BookChapter> =
        WebChapterOrder.ordered(storedChapters(bookUrl))

    @Query("select distinct bookUrl from chapters where url = :url and bookUrl like :prefix || '%' limit 2")
    fun containingWebBooks(url: String, prefix: String): List<String>

    @Query("select url, title, isVolume, `index` from chapters where bookUrl = :bookUrl order by `index`")
    fun getChapterCacheInfoList(bookUrl: String): List<BookChapterCacheInfo>

    @Query("select * from chapters where bookUrl = :bookUrl order by `index`")
    fun storedChaptersFlow(bookUrl: String): Flow<List<BookChapter>>

    fun getChapterListFlow(bookUrl: String): Flow<List<BookChapter>> =
        storedChaptersFlow(bookUrl).map(WebChapterOrder::ordered)

    @Query("select * from chapters where bookUrl = :bookUrl and `index` >= :start and `index` <= :end order by `index`")
    fun storedRange(bookUrl: String, start: Int, end: Int): List<BookChapter>

    fun getChapterList(bookUrl: String, start: Int, end: Int): List<BookChapter> =
        if (WebChapterOrder.supports(bookUrl)) getChapterList(bookUrl).filter { it.index in start..end }
        else storedRange(bookUrl, start, end)

    @Query("select * from chapters where bookUrl = :bookUrl and `index` = :index")
    fun storedChapter(bookUrl: String, index: Int): BookChapter?

    fun getChapter(bookUrl: String, index: Int): BookChapter? {
        if (!WebChapterOrder.supports(bookUrl)) return storedChapter(bookUrl, index)
        val first = storedChapter(bookUrl, 0)
        val id = WebChapterOrder.decode(first?.variable)?.getOrNull(index) ?: index
        val row = if (id == 0) first else storedChapter(bookUrl, id)
        return row?.let { WebChapterOrder.display(it, index) }
    }

    @Query("select * from chapters where bookUrl = :bookUrl and `title` = :title")
    fun getChapter(bookUrl: String, title: String): BookChapter?

    @Query("select count(url) from chapters where bookUrl = :bookUrl")
    fun getChapterCount(bookUrl: String): Int

    @Query("select count(url) from chapters where bookUrl = :bookUrl and isVolume = 1")
    fun getVolumeCount(bookUrl: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(vararg bookChapter: BookChapter)

    @Update
    fun updateStored(vararg bookChapter: BookChapter)

    fun update(vararg bookChapter: BookChapter) {
        updateStored(*bookChapter.map { row ->
            row.webStorageIndex?.let { row.copy(index = it) } ?: row
        }.toTypedArray())
    }

    @Query("delete from chapters where bookUrl = :bookUrl")
    fun delByBook(bookUrl: String)

    @Query("update chapters set wordCount = :wordCount where bookUrl = :bookUrl and url = :url")
    fun upWordCount(bookUrl: String, url: String, wordCount: String)

    @Query("update chapters set start = start + :diff, end = end + :diff where bookUrl = :bookUrl and `index` > :index")
    fun updateOffsets(bookUrl: String, index: Int, diff: Long)

    /**
     * 根据书籍的唯一标识 bookUrl 和章节索引 index 查找章节标题。
     */
    @Query("""
        SELECT title FROM chapters 
        WHERE bookUrl = :bookUrl 
        AND `index` = :chapterIndex
    """)
    suspend fun getChapterTitleByUrlAndIndex(bookUrl: String, chapterIndex: Int): String?
}
