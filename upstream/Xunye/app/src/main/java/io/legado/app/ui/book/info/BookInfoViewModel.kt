package io.legado.app.ui.book.info

import android.app.Activity.RESULT_OK
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.request.SuccessResult
import coil3.toBitmap
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.readRecord.ReadRecordTimelineDay
import io.legado.app.data.repository.BookGroupRepository
import io.legado.app.data.repository.BookRepository
import io.legado.app.data.repository.HighlightTagRuleRepository
import io.legado.app.data.repository.ReadRecordRepository
import io.legado.app.data.repository.RemoteBookRepository
import io.legado.app.domain.gateway.BookKnowledgeGateway
import io.legado.app.domain.gateway.CoverSettingsGateway
import io.legado.app.domain.gateway.OtherSettingsGateway
import io.legado.app.domain.gateway.PrivateAccessGateway
import io.legado.app.domain.gateway.PrivateContentGateway
import io.legado.app.domain.gateway.ThemeSettingsGateway
import io.legado.app.domain.model.BookMatchKey
import io.legado.app.domain.model.BookshelfConflict
import io.legado.app.domain.model.ConflictBookSummary
import io.legado.app.domain.model.PrivateAccessState
import io.legado.app.domain.model.PrivateUnlockTarget
import io.legado.app.domain.model.settings.CoverSettings
import io.legado.app.domain.model.settings.OtherSettings
import io.legado.app.domain.model.settings.PrivateAccessSettings
import io.legado.app.domain.model.settings.ThemeSettings
import io.legado.app.exception.NoBooksDirException
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.addType
import io.legado.app.help.book.getDisplayTagList
import io.legado.app.help.book.getExportFileName
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isNotShelf
import io.legado.app.help.book.isSameNameAuthor
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.parseHighlightedTags
import io.legado.app.help.book.removeType
import io.legado.app.help.book.upKind
import io.legado.app.help.book.updateTo
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.lib.webdav.ObjectNotFoundException
import io.legado.app.model.AudioPlay
import io.legado.app.model.BookCover
import io.legado.app.model.ReadBook
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.main.MainIntent
import io.legado.app.ui.widget.components.image.cover.buildCoverImageRequest
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.ImageSaveUtils
import io.legado.app.utils.UrlUtil
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.postEvent
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class BookInfoViewModel(
    application: Application,
    private val remoteBookRepository: RemoteBookRepository,
    private val readRecordRepository: ReadRecordRepository,
    private val bookGroupRepository: BookGroupRepository,
    private val bookRepository: BookRepository,
    private val highlightTagRuleRepository: HighlightTagRuleRepository,
    private val imageLoader: ImageLoader,
    private val bookKnowledgeGateway: BookKnowledgeGateway,
    private val themeSettingsGateway: ThemeSettingsGateway,
    private val coverSettingsGateway: CoverSettingsGateway,
    private val otherSettingsGateway: OtherSettingsGateway,
    private val privateAccessGateway: PrivateAccessGateway,
    private val privateContentGateway: PrivateContentGateway,
) : BaseViewModel(application) {

    val allGroups = bookGroupRepository.flowSelect().map { it.toImmutableList() }

    // 仅保存“每本书/屏幕”状态；外观与其他设置不在此存储，避免整体重置时被抹掉。
    private val _screenState = MutableStateFlow(BookInfoUiState())

    /** 当前书籍是否私密（单本标记 ∪ 所属私密分组）；菜单里"标记/取消私密"读它 */
    private val bookPrivateFlow = MutableStateFlow(false)

    /**
     * 进入本页时这本书是否需要验证。
     *
     * 与 [bookPrivateFlow] 分开：用户在页面内刚把这本书标成私密时，页面不应该立刻变成
     * 脱敏态——是否要验证只在进入本页时定一次。
     */
    private val privateLockedByEntryFlow = MutableStateFlow(false)

    private val privateAccessState: StateFlow<PrivateAccessState> =
        privateAccessGateway.state
            .stateIn(viewModelScope, SharingStarted.Eagerly, PrivateAccessState())

    private val privateAccessSettings: StateFlow<PrivateAccessSettings> =
        privateAccessGateway.settings
            .stateIn(viewModelScope, SharingStarted.Eagerly, PrivateAccessSettings())

    // 设置类字段始终从各自 gateway（唯一 SSOT）派生叠加，重置屏幕状态无法影响它们。
    val uiState: StateFlow<BookInfoUiState> = combine(
        _screenState,
        themeSettingsGateway.settings,
        coverSettingsGateway.settings,
        otherSettingsGateway.settings,
    ) { screen, theme, cover, other ->
        screen.withSettings(theme, cover, other)
    }.combine(bookPrivateFlow) { screen, bookPrivate ->
        screen.copy(bookPrivate = bookPrivate)
    }.combine(privateLockedByEntryFlow) { screen, lockedByEntry ->
        screen.copy(privateLockedByEntry = lockedByEntry)
    }.combine(privateAccessState) { screen, privateAccess ->
        screen.copy(privateAccess = privateAccess)
    }.combine(privateAccessSettings) { screen, privateSettings ->
        val group = screen.book?.group ?: 0L
        screen.copy(
            privateLocked = privateSettings.verifyOnOpenBook &&
                    screen.privateLockedByEntry &&
                    !screen.privateAccess.isTargetGranted(screen.book?.bookUrl, group)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BookInfoUiState().withSettings(
            themeSettingsGateway.currentSettings,
            coverSettingsGateway.currentSettings,
            otherSettingsGateway.currentSettings,
        ),
    )

    private val _effects = MutableSharedFlow<BookInfoEffect>(extraBufferCapacity = 8)
    val effects = _effects.asSharedFlow()

    init {
        collectEventBus()
    }

    private fun collectEventBus() {
        viewModelScope.launch {
            eventFlow<Boolean>(EventBus.REFRESH_BOOK_INFO).collect {
                currentBook?.let { book ->
                    refreshBook(book)
                }
            }
        }
        viewModelScope.launch {
            eventFlow<Boolean>(EventBus.REFRESH_BOOK_TOC).collect {
                currentBook?.let { book ->
                    loadChapter(book)
                }
            }
        }
    }

    private inline fun <reified T> eventFlow(tag: String): Flow<T> = callbackFlow {
        val obs = androidx.lifecycle.Observer<T> { trySend(it) }
        com.jeremyliao.liveeventbus.LiveEventBus.get<T>(tag).observeForever(obs)
        awaitClose {
            com.jeremyliao.liveeventbus.LiveEventBus.get<T>(tag).removeObserver(obs)
        }
    }

    private var currentBook: Book? = null
        set(value) {
            field = value
            observeReadRecordIfNeeded(value)
        }

    override fun onCleared() {
        // "每次验证"频率下离开详情页即撤销授权，下次进来要重新验证
        currentBook?.bookUrl?.let {
            privateAccessGateway.revoke(PrivateUnlockTarget.Book(it))
        }
        super.onCleared()
    }

    /** 详情页溢出菜单里的"标记/取消私密" */
    private fun toggleBookPrivate() {
        val bookUrl = currentBook?.bookUrl ?: return
        val target = !bookPrivateFlow.value
        execute {
            privateContentGateway.setBooksPrivate(setOf(bookUrl), target)
        }.onSuccess {
            bookPrivateFlow.value = target
            showMessage(
                context.getString(
                    if (target) R.string.private_mark_book else R.string.private_unmark_book
                )
            )
        }.onError {
            showMessage(context.getString(R.string.save_failed))
        }
    }

    /** 与书架同一套降级顺序：生物快捷 → 应用内密码 → 引导设密码 */
    private fun requestPrivateUnlock() {
        val access = privateAccessState.value
        // 已经获准查看（进程解锁或本目标已授权）就不必再打扰
        if (!uiState.value.privateLocked) return
        if (!access.hasPassword) {
            emitEffect(BookInfoEffect.NavigateToLocalPasswordSettings)
            return
        }
        if (access.canUseBiometricShortcut) {
            emitEffect(BookInfoEffect.RequestBiometricUnlock)
        } else {
            _screenState.update { it.copy(showPrivatePasswordDialog = true) }
        }
    }

    private fun submitPrivatePassword(password: String) {
        if (password.isEmpty()) return
        val target = currentBook?.bookUrl?.let { PrivateUnlockTarget.Book(it) }
        viewModelScope.launch {
            if (privateAccessGateway.verifyPassword(password, target)) {
                _screenState.update { it.copy(showPrivatePasswordDialog = false) }
            } else {
                showMessage(context.getString(R.string.private_unlock_password_error))
            }
        }
    }
    private var currentChapterList: List<BookChapter> = emptyList()
    private var tocLoadFailed = false
    private var currentWebFiles: List<BookInfoWebFile> = emptyList()
    private var currentRelatedBooks: List<RelatedBooksUi> = emptyList()
    private var currentCharacters: List<BookInfoCharacterUi> = emptyList()
    private var currentHighlightedTags: List<HighlightedTag> = emptyList()
    private var currentKindLabels: List<String> = emptyList()
    private var currentGroupNames: String? = null
    private var currentHasCustomGroup = false
    private var currentReadRecordTotalTime = 0L
    private var currentReadRecordTimelineDays: List<ReadRecordTimelineDay> = emptyList()
    private var observingReadRecordKey: String? = null
    private var chapterChanged = false

    /** 命中重复、等待用户在冲突 Sheet 上选择共存还是迁移的那本书。 */
    private var pendingShelfBook: Book? = null

    /**
     * 书架里同一部作品的其他副本（宽松「疑似」口径，见 [refreshShelfDuplicates]）。
     *
     * 未入架时驱动书架按钮的冲突态外观；已入架时给「书架操作」Sheet 列出来。
     * 只影响展示，不改动任何数据。
     */
    private var shelfDuplicates: List<ConflictBookSummary> = emptyList()

    /**
     * 上一次统计用的归一化身份键（书名 + 作者）。
     *
     * upBook 与爬取后各统计一次，而候选集来自一次全表扫描；身份没变就不必重查
     * （`canReName` 真改写了身份时键会变，仍会重算）。书架的增删由本页动作显式作废。
     */
    private var shelfDuplicateIdentity: Pair<String, String>? = null

    var inBookshelf = false
        private set
    var bookSource: BookSource? = null
        private set

    private var changeSourceCoroutine: Coroutine<*>? = null
    private var readRecordObserveJob: Job? = null
    private var relatedBooksLoadJob: Job? = null
    private var characterLoadJob: Job? = null

    fun initData(intent: Intent) {
        initData(
            bookUrl = intent.getStringExtra(MainIntent.EXTRA_BOOK_URL) ?: "",
            name = intent.getStringExtra(MainIntent.EXTRA_BOOK_NAME),
            author = intent.getStringExtra(MainIntent.EXTRA_BOOK_AUTHOR),
            origin = intent.getStringExtra(MainIntent.EXTRA_BOOK_ORIGIN),
            coverPath = intent.getStringExtra(MainIntent.EXTRA_BOOK_COVER)
        )
    }

    fun initData(
        bookUrl: String,
        name: String? = null,
        author: String? = null,
        origin: String? = null,
        coverPath: String? = null
    ) {
        val current = currentBook
        if (current != null) return
        clearReadRecordObserve()
        relatedBooksLoadJob?.cancel()
        characterLoadJob?.cancel()
        execute {
            // 私密标记与书籍信息一次取回：先确定是否私密，再发布书籍。
            // 分开查会先渲染真实书名/封面、再切成锁定态，既闪烁又泄漏。
            val isPrivate = privateContentGateway.isBookPrivate(bookUrl)
            val fallback = if (!name.isNullOrBlank() && !author.isNullOrBlank()) {
                Book(
                    bookUrl = bookUrl,
                    name = name,
                    author = author,
                    origin = origin ?: BookType.localTag,
                    coverUrl = coverPath
                ).apply {
                    addType(BookType.notShelf)
                }
            } else {
                null
            }
            val dbBook = bookRepository.getBook(bookUrl)
            val book = when {
                dbBook != null -> {
                    inBookshelf = !dbBook.isNotShelf
                    dbBook
                }

                else -> fallback ?: throw NoStackTraceException("未找到书籍")
            }
            book to isPrivate
        }.onSuccess { (book, isPrivate) ->
            // 先落私密状态再发布书籍：第一帧就已经是最终形态，没有中间态
            bookPrivateFlow.value = isPrivate
            privateLockedByEntryFlow.value = isPrivate
            if (isPrivate) {
                // 私密书籍的详情页直接弹验证，不用用户再点一次；取消后停在脱敏页，
                // 那里仍有"验证"入口可以重试。
                // privateLocked 是组合流，等它真正算出 true 再申请——否则会被
                // requestPrivateUnlock 的前置判断挡回去，弹不出来。first 保证只弹一次。
                viewModelScope.launch {
                    uiState.first { it.privateLocked }
                    requestPrivateUnlock()
                }
            }
            // 如果从数据库/搜索中拿到的书没有封面，但我们有传入的封面，则保留传入的封面
            if (book.coverUrl.isNullOrBlank() && !coverPath.isNullOrBlank()) {
                book.coverUrl = coverPath
            }
            upBook(book, null)
        }.onError {
            showMessage(it.localizedMessage ?: context.getString(R.string.x_book_detail_book_not_found))
            emitEffect(BookInfoEffect.Finish(afterTransition = true))
        }
    }

    fun onIntent(intent: BookInfoIntent) {
        when (intent) {
            BookInfoIntent.DismissSheet -> dismissSheet()
            BookInfoIntent.DismissDialog -> dismissDialog()
            is BookInfoIntent.MenuAction -> handleMenuAction(intent.action)
            is BookInfoIntent.AuthorClick -> onAuthorClick(intent.longClick)
            is BookInfoIntent.BookNameClick -> onBookNameClick(intent.longClick)
            BookInfoIntent.OriginClick -> onOriginClick()
            BookInfoIntent.RequestPrivateUnlock -> requestPrivateUnlock()
            BookInfoIntent.ShowPrivatePassword -> {
                _screenState.update { it.copy(showPrivatePasswordDialog = true) }
            }

            is BookInfoIntent.SubmitPrivatePassword -> submitPrivatePassword(intent.password)
            BookInfoIntent.DismissPrivatePassword -> {
                _screenState.update { it.copy(showPrivatePasswordDialog = false) }
            }

            BookInfoIntent.ReadClick -> onReadClick()
            BookInfoIntent.ShelfClick -> onShelfClick()
            BookInfoIntent.TocClick -> onTocClick()
            BookInfoIntent.CoverClick -> setSheet(BookInfoSheet.CoverPicker)
            BookInfoIntent.CoverLongClick -> currentBook?.getDisplayCover()?.takeIf { it.isNotBlank() }
                ?.let { showDialog(BookInfoDialog.PhotoPreview(it)) }

            BookInfoIntent.GroupClick -> setSheet(BookInfoSheet.GroupPicker)
            BookInfoIntent.ChangeSourceClick -> showMessage(R.string.legacy_book_source_removed)
            BookInfoIntent.ReadRecordClick -> setSheet(BookInfoSheet.ReadRecord)
            BookInfoIntent.RemarkClick -> showDialog(BookInfoDialog.EditRemark(currentBook?.remark))
            is BookInfoIntent.SaveCover -> {
                saveCoverToGallery(intent.path)
            }
            is BookInfoIntent.ConfirmDelete -> {
                dismissDialog()
                deleteBook(intent.deleteOriginal)
            }

            is BookInfoIntent.UpdateRemark -> {
                dismissDialog()
                saveRemark(intent.remark)
            }

            is BookInfoIntent.SelectGroup -> {
                dismissSheet()
                updateGroup(intent.groupId)
            }

            is BookInfoIntent.SelectCover -> {
                dismissSheet()
                updateCover(intent.coverUrl)
            }

            BookInfoIntent.DismissShelfConflict -> {
                pendingShelfBook = null
                _screenState.update { it.copy(shelfConflict = null) }
            }

            is BookInfoIntent.OpenShelfDuplicate -> openShelfDuplicate(intent.summary)

            BookInfoIntent.ShelfActionsGroup -> setSheet(BookInfoSheet.GroupPicker)

            BookInfoIntent.ShelfActionsDelete -> onShelfActionsDelete()

            is BookInfoIntent.OpenShelfConflictBook -> {
                // 先收起冲突 Sheet 再导航：详情页之间跳转会复用同一份冲突状态，
                // 不收起来的话新页面一进来就显示 Sheet，并把第一次返回键吃掉。
                pendingShelfBook = null
                _screenState.update { it.copy(shelfConflict = null) }
                emitEffect(
                    BookInfoEffect.NavigateToBookInfo(
                        name = intent.summary.name,
                        author = intent.summary.author,
                        bookUrl = intent.summary.bookUrl,
                        origin = intent.summary.origin,
                        coverPath = intent.summary.displayCover,
                    )
                )
            }

            is BookInfoIntent.SelectWebFile -> handleWebFileSelection(
                intent.webFile,
                intent.openAfterImport
            )

            is BookInfoIntent.OpenUnsupportedWebFile -> {
                dismissDialog()
                importOrDownloadWebFile<Uri>(intent.webFile) { uri ->
                    emitEffect(BookInfoEffect.OpenFile(uri, "*/*"))
                }
            }

            is BookInfoIntent.SelectArchiveEntry -> {
                dismissSheet()
                importArchiveBook(intent.archiveUri, intent.entryName) { book ->
                    if (intent.openAfterImport) {
                        openReader(book)
                    }
                }
            }

            is BookInfoIntent.RelatedBookClick -> onRelatedBookClick(intent.book)
            is BookInfoIntent.CharacterClick -> openCharacterDetail(intent.characterId)
            BookInfoIntent.AddCharacterClick -> openCharacterDetail(null)
            BookInfoIntent.CharacterNetworkClick -> openCharacterNetwork()
            BookInfoIntent.CharacterListClick -> openCharacterList()
            BookInfoIntent.KnowledgeListClick -> openKnowledgeList()
            BookInfoIntent.EventListClick -> openEventList()
            is BookInfoIntent.SetDefaultBookTreeUri -> viewModelScope.launch {
                otherSettingsGateway.update { it.copy(defaultBookTreeUri = intent.value) }
            }
            is BookInfoIntent.IntroButtonClick -> Unit

            is BookInfoIntent.IntroImageClick -> Unit
            is BookInfoIntent.IntroImageLongClick -> showDialog(
                BookInfoDialog.PhotoPreview(intent.source)
            )
        }
    }

    /** 简介交互（按钮/图片）触发的书源 JS 执行，宿主通过 [BookInfoEffect.RunIntroJs] 运行。 */

    fun openEdit() {
        currentBook?.let {
            emitEffect(BookInfoEffect.OpenBookInfoEdit(it.bookUrl))
        }
    }





    fun onTocResult(result: Triple<Int, Int, Boolean>?) {
        if (result == null) {
            if (!inBookshelf) {
                delBook()
            }
            return
        }
        chapterChanged = result.third
        val book = currentBook ?: return
        execute {
            book.durChapterIndex = result.first
            book.durChapterPos = result.second
            bookRepository.update(book)
            book
        }.onSuccess {
            currentBook = it
            syncUiState(isTocLoading = false)
            openReader(it)
        }
    }

    fun refreshShelfState() {
        val bookUrl = currentBook?.bookUrl ?: return
        execute {
            bookRepository.getBook(bookUrl)
        }.onSuccess { dbBook ->
            val nextInBookshelf = dbBook != null && !dbBook.isNotShelf
            if (nextInBookshelf) {
                currentBook = dbBook
            }
            if (inBookshelf != nextInBookshelf || nextInBookshelf) {
                inBookshelf = nextInBookshelf
                syncUiState()
            }
            loadBookCharacters(bookUrl)
            loadBookKnowledge(bookUrl)
            loadBookEvents(bookUrl)
        }
    }

    fun toggleCanUpdate() {
        currentBook?.let { book ->
            book.canUpdate = !book.canUpdate
            if (inBookshelf) {
                if (!book.canUpdate) {
                    book.removeType(BookType.updateError)
                }
                saveBook(book)
            }
            syncUiState()
        }
    }

    fun toggleSplitLongChapter() {
        currentBook?.takeIf { it.isLocal && it.type and BookType.text > 0 }?.let { book ->
            book.setSplitLongChapter(!book.getSplitLongChapter())
            syncUiState(isTocLoading = true)
            loadBookInfo(book, canReName = false)
            if (!book.getSplitLongChapter()) {
                showMessage(R.string.need_more_time_load_content)
            }
        }
    }

    fun toggleDeleteAlert() {
        LocalConfig.bookInfoDeleteAlert = !LocalConfig.bookInfoDeleteAlert
        syncUiState()
    }






    fun topBook() {
        currentBook?.let { book ->
            execute {
                val minOrder = bookRepository.getMinOrder()
                book.order = minOrder - 1
                book.durChapterTime = System.currentTimeMillis()
                bookRepository.update(book)
                book
            }.onSuccess {
                currentBook = it
                syncUiState()
            }
        }
    }
    fun syncFromRemote() {
        val book = currentBook ?: return
        if (!book.isLocal) return

        execute {
            setBusy(true)
            val newBook = remoteBookRepository.syncBookFromRemote(book)
            bookRepository.delete(book)
            bookRepository.insert(newBook)
            newBook
        }.onSuccess { newBook ->
            currentBook = newBook
            inBookshelf = true
            syncUiState(isTocLoading = true)
            loadChapter(newBook)
            showMessage(context.getString(R.string.x_book_detail_sync_complete))
        }.onFinally {
            setBusy(false)
        }.onError {
            showMessage(it.localizedMessage ?: context.getString(R.string.x_book_detail_sync_failed))
        }
    }

    fun uploadBook(success: () -> Unit) {
        val book = currentBook ?: return
        execute {
            setBusy(true)
            remoteBookRepository.uploadBook(book)
            saveBook(book)
        }.onSuccess {
            success.invoke()
        }.onFinally {
            setBusy(false)
        }.onError {
            showMessage(it.localizedMessage ?: context.getString(R.string.x_book_detail_operation_failed))
        }
    }


    private fun saveCoverToGallery(path: String) {
        val book = currentBook
        val sourceOrigin = if (book?.getDisplayCover() == path) book.origin else null
        execute {
            setBusy(true)
            val request = buildCoverImageRequest(
                context = context,
                data = path,
                sourceOrigin = sourceOrigin,
                loadOnlyWifi = false,
                crossfade = false
            )
            val result = imageLoader.execute(request)
            if (result is SuccessResult) {
                val bitmap = result.image.toBitmap()
                val outputStream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
                val byteArray = outputStream.toByteArray()
                ImageSaveUtils.saveImageToGallery(context, byteArray, "Cover_")
            } else {
                false
            }
        }.onSuccess { success ->
            if (success) {
                showMessage(context.getString(R.string.x_book_detail_saved))
            } else {
                showMessage(context.getString(R.string.x_browser_b_save_failed))
            }
        }.onFinally {
            setBusy(false)
        }.onError {
            showMessage(
                context.getString(
                    R.string.x_book_detail_save_error,
                    it.localizedMessage
                )
            )
        }
    }

    fun saveRemark(remark: String, success: (() -> Unit)? = null) {
        currentBook?.let { book ->
            execute {
                book.remark = remark
                book.save()
                book
            }.onSuccess {
                currentBook = it
                syncUiState()
                success?.invoke()
            }
        }
    }

    fun saveBook(book: Book?, success: (() -> Unit)? = null) {
        book ?: return
        execute {
            if (book.order == 0) {
                book.order = bookRepository.getMinOrder() - 1
            }
            bookRepository.getBook(book.name, book.author)?.let {
                book.durChapterIndex = it.durChapterIndex
                book.durChapterPos = it.durChapterPos
                book.durChapterTitle = it.durChapterTitle
            }
            book.save()
            if (ReadBook.isCurrentBook(book)) {
                ReadBook.replaceCurrentBook(book)
            } else if (AudioPlay.book?.isSameNameAuthor(book) == true) {
                AudioPlay.book = book
            }
            book
        }.onSuccess {
            if (currentBook?.bookUrl == it.bookUrl) {
                currentBook = it
                syncUiState()
            }
            success?.invoke()
        }
    }

    fun saveChapterList(success: (() -> Unit)? = null) {
        execute {
            bookRepository.insertChapters(*currentChapterList.toTypedArray())
        }.onSuccess {
            success?.invoke()
        }
    }

    fun addToBookshelf(success: (() -> Unit)? = null) {
        val book = currentBook ?: return
        execute {
            prepareBookForShelf(book)
            book.save()
            bookRepository.insertChapters(*currentChapterList.toTypedArray())
            book
        }.onSuccess { added ->
            applyBookOnShelf(added)
            success?.invoke()
        }
    }

    /** 入架前的通用处理：去掉「未上架」标记并保证排序值落在书架最前。 */
    private suspend fun prepareBookForShelf(book: Book) {
        book.removeType(BookType.notShelf)
        if (book.order == 0) {
            book.order = bookRepository.getMinOrder() - 1
        }
    }

    /** 书籍成功进入书架后，详情页需要同步的宿主状态。 */
    private fun applyBookOnShelf(book: Book) {
        if (ReadBook.isCurrentBook(book)) {
            ReadBook.replaceCurrentBook(book)
        } else if (AudioPlay.book?.isSameNameAuthor(book) == true) {
            AudioPlay.book = book
        }
        currentBook = book
        inBookshelf = true
        syncUiState()
    }

    /**
     * 统计书架里同一部作品的**其他**副本，驱动书架按钮的冲突态与「书架操作」Sheet 的副本列表。
     *
     * 判定复用入架查重的同一个用例（[FindBookshelfConflictUseCase]，它按 bookUrl 排除自身），
     * 因此本书未入架时「按钮是冲突态」⟺「点击真的会弹冲突 Sheet」，入口承诺与实际行为一致；
     * 已入架时同一份结果就是「还有哪几本是同一部作品」。
     *
     * 只影响展示，用户在 Sheet 里仍会看到具体是哪几本，所以用宽松「疑似」口径是安全的：
     * 没有「静默把人带去另一本书」这种代价，不需要另立严格口径。
     */


    /** 书架内容被本页动作改动后，之前的统计结论作废。 */

    /**
     * 共存 / 迁移的落地执行。
     *
     * 两条路径都复用 [ResolveBookshelfConflictUseCase]（与搜索页加入书架同一套语义与选项），
     * 完成后只补做详情页特有的宿主同步。目录优先用详情页已经加载好的，避免再发一次请求。
     */

    /**
     * 「另存新书」入架。
     *
     * 这里**有意不做查重**：该入口只由换源 Sheet 的「新增书籍」选项触发，而换源 Sheet 在
     * 走这条分支之前已经调用过 `FindBookshelfConflictUseCase`，命中冲突时会改为弹冲突 Sheet
     * （见 [resolveShelfConflict]），不会落到这里。重复检测放在一处，避免同一动作被问两次。
     */
    fun delBook(deleteOriginal: Boolean = false, success: (() -> Unit)? = null) {
        val book = currentBook ?: return
        execute {
            inBookshelf = false
            if (book.isLocal) {
                LocalBook.deleteBook(book, deleteOriginal)
            }
            book.delete()
        }.onSuccess {
            success?.invoke()
        }
    }

    fun refreshBook(book: Book) {
        syncUiState(isTocLoading = true)
        execute {
            if (book.isLocal) {
                book.tocUrl = ""
                remoteBookRepository.refreshLocalBook(book)
            }
            book
        }.onError {
            when (it) {
                is ObjectNotFoundException -> {
                    book.origin = BookType.localTag
                }

                else -> {
                    AppLog.put("下载远程书籍<${book.name}>失败", it)
                }
            }
        }.onFinally {
            loadBookInfo(book, canReName = false)
        }
    }

    fun loadBookInfo(
        book: Book,
        canReName: Boolean = true,
        runPreUpdateJs: Boolean = true,
        scope: CoroutineScope = viewModelScope,
        showLoading: Boolean = true,
    ) {
        syncUiState(isTocLoading = showLoading)
        if (book.isLocal) {
            LocalBook.upBookInfo(book)
            currentBook = book
            execute {
                val chapters = LocalBook.getChapterList(book)
                bookRepository.replaceChaptersAndUpdateBook(book, chapters)
                chapters
            }.onSuccess {
                currentChapterList = it
                syncUiState(isTocLoading = false)
            }.onError {
                currentChapterList = emptyList()
                syncUiState(isTocLoading = false)
            }
        } else {
            currentBook = book
            execute { bookRepository.getChapters(book.bookUrl) }.onSuccess {
                currentChapterList = it
                syncUiState(isTocLoading = false)
                if (it.isEmpty()) {
                    showMessage(R.string.legacy_book_source_removed)
                }
            }.onError {
                currentChapterList = emptyList()
                syncUiState(isTocLoading = false)
            }
        }
    }




    private data class HighlightMeta(
        val highlighted: List<HighlightedTag>,
        val regular: List<String>,
        val groupNames: String?,
        val hasCustomGroup: Boolean,
    )



    private fun onReadClick() {
        val book = currentBook ?: return
        if (book.isWebFile) {
            setSheet(BookInfoSheet.WebFiles(openAfterImport = true))
        } else {
            readBook(book)
        }
    }

    private fun onShelfClick() {
        val book = currentBook ?: return
        if (inBookshelf) {
            // 已入架：先摊开「其他副本 / 分组 / 删除」。副本要切过去，删除也仍会再确认一次，
            // 因此这里不再像以前那样点一下就直接问删不删。
            setSheet(BookInfoSheet.ShelfActions)
        } else if (book.isWebFile) {
            setSheet(BookInfoSheet.WebFiles(openAfterImport = false))
        } else {
            addToBookshelf()
        }
    }

    private fun onShelfActionsDelete() {
        dismissSheet()
        if (LocalConfig.bookInfoDeleteAlert) {
            showDialog(BookInfoDialog.DeleteBook(currentBook?.isLocal == true))
        } else {
            deleteBook(LocalConfig.deleteBookOriginal)
        }
    }

    private fun openShelfDuplicate(summary: ConflictBookSummary) {
        // 先收起 Sheet 再导航：详情页之间跳转会复用同一份 Sheet 状态，
        // 不收起来的话新页面一进来就显示 Sheet，并把第一次返回键吃掉。
        dismissSheet()
        emitEffect(
            BookInfoEffect.NavigateToBookInfo(
                name = summary.name,
                author = summary.author,
                bookUrl = summary.bookUrl,
                origin = summary.origin,
                coverPath = summary.displayCover,
            )
        )
    }

    private fun onTocClick() {
        val book = currentBook ?: return
        if (currentChapterList.isEmpty()) {
            showMessage(R.string.chapter_list_empty)
            return
        }
        if (!inBookshelf) {
            book.addType(BookType.notShelf)
            saveBook(book) {
                saveChapterList {
                    emitEffect(BookInfoEffect.OpenToc(book.bookUrl))
                }
            }
        } else {
            emitEffect(BookInfoEffect.OpenToc(book.bookUrl))
        }
    }

    private fun updateGroup(groupId: Long) {
        currentBook?.let { book ->
            book.group = groupId
            currentGroupNames = null
            currentHasCustomGroup = false
            refreshMeta(book)
            if (inBookshelf) {
                saveBook(book)
            } else if (groupId > 0) {
                addToBookshelf()
            } else {
                syncUiState()
            }
        }
    }

    private fun updateCover(coverUrl: String) {
        currentBook?.let { book ->
            book.customCoverUrl = coverUrl
            currentBook = book
            syncUiState()
            if (inBookshelf) {
                saveBook(book)
            }
        }
    }
    private fun deleteBook(deleteOriginal: Boolean) {
        currentBook?.let { book ->
            LocalConfig.deleteBookOriginal = deleteOriginal
            _screenState.update { it.copy(deleteOriginal = deleteOriginal) }
            delBook(deleteOriginal) {
                emitEffect(BookInfoEffect.Finish(resultCode = RESULT_OK))
            }
        }
    }

    private fun handleWebFileSelection(webFile: BookInfoWebFile, openAfterImport: Boolean) {
        when {
            webFile.isSupported -> {
                dismissSheet()
                importOrDownloadWebFile<Book>(webFile) { book ->
                    if (openAfterImport) {
                        openReader(book)
                    }
                }
            }

            webFile.isSupportDecompress -> {
                importOrDownloadWebFile<Uri>(webFile) { uri ->
                    getArchiveFilesName(uri) { fileNames ->
                        if (fileNames.size == 1) {
                            importArchiveBook(uri, fileNames.first()) { book ->
                                if (openAfterImport) {
                                    openReader(book)
                                }
                            }
                        } else {
                            setSheet(
                                BookInfoSheet.ArchiveEntries(
                                    archiveUri = uri,
                                    entries = fileNames,
                                    openAfterImport = openAfterImport,
                                )
                            )
                        }
                    }
                }
            }

            else -> {
                showDialog(BookInfoDialog.UnsupportedWebFile(webFile, openAfterImport))
            }
        }
    }

    private fun readBook(book: Book) {
        if (!inBookshelf) {
            book.addType(BookType.notShelf)
            saveBook(book) {
                saveChapterList {
                    openReader(book)
                }
            }
        } else {
            saveBook(book) {
                openReader(book)
            }
        }
    }

    private fun openReader(book: Book) {
        emitEffect(BookInfoEffect.OpenReader(book.uiCopy(), inBookshelf, chapterChanged))
    }

    private fun handleMenuAction(action: BookInfoMenuAction) {
        val book = currentBook ?: return
        when (action) {
            BookInfoMenuAction.Edit -> openEdit()
            BookInfoMenuAction.Share -> {
                val bookJson = GSON.toJson(book)
                emitEffect(
                    BookInfoEffect.RunSourceCallback(
                        event = "share",
                        book = book.uiCopy(),
                        action = BookInfoCallbackAction.ShareText(
                            chooserTitle = book.name,
                            text = "${book.bookUrl}#$bookJson",
                        )
                    )
                )
            }

            BookInfoMenuAction.Upload -> uploadBook {
                showMessage(context.getString(R.string.x_book_detail_upload_success))
            }
            BookInfoMenuAction.SyncRemote -> syncFromRemote()
            BookInfoMenuAction.ReadRecord -> setSheet(BookInfoSheet.ReadRecord)
            BookInfoMenuAction.Top -> topBook()
            BookInfoMenuAction.CopyBookUrl -> emitEffect(
                BookInfoEffect.RunSourceCallback(
                    event = "copyBookUrl",
                    book = book.uiCopy(),
                    action = BookInfoCallbackAction.CopyText(book.bookUrl),
                )
            )

            BookInfoMenuAction.ToggleCanUpdate -> toggleCanUpdate()
            BookInfoMenuAction.ToggleSplitLongChapter -> toggleSplitLongChapter()
            BookInfoMenuAction.ToggleDeleteAlert -> toggleDeleteAlert()
            BookInfoMenuAction.TogglePrivate -> toggleBookPrivate()
        }
    }

    private fun onAuthorClick(longClick: Boolean) {
        val book = currentBook ?: return
        emitEffect(
            BookInfoEffect.RunSourceCallback(
                event = "author",
                book = book.uiCopy(),
                action = BookInfoCallbackAction.Search(book.author),
            )
        )
    }

    private fun onBookNameClick(longClick: Boolean) {
        val book = currentBook ?: return
        emitEffect(
            BookInfoEffect.RunSourceCallback(
                event = "bookName",
                book = book.uiCopy(),
                action = BookInfoCallbackAction.Search(book.name),
            )
        )
    }

    private fun onOriginClick() {
        showMessage(R.string.legacy_book_source_removed)
    }

    fun getArchiveFilesName(archiveFileUri: Uri, onSuccess: (List<String>) -> Unit) {
        execute {
            ArchiveUtils.getArchiveFilesName(archiveFileUri) {
                AppPattern.bookFileRegex.matches(it)
            }
        }.onError {
            AppLog.put("getArchiveEntriesName Error:\n${it.localizedMessage}", it)
            showMessage("getArchiveEntriesName Error:\n${it.localizedMessage}")
        }.onSuccess {
            onSuccess.invoke(it)
        }
    }

    fun importArchiveBook(
        archiveFileUri: Uri,
        archiveEntryName: String,
        success: ((Book) -> Unit)? = null,
    ) {
        execute {
            val suffix = archiveEntryName.substringAfterLast(".")
            LocalBook.importArchiveFile(
                archiveFileUri,
                currentBook!!.getExportFileName(suffix)
            ) {
                it.contains(archiveEntryName)
            }.first()
        }.onSuccess {
            val book = changeToLocalBook(it)
            success?.invoke(book)
        }.onError {
            AppLog.put("importArchiveBook Error:\n${it.localizedMessage}", it)
            showMessage("importArchiveBook Error:\n${it.localizedMessage}")
        }
    }

    fun <T> importOrDownloadWebFile(webFile: BookInfoWebFile, success: ((T) -> Unit)? = null) {
        showMessage(R.string.legacy_book_source_removed)
    }

    private fun changeToLocalBook(localBook: Book): Book {
        return LocalBook.mergeBook(localBook, currentBook).let {
            currentBook = it
            currentWebFiles = emptyList()
            inBookshelf = true
            syncUiState(isTocLoading = true)
            refreshMeta(it)
            loadChapter(it)
            it
        }
    }

    private fun observeReadRecordIfNeeded(book: Book?) {
        if (book == null) {
            clearReadRecordObserve()
            return
        }
        // 阅读统计按书籍副本统计：书架允许同名作者作品共存，不能让一个副本继承另一个副本的时长。
        val key = "${book.name}|||${book.author}|||${book.bookUrl}"
        if (observingReadRecordKey == key && readRecordObserveJob?.isActive == true) return
        observingReadRecordKey = key
        readRecordObserveJob?.cancel()
        readRecordObserveJob = viewModelScope.launch {
            combine(
                readRecordRepository.getBookCopyReadTime(book.bookUrl, book.name, book.author),
                readRecordRepository.getBookCopyTimelineDays(book.bookUrl, book.name, book.author)
            ) { totalTime, timelineDays ->
                totalTime to timelineDays
            }.collectLatest { (totalTime, timelineDays) ->
                currentReadRecordTotalTime = totalTime
                currentReadRecordTimelineDays = timelineDays
                _screenState.update {
                    it.copy(
                        readRecordTotalTime = currentReadRecordTotalTime,
                        readRecordTimelineDays = currentReadRecordTimelineDays
                    )
                }
            }
        }
    }

    private fun clearReadRecordObserve() {
        readRecordObserveJob?.cancel()
        readRecordObserveJob = null
        observingReadRecordKey = null
        currentReadRecordTotalTime = 0L
        currentReadRecordTimelineDays = emptyList()
    }

    private fun dismissSheet() {
        setSheet(BookInfoSheet.None)
    }

    private fun setSheet(sheet: BookInfoSheet) {
        _screenState.update { it.copy(sheet = sheet) }
    }

    private fun dismissDialog() {
        showDialog(null)
    }

    private fun showDialog(dialog: BookInfoDialog?) {
        _screenState.update { it.copy(dialog = dialog) }
    }

    private fun setBusy(isBusy: Boolean) {
        _screenState.update { it.copy(isBusy = isBusy) }
    }

    fun onInfoEdited() {
        currentBook?.bookUrl?.let { bookUrl ->
            execute { bookRepository.getBook(bookUrl) }.onSuccess { book ->
                book?.let { upBook(it, null) }
            }
        }
    }

    private fun loadChapter(book: Book) {
        execute {
            bookRepository.getChapters(book.bookUrl)
        }.onSuccess {
            currentChapterList = it
            syncUiState(isTocLoading = false)
        }.onError {
            currentChapterList = emptyList()
            syncUiState(isTocLoading = false)
        }
    }

    private fun refreshMeta(book: Book) {
        syncUiState()
    }

    private fun upBook(book: Book, source: BookSource?) {
        currentBook = book
        bookSource = source
        syncUiState()
        upCoverByRule(book)
        loadBookCharacters(book.bookUrl)
        loadBookKnowledge(book.bookUrl)
        loadBookEvents(book.bookUrl)
    }

    /** 保留封面规则自动补封面（不依赖书源）。 */
    private fun upCoverByRule(book: Book) {
        if (!book.coverUrl.isNullOrBlank() || !book.customCoverUrl.isNullOrBlank()) return
        viewModelScope.launch {
            val coverUrl = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                BookCover.searchCover(book)
            }
            if (!coverUrl.isNullOrBlank() && currentBook?.bookUrl == book.bookUrl) {
                book.customCoverUrl = coverUrl
                bookRepository.update(book)
                syncUiState()
            }
        }
    }

    private fun syncUiState(isTocLoading: Boolean = _screenState.value.isTocLoading) {
        _screenState.update {
            it.copy(
                book = currentBook?.toBookInfoBookUi(),
                hasChapters = currentChapterList.isNotEmpty(),
                tocLoadFailed = tocLoadFailed,
                webFiles = currentWebFiles,
                relatedBooks = currentRelatedBooks.toImmutableList(),
                characters = currentCharacters.toImmutableList(),
                highlightedTags = currentHighlightedTags,
                kindLabels = currentKindLabels,
                groupNames = currentGroupNames,
                hasCustomGroup = currentHasCustomGroup,
                readRecordTotalTime = currentReadRecordTotalTime,
                readRecordTimelineDays = currentReadRecordTimelineDays,
                inBookshelf = inBookshelf,
                bookSource = bookSource,
                bookSourceUi = null,
                isTocLoading = isTocLoading,
                deleteAlertEnabled = LocalConfig.bookInfoDeleteAlert,
                deleteOriginal = LocalConfig.deleteBookOriginal,
            )
        }
    }

    private fun onRelatedBookClick(book: SearchBook) {
        emitEffect(
            BookInfoEffect.NavigateToBookInfo(
                name = book.name,
                author = book.author,
                bookUrl = book.bookUrl,
                origin = book.origin,
                coverPath = book.coverUrl,
            )
        )
    }


    private fun openCharacterDetail(characterId: String?) {
        val bookUrl = currentBook?.bookUrl ?: return
        emitEffect(BookInfoEffect.OpenCharacterDetail(bookUrl, characterId))
    }

    private fun openCharacterNetwork() {
        val bookUrl = currentBook?.bookUrl ?: return
        emitEffect(BookInfoEffect.OpenCharacterNetwork(bookUrl))
    }

    private fun openKnowledgeList() {
        val bookUrl = currentBook?.bookUrl ?: return
        emitEffect(BookInfoEffect.OpenKnowledgeList(bookUrl))
    }

    private fun openCharacterList() {
        val bookUrl = currentBook?.bookUrl ?: return
        emitEffect(BookInfoEffect.OpenCharacterList(bookUrl))
    }

    private fun openEventList() {
        val bookUrl = currentBook?.bookUrl ?: return
        emitEffect(BookInfoEffect.OpenEventList(bookUrl))
    }

    private var knowledgeLoadJob: Job? = null
    private var eventLoadJob: Job? = null
    private var currentKnowledgeEntries: List<BookInfoKnowledgeUi> = emptyList()
    private var currentRecentEvents: List<BookInfoEventUi> = emptyList()

    private fun loadBookCharacters(bookUrl: String) {
        characterLoadJob?.cancel()
        characterLoadJob = viewModelScope.launch {
            val roleOrder = mapOf(
                io.legado.app.data.entities.BookCharacterProfile.ROLE_MALE_LEAD to 0,
                io.legado.app.data.entities.BookCharacterProfile.ROLE_FEMALE_LEAD to 1,
                io.legado.app.data.entities.BookCharacterProfile.ROLE_MALE_SUPPORTING to 2,
                io.legado.app.data.entities.BookCharacterProfile.ROLE_FEMALE_SUPPORTING to 3,
            )
            val characters = try {
                withContext(IO) {
                    bookKnowledgeGateway.getCharacterProfiles(bookUrl, limit = 50)
                }.sortedBy { roleOrder[it.role] ?: 99 }
                    .map {
                        val tags = GSON.fromJsonArray<String>(it.tagsJson).getOrNull().orEmpty()
                        BookInfoCharacterUi(
                            id = it.id,
                            name = it.name,
                            avatarUri = it.avatarUri,
                            role = it.role,
                            tags = tags.joinToString(" | "),
                            summary = it.summary,
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emptyList()
            }
            if (currentBook?.bookUrl != bookUrl) return@launch
            currentCharacters = characters
            _screenState.update {
                it.copy(characters = currentCharacters.toImmutableList())
            }
        }
    }

    private fun loadBookKnowledge(bookUrl: String) {
        knowledgeLoadJob?.cancel()
        knowledgeLoadJob = viewModelScope.launch {
            val entries = try {
                withContext(IO) {
                    bookKnowledgeGateway.searchKnowledgeEntries(bookUrl, "", null, null, 10)
                }.map {
                    BookInfoKnowledgeUi(
                        id = it.id,
                        type = it.type,
                        title = it.title,
                        summary = it.content.take(80),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emptyList()
            }
            if (currentBook?.bookUrl != bookUrl) return@launch
            currentKnowledgeEntries = entries
            _screenState.update {
                it.copy(knowledgeEntries = currentKnowledgeEntries.toImmutableList())
            }
        }
    }

    private fun loadBookEvents(bookUrl: String) {
        eventLoadJob?.cancel()
        eventLoadJob = viewModelScope.launch {
            val events = try {
                withContext(IO) {
                    bookKnowledgeGateway.getCharacterEvents(bookUrl, null, null, 10)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emptyList()
            }
            if (currentBook?.bookUrl != bookUrl) return@launch
            val profiles = try {
                withContext(IO) {
                    bookKnowledgeGateway.getCharacterProfiles(bookUrl, 200)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emptyList()
            }
            val nameMap = profiles.associate { it.id to it.name }
            currentRecentEvents = events.map { event ->
                BookInfoEventUi(
                    id = event.id,
                    chapterTitle = event.chapterTitle,
                    eventTimeText = event.eventTimeText,
                    content = event.content.take(80),
                    characterName = nameMap[event.characterId].orEmpty(),
                )
            }
            _screenState.update {
                it.copy(recentEvents = currentRecentEvents.toImmutableList())
            }
        }
    }






    private fun showMessage(resId: Int) = showMessage(context.getString(resId))

    private fun showMessage(message: String) {
        emitEffect(BookInfoEffect.ShowMessage(message))
    }

    private fun emitEffect(effect: BookInfoEffect) {
        _effects.tryEmit(effect)
    }

    private fun Book.toBookInfoBookUi(): BookInfoBookUi {
        return BookInfoBookUi(
            bookUrl = bookUrl,
            name = name,
            author = author,
            realAuthor = getRealAuthor(),
            origin = origin,
            originName = originName,
            coverPath = getDisplayCover(),
            webCoverUrl = coverUrl?.takeIf {
                it.startsWith("http://") || it.startsWith("https://")
            },
            group = group,
            isLocal = isLocal,
            type = type,
            canUpdate = canUpdate,
            splitLongChapter = getSplitLongChapter(),
            durChapterTitle = durChapterTitle,
            latestChapterTitle = latestChapterTitle,
            totalChapterNum = totalChapterNum,
            durChapterIndex = durChapterIndex,
            durChapterPos = durChapterPos,
            remark = remark,
            intro = getDisplayIntro(),
        )
    }


    private fun Book.uiCopy(): Book {
        return copy().also { snapshot ->
            snapshot.infoHtml = infoHtml
            snapshot.tocHtml = tocHtml
            snapshot.downloadUrls = downloadUrls
        }
    }
}

/**
 * 把三类设置（各自的 SSOT）叠加到屏幕状态上，得到完整的 UI 状态。
 * 纯函数：设置字段只来自参数，与屏幕状态如何重置无关。
 */
internal fun BookInfoUiState.withSettings(
    theme: ThemeSettings,
    cover: CoverSettings,
    other: OtherSettings,
): BookInfoUiState = copy(
    bookInfoFollowCoverColor = theme.bookInfoFollowCoverColor,
    bookInfoNetworkCoverBackground = theme.bookInfoNetworkCoverBackground,
    bookInfoDefaultCoverBackground = theme.bookInfoDefaultCoverBackground,
    defaultCover = cover.defaultCover,
    defaultCoverDark = cover.defaultCoverDark,
    showMangaUi = other.showMangaUi,
)

private val BookInfoWebFile.suffix: String
    get() = UrlUtil.getSuffix(name)

private val BookInfoWebFile.isSupported: Boolean
    get() = AppPattern.bookFileRegex.matches(name)

private val BookInfoWebFile.isSupportDecompress: Boolean
    get() = AppPattern.archiveFileRegex.matches(name)

private data class RelatedBooksDef(
    val key: String? = null,
    val title: String? = null,
    val url: String? = null,
)
