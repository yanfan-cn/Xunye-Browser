package io.legado.app.ui.book.read

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.data.repository.ReadPreferences
import io.legado.app.domain.usecase.BookmarkTargetVerdict
import io.legado.app.ui.book.read.sheet.AiRewritePresetConfigSheet
import io.legado.app.ui.book.read.sheet.AiTextCleanSheet
import io.legado.app.ui.book.read.sheet.AiTextRewriteSheet
import io.legado.app.ui.book.read.sheet.BgTextConfigSheet
import io.legado.app.ui.book.read.sheet.ChapterSummarySheet
import io.legado.app.ui.book.read.sheet.CharsetConfigSheet
import io.legado.app.ui.book.read.sheet.ClickActionConfigSheet
import io.legado.app.ui.book.read.sheet.ContentEditSheet
import io.legado.app.ui.book.read.sheet.DownloadSheet
import io.legado.app.ui.book.read.sheet.EyeProtectionConfigSheet
import io.legado.app.ui.book.read.sheet.FloatingBarIconConfigSheet
import io.legado.app.ui.book.read.sheet.HighlightRuleConfigSheet
import io.legado.app.ui.book.read.sheet.MarkingSheet
import io.legado.app.ui.book.read.sheet.MoreConfigSheet
import io.legado.app.ui.book.read.sheet.PageAnimConfigSheet
import io.legado.app.ui.book.read.sheet.PageKeyConfigSheet
import io.legado.app.ui.book.read.sheet.ReadAloudConfigContent
import io.legado.app.ui.book.read.sheet.ReadAloudNumberConfigSheet
import io.legado.app.ui.book.read.sheet.ReaderMoreActionsSheet
import io.legado.app.ui.book.read.sheet.ShadowSetSheet
import io.legado.app.ui.book.read.sheet.SimulatedReadingSheet
import io.legado.app.ui.book.read.sheet.TextProcessingSheet
import io.legado.app.ui.book.read.sheet.ToolButtonConfigSheet
import io.legado.app.ui.book.read.sheet.UnderlineConfigSheet
import io.legado.app.ui.book.readaloud.player.ReadAloudPlayerViewModel
import io.legado.app.ui.dict.DictSheet
import io.legado.app.ui.widget.components.FontFolderState
import io.legado.app.ui.widget.components.FontSelectSheet
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.bookmark.BookmarkEditSheet
import io.legado.app.ui.widget.components.log.AppLogSheet
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.flow.collectLatest

/**
 * Stateless reader overlays: back handling, dialogs and sheets.
 * [ReadBookRouteScreen] owns the Compose Canvas reading surface.
 */
@Composable
fun ReadBookOverlayRoute(
    viewModel: ReadBookViewModel,
    state: ReadBookUiState,
    preferences: ReadPreferences,
    onOpenTextSelectMenuConfig: () -> Unit,
    onPickBookmarkBadgeImage: () -> Unit,
    onResetBookmarkBadge: () -> Unit,
) {
    val aiActive = rememberFeatureActivated(
        state.activeSheet is ReadBookSheet.ChapterSummary ||
            state.activeSheet is ReadBookSheet.AiTextClean ||
            state.activeSheet is ReadBookSheet.AiTextRewrite ||
            state.activeSheet is ReadBookSheet.AiRewritePresetConfig
    )
    val highlightActive = rememberFeatureActivated(
        state.activeSheet is ReadBookSheet.HighlightRuleConfig
    )
    val markingActive = rememberFeatureActivated(state.activeSheet is ReadBookSheet.Marking)
    val contentEditActive = rememberFeatureActivated(state.activeSheet is ReadBookSheet.ContentEdit)
    val contentProcessActive = rememberFeatureActivated(
        state.activeSheet is ReadBookSheet.TextProcessing
    )
    val aiState = if (aiActive) {
        viewModel.aiState.collectAsStateWithLifecycle().value
    } else ReadAiUiState()
    val highlightRuleState = if (highlightActive) {
        viewModel.highlightRuleState.collectAsStateWithLifecycle().value
    } else HighlightRuleConfigUiState()
    val markingState = if (markingActive) {
        viewModel.markingState.collectAsStateWithLifecycle().value
    } else MarkingUiState()
    val contentEditState = if (contentEditActive) {
        viewModel.contentEditState.collectAsStateWithLifecycle().value
    } else ContentEditUiState()
    val contentProcessState = if (contentProcessActive) {
        viewModel.contentProcessState.collectAsStateWithLifecycle().value
    } else ContentProcessConfigUiState()
    ReadBookScreen(
        state = state,
        aiState = aiState,
        highlightRuleState = highlightRuleState,
        markingState = markingState,
        contentEditState = contentEditState,
        contentProcessState = contentProcessState,
        preferences = preferences,
        onIntent = viewModel::onIntent,
        onOpenTextSelectMenuConfig = onOpenTextSelectMenuConfig,
        onPickBookmarkBadgeImage = onPickBookmarkBadgeImage,
        onResetBookmarkBadge = onResetBookmarkBadge,
    )
}

@Composable
private fun rememberFeatureActivated(active: Boolean): Boolean {
    var activated by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active) activated = true
    }
    return active || activated
}

@Composable
fun ReadBookScreen(
    state: ReadBookUiState,
    aiState: ReadAiUiState,
    highlightRuleState: HighlightRuleConfigUiState,
    markingState: MarkingUiState,
    contentEditState: ContentEditUiState,
    contentProcessState: ContentProcessConfigUiState,
    preferences: ReadPreferences,
    onIntent: (ReadBookIntent) -> Unit,
    onOpenTextSelectMenuConfig: () -> Unit,
    onPickBookmarkBadgeImage: () -> Unit,
    onResetBookmarkBadge: () -> Unit,
) {
    // Dialogs driven by activeDialog state
    val restoreDialog = state.activeDialog as? ReadBookDialog.ConfirmRestoreProgress
    val syncDialog = state.activeDialog as? ReadBookDialog.SureSyncProgress
    val restoreLastProgressDialog = state.activeDialog as? ReadBookDialog.RestoreLastBookProgress
    val skipDialog = state.activeDialog as? ReadBookDialog.ConfirmSkipToChapter
    val payDialog = state.activeDialog as? ReadBookDialog.ConfirmChapterPay
    val addToBookshelfDialog = state.activeDialog as? ReadBookDialog.ConfirmAddToBookshelf
    val readRecordAliasDialog = state.activeDialog as? ReadBookDialog.ReadRecordAliasConflict
    var rememberAliasChoice by remember(readRecordAliasDialog) { mutableStateOf(false) }

    AppAlertDialog(
        show = readRecordAliasDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.ResolveReadRecordAlias(false, rememberAliasChoice)) },
        title = stringResource(R.string.read_record_alias_title),
        text = readRecordAliasDialog?.let {
            stringResource(R.string.read_record_alias_message, it.bookName, it.readTime / 60000, it.author)
        }.orEmpty(),
        confirmText = stringResource(R.string.read_record_alias_merge),
        onConfirm = { onIntent(ReadBookIntent.ResolveReadRecordAlias(true, rememberAliasChoice)) },
        dismissText = stringResource(R.string.read_record_alias_keep_separate),
        onDismiss = { onIntent(ReadBookIntent.ResolveReadRecordAlias(false, rememberAliasChoice)) },
        content = {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = rememberAliasChoice,
                    onCheckedChange = { rememberAliasChoice = it },
                )
                AppText(stringResource(R.string.read_record_alias_remember))
                TextButton(onClick = {
                    onIntent(ReadBookIntent.ClearReadRecordAliasDecisions)
                }) {
                    AppText(stringResource(R.string.read_record_alias_revoke))
                }
            }
        },
    )

    AppAlertDialog(
        show = restoreDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.DismissDialog) },
        title = stringResource(R.string.restore_progress),
        text = stringResource(R.string.found_cloud_progress),
        confirmText = stringResource(R.string.ok),
        onConfirm = {
            restoreDialog?.let { onIntent(ReadBookIntent.SureNewProgress(it.progress)) }
            onIntent(ReadBookIntent.DismissDialog)
        },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.DismissDialog) },
    )
    AppAlertDialog(
        show = syncDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.DismissDialog) },
        title = stringResource(R.string.sync_progress),
        text = stringResource(R.string.progress_exceeds_cloud),
        confirmText = stringResource(R.string.ok),
        onConfirm = {
            syncDialog?.let { onIntent(ReadBookIntent.SureSyncProgress(it.progress)) }
            onIntent(ReadBookIntent.DismissDialog)
        },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.DismissDialog) },
    )
    AppAlertDialog(
        show = restoreLastProgressDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.KeepCurrentBookProgress) },
        title = stringResource(R.string.draw),
        text = stringResource(R.string.restore_last_book_process),
        confirmText = stringResource(R.string.ok),
        onConfirm = { onIntent(ReadBookIntent.RestoreLastBookProgress) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.KeepCurrentBookProgress) },
    )
    AppAlertDialog(
        show = skipDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.DismissDialog) },
        title = stringResource(R.string.chapter_list),
        text = stringResource(R.string.confirm_skip_to_chapter),
        confirmText = stringResource(R.string.ok),
        onConfirm = { onIntent(ReadBookIntent.DismissDialog) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.DismissDialog) },
    )
    AppAlertDialog(
        show = payDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.DismissDialog) },
        title = stringResource(R.string.chapter_pay),
        text = payDialog?.chapterTitle ?: "",
        confirmText = stringResource(R.string.ok),
        onConfirm = {
            onIntent(ReadBookIntent.DismissDialog)
            onIntent(ReadBookIntent.ConfirmPayAction)
        },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.DismissDialog) },
    )
    AppAlertDialog(
        show = addToBookshelfDialog != null,
        onDismissRequest = { onIntent(ReadBookIntent.ExitWithoutAddingCurrentBookToBookshelf) },
        title = stringResource(R.string.add_to_bookshelf),
        text = stringResource(
            R.string.check_add_bookshelf,
            addToBookshelfDialog?.bookName.orEmpty()
        ),
        confirmText = stringResource(R.string.ok),
        onConfirm = { onIntent(ReadBookIntent.ConfirmAddCurrentBookToBookshelf) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.ExitWithoutAddingCurrentBookToBookshelf) },
    )

    // 书签/笔记跳转前校验未通过的确认框
    val pendingTarget = state.pendingBookmarkTarget
    AppAlertDialog(
        show = pendingTarget != null,
        onDismissRequest = { onIntent(ReadBookIntent.CancelBookmarkTargetJump) },
        title = stringResource(R.string.bookmark_target_may_shift),
        text = stringResource(
            when (pendingTarget?.verdict) {
                is BookmarkTargetVerdict.SourceChanged ->
                    R.string.bookmark_target_source_changed

                BookmarkTargetVerdict.TitleMismatch ->
                    R.string.bookmark_target_title_mismatch

                null -> R.string.bookmark_target_title_mismatch
                BookmarkTargetVerdict.Match -> R.string.bookmark_target_title_mismatch
            }
        ),
        confirmText = stringResource(R.string.bookmark_target_jump_anyway),
        onConfirm = { onIntent(ReadBookIntent.ConfirmBookmarkTargetJump) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = { onIntent(ReadBookIntent.CancelBookmarkTargetJump) },
    )

    // AppModalBottomSheet-based sheets — always composed, controlled by show flag
    // for proper enter/exit animations
    val dismissSheet = { onIntent(ReadBookIntent.DismissSheet) }

    ShadowSetSheet(
        show = state.activeSheet is ReadBookSheet.ShadowSet,
        config = state.sheetConfig,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
    )
    TextProcessingSheet(
        show = state.activeSheet is ReadBookSheet.TextProcessing,
        book = state.book,
        allRules = state.allReplaceRules,
        effectiveRules = state.effectiveReplaceRules,
        replaceEnabled = state.useReplaceRule,
        contentProcessState = contentProcessState,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    ReaderMoreActionsSheet(
        show = state.activeSheet is ReadBookSheet.MoreActions,
        state = state,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    UnderlineConfigSheet(
        show = state.activeSheet is ReadBookSheet.UnderlineConfig,
        config = state.sheetConfig,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
    )
    val fontSelectFolderState = remember(preferences.fontFolder) {
        FontFolderState.Loaded(preferences.fontFolder.takeIf { it.isNotEmpty() }?.toUri())
    }
    val fontSelectSystemTypefaces = stringArrayResource(R.array.system_typefaces)
    FontSelectSheet(
        show = state.activeSheet is ReadBookSheet.FontSelect,
        title = stringResource(R.string.select_font),
        folderState = fontSelectFolderState,
        selectedFontPath = state.styleConfig.textFont,
        onDismissRequest = dismissSheet,
        onSelectFont = { onIntent(ReadBookIntent.SelectFont(it.uri.toString())) },
        onSelectSystemTypeface = { onIntent(ReadBookIntent.SelectSystemTypeface(it)) },
        onOpenFolderPicker = { onIntent(ReadBookIntent.OpenFontFolderPicker) },
        systemTypefaces = fontSelectSystemTypefaces,
    )
    FontSelectSheet(
        show = state.activeSheet is ReadBookSheet.TitleFontSelect,
        title = stringResource(R.string.read_config_title_settings),
        folderState = fontSelectFolderState,
        selectedFontPath = state.styleConfig.titleFont,
        onDismissRequest = dismissSheet,
        onSelectFont = { onIntent(ReadBookIntent.SelectTitleFont(it.uri.toString())) },
        onSelectSystemTypeface = { onIntent(ReadBookIntent.SelectTitleSystemTypeface(it)) },
        onOpenFolderPicker = { onIntent(ReadBookIntent.OpenFontFolderPicker) },
        systemTypefaces = fontSelectSystemTypefaces,
    )
    ToolButtonConfigSheet(
        show = state.activeSheet is ReadBookSheet.ToolButtonConfig,
        items = state.menuConfig.bottomBarButtons,
        customIcons = state.menuConfig.readMenuCustomIcons,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
    )
    EyeProtectionConfigSheet(
        show = state.activeSheet is ReadBookSheet.EyeProtection,
        enabled = state.eyeProtection.enabled,
        intensity = state.eyeProtection.intensity,
        autoNight = state.eyeProtection.autoNight,
        schedule = state.eyeProtection.schedule,
        startTime = state.eyeProtection.startTime,
        endTime = state.eyeProtection.endTime,
        onDismissRequest = dismissSheet,
        onEnabledChange = { onIntent(ReadBookIntent.EyeProtectionEnabledChanged(it)) },
        onIntensityChange = { onIntent(ReadBookIntent.EyeProtectionIntensityChanged(it)) },
        onAutoNightChange = { onIntent(ReadBookIntent.EyeProtectionAutoNightChanged(it)) },
        onScheduleChange = { onIntent(ReadBookIntent.EyeProtectionScheduleChanged(it)) },
        onStartTimeChange = { onIntent(ReadBookIntent.EyeProtectionStartTimeChanged(it)) },
        onEndTimeChange = { onIntent(ReadBookIntent.EyeProtectionEndTimeChanged(it)) },
    )
    FloatingBarIconConfigSheet(
        show = state.activeSheet is ReadBookSheet.FloatingBarIconConfig,
        items = state.menuConfig.titleBarButtons,
        customIcons = state.menuConfig.titleBarCustomIcons,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
    )
    HighlightRuleConfigSheet(
        show = state.activeSheet is ReadBookSheet.HighlightRuleConfig,
        state = highlightRuleState,
        allConfigNames = state.sheetConfig.configNames,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
    )
    MarkingSheet(
        show = state.activeSheet is ReadBookSheet.Marking,
        state = markingState,
        onDismissRequest = { onIntent(ReadBookIntent.DismissMarking) },
        onSave = { style, note ->
            onIntent(ReadBookIntent.SaveMarking(style, note))
        },
        onDelete = { onIntent(ReadBookIntent.DeleteMarking) },
    )
    ContentEditSheet(
        show = state.activeSheet is ReadBookSheet.ContentEdit,
        state = contentEditState,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    ChapterSummarySheet(
        show = state.activeSheet is ReadBookSheet.ChapterSummary,
        state = aiState.chapterSummary,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    AiTextCleanSheet(
        show = state.activeSheet is ReadBookSheet.AiTextClean,
        state = aiState.aiTextClean,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    AiTextRewriteSheet(
        show = state.activeSheet is ReadBookSheet.AiTextRewrite,
        state = aiState.aiTextRewrite,
        onIntent = onIntent,
        onDismissRequest = dismissSheet,
    )
    AiRewritePresetConfigSheet(
        show = state.activeSheet is ReadBookSheet.AiRewritePresetConfig,
        state = aiState.aiRewritePresetConfig,
        onIntent = onIntent,
        onDismissRequest = { onIntent(ReadBookIntent.CloseAiRewritePresetConfig) },
    )
    MoreConfigSheet(
        show = state.activeSheet is ReadBookSheet.MoreConfig,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
        onOpenClickRegionalConfig = {
            onIntent(ReadBookIntent.DismissSheet)
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.ClickActionConfig))
        },
        onOpenPageKeyConfig = {
            onIntent(ReadBookIntent.DismissSheet)
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.PageKeyConfig))
        },
        onOpenTextSelectMenuConfig = onOpenTextSelectMenuConfig,
        onPickBookmarkBadgeImage = onPickBookmarkBadgeImage,
        onResetBookmarkBadge = onResetBookmarkBadge,
    )
    ReadAloudNumberConfigSheet(
        show = state.activeSheet is ReadBookSheet.PreDownloadConfig,
        title = stringResource(R.string.read_aloud_preload),
        description = stringResource(R.string.read_aloud_preload_summary, state.preDownloadNum),
        value = state.preDownloadNum,
        defaultValue = 10,
        valueRange = 0f..100f,
        onValueChange = { onIntent(ReadBookIntent.ApplyPreDownloadNum(it)) },
        onDismissRequest = {
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.ReadAloudConfig))
        },
    )
    ReadAloudNumberConfigSheet(
        show = state.activeSheet is ReadBookSheet.PreSynthesisConcurrencyConfig,
        title = stringResource(R.string.tts_pre_synthesis_concurrency),
        description = stringResource(
            R.string.tts_pre_synthesis_concurrency_summary, state.preSynthesisConcurrency,
        ),
        value = state.preSynthesisConcurrency,
        defaultValue = 3,
        valueRange = 1f..8f,
        onValueChange = { onIntent(ReadBookIntent.ApplyPreSynthesisConcurrency(it)) },
        onDismissRequest = {
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.ReadAloudConfig))
        },
    )
    ReadAloudNumberConfigSheet(
        show = state.activeSheet is ReadBookSheet.AudioCacheCleanConfig,
        title = stringResource(R.string.audio_cache_clean_time),
        description = stringResource(
            R.string.audio_cache_clean_time_summary,
            state.audioCacheCleanTime
        ),
        value = state.audioCacheCleanTime,
        defaultValue = 10,
        valueRange = 0f..10080f,
        onValueChange = { onIntent(ReadBookIntent.ApplyAudioCacheCleanTime(it)) },
        onDismissRequest = {
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.ReadAloudConfig))
        },
    )
    ReadAloudNumberConfigSheet(
        show = state.activeSheet is ReadBookSheet.ParagraphIntervalConfig,
        title = stringResource(R.string.tts_paragraph_interval),
        description = stringResource(
            R.string.tts_paragraph_interval_summary,
            state.readAloudParagraphInterval
        ),
        value = state.readAloudParagraphInterval,
        defaultValue = 0,
        valueRange = 0f..5000f,
        onValueChange = { onIntent(ReadBookIntent.ApplyParagraphInterval(it)) },
        onDismissRequest = {
            onIntent(ReadBookIntent.ShowSheet(ReadBookSheet.ReadAloudConfig))
        },
    )
    AppLogSheet(
        show = state.activeSheet is ReadBookSheet.AppLog,
        onDismissRequest = dismissSheet,
    )
    BgTextConfigSheet(
        show = state.activeSheet is ReadBookSheet.BgTextConfig,
        onDismissRequest = dismissSheet,
        onIntent = onIntent,
        onSelectImage = { onIntent(ReadBookIntent.OpenReadStyleImagePicker) },
        onSelectImageForMode = { isNight ->
            onIntent(ReadBookIntent.OpenReadStyleImagePickerForMode(isNight))
        },
        onImportConfig = { onIntent(ReadBookIntent.OpenReadStyleImport) },
        onExportConfig = { onIntent(ReadBookIntent.OpenReadStyleExport) },
        styleConfig = state.styleConfig,
    )

    val aloudPlayerViewModel: ReadAloudPlayerViewModel =
        org.koin.compose.koinInject()
    val aloudPlayerShellState by aloudPlayerViewModel.uiState.collectAsStateWithLifecycle()
    // 听书播放页是 Activity 级 morph 浮层（见 ReadAloudPlayerMorphHost），阅读器内
    // 只保留经典控制面板自己的朗读配置卡片；两者共用同一份配置内容。
    AppModalBottomSheet(
        show = state.activeSheet is ReadBookSheet.ReadAloudConfig,
        onDismissRequest = dismissSheet,
        title = stringResource(R.string.aloud_config),
    ) {
        ReadAloudConfigContent(
            state = state,
            playerState = aloudPlayerShellState,
            onIntent = onIntent,
            onPlayerIntent = aloudPlayerViewModel::onIntent,
        )
    }

    val dictSheet = state.activeSheet as? ReadBookSheet.Dict
    DictSheet(
        show = dictSheet != null,
        word = dictSheet?.word ?: "",
        onDismissRequest = dismissSheet,
    )
    val photoSheet = state.activeSheet as? ReadBookSheet.Photo
    val galleryImages = remember(photoSheet) {
        val sheet = photoSheet ?: return@remember emptyList()
        sheet.gallery.ifEmpty { listOf(sheet.src) }.filter { it.isNotBlank() }
    }
    io.legado.app.ui.book.read.sheet.ReaderImageGalleryDialog(
        show = photoSheet != null && galleryImages.isNotEmpty(),
        images = galleryImages,
        initialIndex = photoSheet?.index ?: 0,
        sourceOrigin = photoSheet?.sourceOrigin,
        onDismissRequest = dismissSheet,
    )
    val bookmarkSheet = state.activeSheet as? ReadBookSheet.Bookmark
    bookmarkSheet?.let { sheet ->
        BookmarkEditSheet(
            show = true,
            bookmark = sheet.bookmark,
            onDismiss = dismissSheet,
            onSave = { onIntent(ReadBookIntent.SaveBookmark(it)) },
            onDelete = { onIntent(ReadBookIntent.DeleteBookmark(it)) },
        )
    }

    val showCharsetSheet = state.activeSheet is ReadBookSheet.Charset
    val showSimulatedReadingSheet = state.activeSheet is ReadBookSheet.SimulatedReading

    // AlertDialog-based sheets and special cases — conditionally composed
    when (state.activeSheet) {
        is ReadBookSheet.ClickActionConfig -> {
            ClickActionConfigSheet(
                onDismissRequest = dismissSheet,
            )
        }

        is ReadBookSheet.PageKeyConfig -> {
            PageKeyConfigSheet(
                onDismissRequest = dismissSheet,
            )
        }



        is ReadBookSheet.PageAnim -> {
            PageAnimConfigSheet(
                onDismissRequest = dismissSheet,
                onAnimChanged = { onIntent(ReadBookIntent.PageAnimChanged) },
            )
        }

        is ReadBookSheet.Download -> {
            DownloadSheet(
                onDismissRequest = dismissSheet,
                onDownload = { start, end ->
                    onIntent(ReadBookIntent.DismissSheet)
                    onIntent(ReadBookIntent.DownloadChapters(start, end))
                },
            )
        }

        is ReadBookSheet.Charset -> {
            CharsetConfigSheet(
                show = showCharsetSheet,
                onDismissRequest = dismissSheet,
            )
        }

        is ReadBookSheet.SimulatedReading -> {
            SimulatedReadingSheet(
                show = showSimulatedReadingSheet,
                onDismissRequest = dismissSheet,
                onApply = { onIntent(ReadBookIntent.ApplySimulatedReading) },
            )
        }

        is ReadBookSheet.Bookmark -> Unit

        is ReadBookSheet.BookNavigation -> Unit

        is ReadBookSheet.InfoConfig -> {
            // Integrated into TypographyPage
            LaunchedEffect(state.activeSheet) {
                onIntent(ReadBookIntent.DismissSheet)
            }
        }

        null -> {}

        // Sheets using AppModalBottomSheet are composed unconditionally above
        else -> {}
    }
}
