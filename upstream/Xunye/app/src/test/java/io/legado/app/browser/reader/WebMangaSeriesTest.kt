package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WebMangaSeriesTest {
    private val bookUrl = "browsesth-manga://0123456789abcdef"
    private val one = "https://example.org/read/1"
    private val two = "https://example.org/read/2"
    private val three = "https://example.org/read/3"
    private val saved = listOf(
        BookChapter(url = one, title = "One", bookUrl = bookUrl, index = 0),
        BookChapter(url = two, title = "Two", bookUrl = bookUrl, index = 1, variable = """{"note":"kept"}"""),
        BookChapter(url = three, title = "Three", bookUrl = bookUrl, index = 2),
    )

    @Test
    fun newSeriesOpensLiveChapterAtItsOriginalPosition() {
        val result = WebMangaBookFactory.mergeChapters(
            bookUrl, emptyList(), two, "Live",
            listOf(TocChapter("One", one), TocChapter("Two", "$two/"), TocChapter("Three", three)),
        )

        assertEquals(listOf(one, two, three), result.additions.map { it.url })
        assertEquals(listOf(0, 1, 2), result.additions.map { it.index })
        assertSame(result.additions[1], result.current)
        assertEquals("Live", result.current.title)
    }

    @Test
    fun shorterReorderedTocDoesNotReplaceExistingChaptersOrChangeCacheKeys() {
        val before = saved.map { it.copy() }
        val result = WebMangaBookFactory.mergeChapters(
            bookUrl, saved, "$two/#page", "Renamed",
            listOf(TocChapter("New 3", three), TocChapter("New 2", two)),
        )

        assertTrue(result.additions.isEmpty())
        assertSame(saved[1], result.current)
        // BookChapter.equals compares only URLs.
        assertEquals(before.map { it.url }, saved.map { it.url })
        assertEquals(before.map { it.index }, saved.map { it.index })
        assertEquals(before.map { it.title }, saved.map { it.title })
        assertEquals(before.map { it.variable }, saved.map { it.variable })
    }

    @Test
    fun newChapterMissingFromTocAppendsWithoutRenumberingOrDuplicating() {
        val four = "https://example.org/read/4"
        val five = "https://example.org/read/5"
        val result = WebMangaBookFactory.mergeChapters(
            bookUrl, saved, four, "Four",
            listOf(TocChapter("Two", two), TocChapter("Five", five), TocChapter("Again", "$five/#a")),
        )

        assertEquals(listOf(four, five), result.additions.map { it.url })
        assertEquals(listOf(3, 4), result.additions.map { it.index })
        assertSame(result.additions.first(), result.current)
        val reopened = WebMangaBookFactory.mergeChapters(
            bookUrl, saved + result.additions, four, "Changed", emptyList(),
        )
        assertTrue(reopened.additions.isEmpty())
        assertSame(result.current, reopened.current)
    }

    @Test
    fun sameChapterResumesAndDifferentChapterUsesOnlyALaunchTarget() {
        val book = Book(bookUrl = bookUrl, durChapterIndex = 2, durChapterPos = 8)
        val before = book.copy()
        assertEquals(bookUrl, WebMangaBookFactory.readerUrl(book, currentIndex = 2))
        val url = WebMangaBookFactory.readerUrl(book, currentIndex = 0)
        val target = requireNotNull(WebMangaBookFactory.parseReaderTarget(url))

        assertEquals(bookUrl, target.bookUrl)
        assertEquals(0, target.chapterOverride(book, chapterCount = 3))
        assertNull(target.chapterOverride(book, chapterCount = 0))
        assertNull(target.copy(chapterIndex = 3).chapterOverride(book, chapterCount = 3))
        assertEquals(before.durChapterIndex, book.durChapterIndex)
        assertEquals(before.durChapterPos, book.durChapterPos)
        assertEquals(before.durChapterTime, book.durChapterTime)
    }

    @Test
    fun remountAfterReadingHonorsNewerChapterOrPage() {
        val book = Book(bookUrl = bookUrl, durChapterIndex = 2, durChapterPos = 8)
        val url = WebMangaBookFactory.readerUrl(book, currentIndex = 0)
        val target = requireNotNull(WebMangaBookFactory.parseReaderTarget(url))

        assertNull(target.chapterOverride(book.copy(durChapterIndex = 1), chapterCount = 3))
        assertNull(target.chapterOverride(book.copy(durChapterPos = 9), chapterCount = 3))
        assertNull(target.chapterOverride(book.copy(durChapterIndex = 0), chapterCount = 3))
    }

    @Test
    fun leavesOrdinaryUrlsAndMalformedTargetsAlone() {
        listOf(
            null, bookUrl, "$one#chapter=1&from=2.3", "file:///a.cbz#chapter=1&from=2.3",
            "browsesth-manga://other#chapter=1&from=2.3", "$bookUrl#chapter=-1&from=2.3",
            "$bookUrl#chapter=2147483648&from=2.3", "$bookUrl#chapter=1&from=2",
            "$bookUrl#chapter=1", "$bookUrl#chapter=1&from=2.3&other=4",
        ).forEach { assertNull(WebMangaBookFactory.parseReaderTarget(it)) }
    }

    @Test
    fun unsupportedOrInvalidChapterAddressesYieldNoImages() = kotlinx.coroutines.runBlocking {
        for (url in listOf("", "file:///missing", "data:text/plain,test", "https://[invalid")) {
            assertEquals("", WebPublicPages.chapter(url, manga = true))
        }
    }
}
