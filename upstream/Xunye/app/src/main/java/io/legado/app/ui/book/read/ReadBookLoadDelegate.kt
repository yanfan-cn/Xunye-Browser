package io.legado.app.ui.book.read

import android.content.Context
import io.legado.app.R
import io.legado.app.browser.reader.WebReaderSession
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.repository.BookRepository
import io.legado.app.data.repository.ReadSettingsRepository
import io.legado.app.domain.gateway.BackupSettingsGateway
import io.legado.app.domain.model.ReadingProgress
import io.legado.app.domain.usecase.GetReadingProgressUseCase
import io.legado.app.domain.usecase.UploadReadingProgressUseCase
import io.legado.app.feature.reader.platform.ReaderPerfTrace
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalModified
import io.legado.app.help.book.simulatedTotalChapterNum
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.ReadBook
import io.legado.app.model.localBook.LocalBook
import io.legado.app.service.BaseReadAloudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/**
 * 开书 / 目录加载 / 进度同步域。
 *
 * 书源解析引擎已移除：本地书的开书、目录与进度同步保持不变；旧书源书籍只能读取
 * 已缓存目录与正文，缺失时给出明确提示。
 */
class ReadBookLoadDelegate(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: Host,
    private val bookRepository: BookRepository,
    private val readSettingsRepository: ReadSettingsRepository,
    private val backupSettingsGateway: BackupSettingsGateway,
    private val getReadingProgressUseCase: GetReadingProgressUseCase,
    private val uploadReadingProgressUseCase: UploadReadingProgressUseCase,
) {

    private var webSession: WebReaderSession? = null

    fun closeWebSession() {
        webSession?.close()
        webSession = null
    }

    interface Host {
        /** 刚 initData 完的一次性标记：此时不再弹进度冲突确认。 */
        var justInitData: Boolean

        fun setInitFinish()

        fun emitEffect(effect: ReadBookEffect)

        /** 云端进度比本地新，弹确认框。 */
        fun sureNewProgress(progress: BookProgress)

        /** 本地书文件读不到，去要书籍目录权限。 */
        fun requestBooksDirPicker(reloadChapterList: Boolean)

        /** 把 ReadPreferences 快照刷成最新，开书流程依赖它。 */
        suspend fun syncReadPreferencesSnapshot()

        fun openChapter(index: Int, durChapterPos: Int)

        suspend fun checkReadRecordAlias(book: Book)
    }

    suspend fun initReadBookConfig(request: ReadBookInitRequest): Book? = withContext(Dispatchers.IO) {
        val bookUrl = request.bookUrl
        val book = when {
            bookUrl.isNullOrEmpty() -> bookRepository.getLastReadBook()
            else -> bookRepository.getBook(bookUrl)
        } ?: return@withContext null
        ReadBook.upReadBookConfig(book)
        book
    }

    fun initData(
        request: ReadBookInitRequest,
        initialBook: Book? = null,
        success: (() -> Unit)? = null,
    ) {
        Coroutine.async(scope, Dispatchers.IO) {
            ReaderPerfTrace.suspendSection("open.init") {
                host.syncReadPreferencesSnapshot()
                ReadBook.inBookshelf = request.inBookshelf
                ReadBook.chapterChanged = request.chapterChanged
                val bookUrl = request.bookUrl
                val book = initialBook ?: when {
                    bookUrl.isNullOrEmpty() -> bookRepository.getLastReadBook()
                    else -> bookRepository.getBook(bookUrl)
                } ?: ReadBook.book
                when {
                    book != null -> initBook(book)
                    else -> {
                        ReadBook.upMsg(context.getString(R.string.no_book))
                        AppLog.put("未找到书籍\nbookUrl:$bookUrl")
                    }
                }
                val index = request.chapterIndex
                val chapterPos = request.chapterPos
                if (index >= 0 && chapterPos >= 0) {
                    ReadBook.saveCurrentBookProgress()
                    host.openChapter(index, chapterPos)
                }
            }
        }.onSuccess {
            success?.invoke()
        }.onError {
            val msg = context.getString(
                R.string.x_reader_init_data_failed,
                it.localizedMessage
            )
            ReadBook.upMsg(msg)
            AppLog.put(msg, it)
        }.onFinally {
            ReadBook.saveRead()
        }
    }

    /** 换书/重装目录后重走开书流程。VM 的「模拟阅读切换」和目录权限回来后也调它。 */
    suspend fun initBook(book: Book) = ReaderPerfTrace.suspendSection("open.book") {
        closeWebSession()
        val session = WebReaderSession.attach(book)
        webSession = session
        if (session != null && session.target != book.durChapterIndex) {
            // Only the live launch requests a different chapter. Extraction never rewrites progress.
            book.durChapterIndex = session.target
            book.durChapterPos = 0
            ReadBook.chapterChanged = true
        }
        val isSameBook = ReadBook.book?.bookUrl == book.bookUrl
        if (isSameBook) {
            ReadBook.upData(book)
        } else {
            ReadBook.resetData(book)
        }
        host.setInitFinish()
        if (book.isLocal && !checkLocalBookFileExist(book)) {
            return@suspendSection
        }
        if ((ReadBook.chapterSize == 0 || book.isLocalModified()) && !loadChapterListAwait(book)) {
            return@suspendSection
        }
        if (!book.isLocal && ReadBook.chapterSize == 0) {
            ReadBook.upMsg(context.getString(R.string.legacy_book_source_removed))
            return@suspendSection
        }
        ReadBook.upMsg(null)
        host.checkReadRecordAlias(book)

        if (session != null) {
            ReadBook.loadInitialContent(resetPageOffset = true) {
                session.afterFirstPage(ReadBook::applyWebDirectory)
            }
        } else if (!isSameBook) {
            ReadBook.loadInitialContent(resetPageOffset = true)
        } else {
            ReadBook.loadOrUpContent()
        }
        if (ReadBook.chapterChanged) {
            ReadBook.chapterChanged = false
        } else if (!(isSameBook && BaseReadAloudService.isRun) && ReadBook.inBookshelf) {
            if (backupSettingsGateway.currentSettings.syncBookProgressPlus) {
                ReadBook.syncProgress({ progress -> host.sureNewProgress(progress) })
            } else {
                syncBookProgress(book)
            }
        }
    }

    private fun checkLocalBookFileExist(book: Book): Boolean {
        try {
            LocalBook.getBookInputStream(book)
            return true
        } catch (e: Throwable) {
            ReadBook.upMsg(context.getString(R.string.x_reader_open_local_book_failed, e.localizedMessage))
            if (e is SecurityException || e is FileNotFoundException) {
                host.requestBooksDirPicker(reloadChapterList = false)
            }
            return false
        }
    }

    /** 重新拉目录。本地书直接重读；书源类书籍不再支持在线刷新目录。 */
    fun doLoadChapterList(book: Book) {
        Coroutine.async(scope, Dispatchers.IO) {
            if (loadChapterListAwait(book)) {
                ReadBook.upMsg(null)
            }
        }
    }

    private suspend fun loadChapterListAwait(book: Book): Boolean {
        if (book.isLocal) {
            kotlin.runCatching {
                LocalBook.getChapterList(book).let {
                    bookRepository.replaceChaptersAndUpdateBook(book, it)
                    ReadBook.onChapterListUpdated(book)
                }
                return true
            }.onFailure {
                when (it) {
                    is SecurityException, is FileNotFoundException -> {
                        host.requestBooksDirPicker(reloadChapterList = true)
                    }
                    else -> {
                        AppLog.put("LoadTocError:${it.localizedMessage}", it)
                        ReadBook.upMsg("LoadTocError:${it.localizedMessage}")
                    }
                }
                return false
            }
        }
        ReadBook.upMsg(context.getString(R.string.legacy_book_source_removed))
        return false
    }

    fun syncBookProgress(
        book: Book,
        alertSync: ((progress: BookProgress) -> Unit)? = null
    ) {
        if (!backupSettingsGateway.currentSettings.syncBookProgress) return
        Coroutine.async(scope, Dispatchers.IO) {
            getReadingProgressUseCase.execute(book.name, book.author)?.toBookProgress()
        }.onError {
            AppLog.put("拉取阅读进度失败《${book.name}》\n${it.localizedMessage}", it)
        }.onSuccess { progress ->
            progress ?: return@onSuccess
            if (progress.durChapterIndex < book.durChapterIndex ||
                (progress.durChapterIndex == book.durChapterIndex
                        && progress.durChapterPos < book.durChapterPos)
            ) {
                alertSync?.invoke(progress)
            } else if (progress.durChapterIndex < book.simulatedTotalChapterNum()) {
                ReadBook.setProgress(progress)
                AppLog.put("自动同步阅读进度成功《${book.name}》 ${progress.durChapterTitle}")
            }
        }
    }

    fun isReadingProgressSyncConfigured(): Boolean {
        return getReadingProgressUseCase.isConfigured
    }

    suspend fun uploadBookProgress(book: Book) {
        uploadReadingProgressUseCase.execute(book.toReadingProgress())?.let { uploadTime ->
            book.syncTime = uploadTime
            bookRepository.update(book)
        }
    }

    private fun Book.toReadingProgress() = ReadingProgress(
        name = name,
        author = author,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTime = durChapterTime,
        durChapterTitle = durChapterTitle
    )

    private fun ReadingProgress.toBookProgress() = BookProgress(
        name = name,
        author = author,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTime = durChapterTime,
        durChapterTitle = durChapterTitle
    )

    /** 书源换源已移除；保留入口以提示用户。 */
    fun changeTo(book: Book, toc: List<BookChapter>) {
        ReadBook.upMsg(context.getString(R.string.legacy_book_source_removed))
    }

    fun changeTo(book: Book) {
        ReadBook.upMsg(context.getString(R.string.legacy_book_source_removed))
    }
}
