package io.legado.app.ui.book.info

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.preferMangaReader
import io.legado.app.help.security.BiometricUnlockLauncher
import io.legado.app.ui.book.info.edit.BookInfoEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginJsExtensions
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainIntent
import io.legado.app.ui.widget.components.filePicker.FilePickerSheet
import io.legado.app.utils.RealPathUtil
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.externalFiles
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.openFileUri
import io.legado.app.utils.sendToClip
import io.legado.app.utils.takePersistablePermissionSafely
import io.legado.app.utils.toastOnUi
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import splitties.init.appCtx

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BookInfoRouteScreen(
    bookUrl: String,
    name: String? = null,
    author: String? = null,
    origin: String? = null,
    coverPath: String? = null,
    viewModel: BookInfoViewModel,
    onBack: () -> Unit,
    onFinish: (resultCode: Int?, afterTransition: Boolean) -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenReader: (bookUrl: String, inBookshelf: Boolean, chapterChanged: Boolean) -> Unit = { _, _, _ -> },
    onOpenMangaReader: (bookUrl: String, inBookshelf: Boolean, chapterChanged: Boolean) -> Unit = { _, _, _ -> },
    onOpenAudioPlay: (bookUrl: String, inBookshelf: Boolean) -> Unit = { _, _ -> },
    onNavigateToBookInfo: (name: String?, author: String?, bookUrl: String, origin: String?, coverPath: String?) -> Unit = { _, _, _, _, _ -> },
    onOpenCharacterDetail: (bookUrl: String, characterId: String?) -> Unit = { _, _ -> },
    onOpenCharacterNetwork: (bookUrl: String) -> Unit = {},
    onOpenCharacterList: (bookUrl: String) -> Unit = {},
    onOpenKnowledgeList: (bookUrl: String) -> Unit = {},
    onOpenEventList: (bookUrl: String) -> Unit = {},
    /** 私密功能需要本地密码，未设置时引导去设置页（与书架同一条路径） */
    onOpenSettings: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedCoverKey: String? = null,
) {
    val context = LocalContext.current
    val activity = context as AppCompatActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showMangaUi by rememberUpdatedState(uiState.showMangaUi)
    // 资源串在 composable 作用域内解析，避免 LocalContext.current.getString 拿到过期值
    val unlockTitle = stringResource(R.string.private_unlock_title)
    val unlockSubtitle = stringResource(R.string.private_unlock_subtitle)
    val unlockUsePassword = stringResource(R.string.private_unlock_use_password)
    val noPasswordHint = stringResource(R.string.private_content_no_password)
    var showSelectBooksDirSheet by remember { mutableStateOf(false) }

    val tocActivityResult = rememberLauncherForActivityResult(TocActivityResult()) {
        viewModel.onTocResult(it)
    }
    val localBookTreeSelect =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            if (RealPathUtil.getTreePath(uri)?.startsWith(appCtx.externalFiles.parent!!) == true) {
                return@rememberLauncherForActivityResult
            }
            if (uri.isContentScheme()) {
                uri.takePersistablePermissionSafely(activity)
            }
            viewModel.onIntent(BookInfoIntent.SetDefaultBookTreeUri(uri.toString()))
        }
    val infoEditResult = rememberLauncherForActivityResult(
        StartActivityContract(BookInfoEditActivity::class.java)
    ) {
        if (it.resultCode == Activity.RESULT_OK) {
            viewModel.onInfoEdited()
        }
    }

    LaunchedEffect(bookUrl, name, author, origin, coverPath, viewModel) {
        viewModel.initData(
            bookUrl = bookUrl,
            name = name,
            author = author,
            origin = origin,
            coverPath = coverPath
        )
    }


    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshShelfState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel, activity) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                is BookInfoEffect.ShowMessage -> context.toastOnUi(effect.message)
                is BookInfoEffect.Finish -> {
                    onFinish(effect.resultCode, effect.afterTransition)
                }

                is BookInfoEffect.OpenBookInfoEdit -> {
                    infoEditResult.launch {
                        putExtra("bookUrl", effect.bookUrl)
                    }
                }

                is BookInfoEffect.OpenReader -> {
                    when {
                        effect.book.isAudio -> onOpenAudioPlay(
                            effect.book.bookUrl,
                            effect.inBookshelf
                        )

                        effect.book.preferMangaReader(showMangaUi) -> {
                            onOpenMangaReader(
                                effect.book.bookUrl,
                                effect.inBookshelf,
                                effect.chapterChanged,
                            )
                        }
                        else -> {
                        onOpenReader(
                            effect.book.bookUrl,
                            effect.inBookshelf,
                            effect.chapterChanged,
                        )
                        }
                    }
                }

                is BookInfoEffect.OpenToc -> tocActivityResult.launch(effect.bookUrl)


                BookInfoEffect.OpenSelectBooksDir -> showSelectBooksDirSheet = true

                is BookInfoEffect.OpenFile -> activity.openFileUri(effect.uri, effect.mimeType)
                is BookInfoEffect.RunSourceCallback -> {
                when (val action = effect.action) {
                    is BookInfoCallbackAction.Search -> onOpenSearch(action.keyword)
                    is BookInfoCallbackAction.ShareText -> {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, action.text)
                            type = "text/plain"
                        }
                        activity.startActivity(Intent.createChooser(intent, action.chooserTitle))
                    }
                    is BookInfoCallbackAction.CopyText -> activity.sendToClip(action.text)
                    BookInfoCallbackAction.None -> Unit
                }
            }



                is BookInfoEffect.NavigateToBookInfo -> {
                    onNavigateToBookInfo(effect.name, effect.author, effect.bookUrl, effect.origin, effect.coverPath)
                }


                is BookInfoEffect.OpenCharacterDetail -> {
                    onOpenCharacterDetail(effect.bookUrl, effect.characterId)
                }

                is BookInfoEffect.OpenCharacterNetwork -> {
                    onOpenCharacterNetwork(effect.bookUrl)
                }

                is BookInfoEffect.OpenKnowledgeList -> {
                    onOpenKnowledgeList(effect.bookUrl)
                }

                is BookInfoEffect.OpenCharacterList -> {
                    onOpenCharacterList(effect.bookUrl)
                }

                is BookInfoEffect.OpenEventList -> {
                    onOpenEventList(effect.bookUrl)
                }

                BookInfoEffect.RequestBiometricUnlock -> {
                    BiometricUnlockLauncher.launch(
                        activity = activity,
                        title = unlockTitle,
                        subtitle = unlockSubtitle,
                        negativeButtonText = unlockUsePassword,
                        onPassword = { password ->
                            viewModel.onIntent(BookInfoIntent.SubmitPrivatePassword(password))
                        },
                        onFallback = {
                            viewModel.onIntent(BookInfoIntent.ShowPrivatePassword)
                        },
                        onError = { message -> context.toastOnUi(message) },
                    )
                }

                BookInfoEffect.NavigateToLocalPasswordSettings -> {
                    // 只弹提示用户进不去设置页，这里与书架保持一致：说明原因后直接跳过去
                    context.toastOnUi(noPasswordHint)
                    onOpenSettings()
                }
            }
        }
    }

    FilePickerSheet(
        show = showSelectBooksDirSheet,
        onDismissRequest = { showSelectBooksDirSheet = false },
        title = stringResource(R.string.select_book_folder),
        onSelectSysDir = {
            showSelectBooksDirSheet = false
            localBookTreeSelect.launch(null)
        },
    )
    BookInfoScreen(
        state = uiState,
        groups = viewModel.allGroups
            .collectAsStateWithLifecycle(persistentListOf<BookGroup>()).value,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onOpenWebLink = { url ->
            // SPEC-290: write the URL before MainActivity's first frame so the browser
            // session loads directly instead of showing the NTP first.
            activity.startActivity(
                MainActivity.createHomeIntent(activity)
                    .putExtra(MainIntent.EXTRA_OPEN_BROWSER_URL, url),
            )
        },
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        sharedCoverKey = sharedCoverKey,
    )
}
