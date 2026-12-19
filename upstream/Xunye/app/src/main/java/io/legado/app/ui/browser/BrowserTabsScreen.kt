package io.legado.app.ui.browser

import androidx.compose.ui.layout.onGloballyPositioned
import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.legado.app.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.browser.engine.BrowserFormFactor
import io.legado.app.browser.engine.BrowserTab
import io.legado.app.browser.engine.BrowserTabManager
import io.legado.app.browser.engine.BrowserTabPreviewSize
import io.legado.app.browser.engine.BrowserTabThumbnailStore
import io.legado.app.domain.gateway.PrivateAccessGateway
import io.legado.app.domain.model.PrivateAccessState
import io.legado.app.domain.model.PrivateUnlockTarget
import io.legado.app.domain.model.settings.PrivateAccessSettings
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.privacy.IncognitoTabsVerifyDialog
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.ui.widget.components.topbar.TopBarButtonStyle
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton
import org.koin.compose.koinInject

@Composable
fun BrowserTabsScreen(
    onBack: () -> Unit,
    onOpenActiveTab: () -> Unit = {},
    /**
     * SPEC-210: tablet shell Column already reserves statusBars — pass false when
     * embedded under [TabletBrowserShell] to avoid a double gap.
     */
    applyStatusBarInsets: Boolean = true,
) {
    BrowserTheme {
        PhoneTabTransition(onBack, onOpenActiveTab) { back, select, closeAll ->
            BrowserTabsBody(onBack, onOpenActiveTab, applyStatusBarInsets, back, select, closeAll)
        }
    }
}

@Composable
private fun BrowserTabsBody(
    onBack: () -> Unit,
    onOpenActiveTab: () -> Unit,
    applyStatusBarInsets: Boolean = true,
    returnToPage: () -> Unit = onBack,
    selectPage: (BrowserTab) -> Unit,
    closeAll: () -> Unit,
) {
    val tabs by BrowserTabManager.tabs.collectAsStateWithLifecycle()
    val activeId by BrowserTabManager.activeTabId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val thumbRev by BrowserTabThumbnailStore.revision.collectAsStateWithLifecycle()
    val activeIncognito = tabs.firstOrNull { it.id == activeId }?.incognito == true
    // SPEC-294: 标签页切到无痕分段前验证。设置与访问状态用 null 初始值等待首帧，
    // 避免"设置还没到就先显示无痕列表"的泄漏窗口。
    val privateGateway: PrivateAccessGateway = koinInject()
    val accessState by privateGateway.state.collectAsStateWithLifecycle(initialValue = null)
    val accessSettings by privateGateway.settings.collectAsStateWithLifecycle(initialValue = null)
    val access = accessState ?: PrivateAccessState()
    val settings = accessSettings ?: PrivateAccessSettings()
    val gateActive = settings.enabled && access.hasPassword && settings.verifyOnIncognitoTabs
    // 这里不用 isIncognitoTabsGranted() 的“总开关关闭即放行”短路：gateActive 已经
    // 包含总开关，避免 state/settings 两条 flow 到达顺序造成一帧误放行。
    val granted = access.isUnlocked || access.incognitoTabsGranted
    var verifiedNow by remember { mutableStateOf(false) }
    val effectiveGranted = granted || verifiedNow
    var showIncognito by remember { mutableStateOf(false) }
    var verifyRequested by remember { mutableStateOf(false) }
    var initialModeApplied by remember { mutableStateOf(false) }
    val modeReady = accessState != null && accessSettings != null
    fun selectMode(next: Boolean) {
        // 设置/密码状态尚未到达时不允许切到无痕，避免抢在 gateActive 计算前绕过。
        if (next && !modeReady) return
        if (next) {
            if (!gateActive || effectiveGranted) {
                showIncognito = true
            } else {
                verifyRequested = true
            }
        } else {
            // 「每次验证」频率下，离开无痕分段即撤销；其它频率由 gateway 自行忽略。
            if (gateActive) privateGateway.revoke(PrivateUnlockTarget.IncognitoTabs)
            verifiedNow = false
            showIncognito = false
        }
    }
    LaunchedEffect(accessState, accessSettings) {
        if (initialModeApplied) return@LaunchedEffect
        if (accessState == null || accessSettings == null) return@LaunchedEffect
        initialModeApplied = true
        showIncognito = activeIncognito && !gateActive
    }
    LaunchedEffect(gateActive, effectiveGranted) {
        if (gateActive && !effectiveGranted && showIncognito) showIncognito = false
    }
    // SPEC-257: warm disk thumbs into memory. SPEC-287: never capture the grid itself.
    LaunchedEffect(Unit) {
        BrowserTabThumbnailStore.preloadFromDisk(
            tabs.filter { !it.incognito && it.id != activeId }.map { it.id } +
                listOfNotNull(tabs.firstOrNull { !it.incognito && it.id == activeId }?.id),
        )
    }
    DisposableEffect(Unit) {
        BrowserTabThumbnailStore.beginCaptureOverlay()
        onDispose {
            BrowserTabThumbnailStore.endCaptureOverlay()
            privateGateway.revoke(PrivateUnlockTarget.IncognitoTabs)
        }
    }

    val normalCount = tabs.count { !it.incognito }
    val incognitoCount = tabs.count { it.incognito }
    var closingTabs by remember { mutableStateOf<List<BrowserTab>?>(null) }
    var closingRevision by remember { mutableStateOf(0) }
    val visibleTabs = remember(tabs, showIncognito) {
        // SPEC-318: 标签页排序改为「新 → 旧」。管理器按创建顺序追加，故整体反转。
        tabs.filter { it.incognito == showIncognito }.asReversed()
    }
    // SPEC-080: tablet tabs grid is 4 columns.
    val configuration = LocalConfiguration.current
    val isTablet = BrowserFormFactor.isTablet(configuration)
    // SPEC-182: phone landscape uses 3 columns with screen-aspect thumbnails.
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val columns = if (isTablet) BrowserTabPreviewSize.TABLET_COLUMNS
        else TabletBrowserLayout.phoneTabsColumns(landscape)

    // SPEC-299: 「全部关闭」只作用于当前分段；该分段全锁定时提示而不是静默无反应。
    fun closeAllInCurrentSegment() {
        if (closingTabs != null) return
        val closed = BrowserTabManager.closeAllOfMode(showIncognito, returnHome = true)
        if (closed) {
            closingTabs = visibleTabs
            closingRevision = thumbRev
            closeAll()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.x_browser_a_close_all_locked),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val displayedTabs = closingTabs ?: visibleTabs
    val initialGridIndex = remember(showIncognito) {
        visibleTabs.indexOfFirst { it.id == activeId }.coerceAtLeast(0).let { it - it % columns }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(initialGridIndex)
    // SPEC-079: no liquid-glass backdrop / content sampling on tabs page.
    AppScaffold(
        disableContentSampling = true,
        disableLiquidGlass = true,
        topBar = {
            TabsModeTopBar(
                showIncognito = showIncognito,
                normalCount = normalCount,
                incognitoCount = incognitoCount,
                onShowIncognitoChange = { selectMode(it) },
                onBack = returnToPage,
                showCloseAll = isTablet,
                applyStatusBarInsets = applyStatusBarInsets,
                onCloseAll = {
                    // SPEC-299: 顶栏 CloseAll 与底部 ✕ 同语义，只关当前分段。
                    closeAllInCurrentSegment()
                },
                onNewTab = {
                    BrowserTabManager.openNewTab(
                        url = null,
                        incognito = showIncognito,
                        select = true,
                    )
                    onBack()
                    onOpenActiveTab()
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (displayedTabs.isEmpty()) {
                Text(
                    if (showIncognito) {
                        stringResource(R.string.x_browser_a_tabs_empty_incognito)
                    } else {
                        stringResource(R.string.x_browser_a_tabs_empty)
                    },
                    modifier = Modifier.align(Alignment.Center),
                    color = LegadoTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(BrowserUiTokens.PagePaddingH),
                    horizontalArrangement = Arrangement.spacedBy(BrowserUiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(BrowserUiTokens.SpaceMd),
                ) {
                    items(displayedTabs, key = { it.id }) { tab ->
                        SwipeCloseTabCard(
                            tab = tab,
                            selected = tab.id == activeId,
                            thumbRev = if (closingTabs != null) closingRevision else thumbRev,
                            onClick = { selectPage(tab) },
                            onClose = { BrowserTabManager.close(tab.id) },
                            onToggleLock = {
                                val locked = BrowserTabManager.toggleTabLocked(tab.id)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (locked) {
                                            R.string.x_browser_a_tab_locked
                                        } else {
                                            R.string.x_browser_a_tab_unlocked
                                        },
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                }
            }
            // SPEC-196: 手机底部居中「全部关闭」（仅 icon、Close、距底 32dp、中靠下阴影）。
            // 平板已有顶栏 CloseAll（SPEC-080），不重复。常规+无痕一起关，语义同顶栏键。
            if (!isTablet && tabs.isNotEmpty()) {
                val scheme = LegadoTheme.colorScheme
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 32.dp)
                        .size(48.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = CircleShape,
                            ambientColor = Color.Transparent,
                            spotColor = Color.Black.copy(alpha = 0.35f),
                        )
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerLow)
                        .clickable {
                            // SPEC-299: 只清空当前分段（常规/无痕互不影响）。
                            closeAllInCurrentSegment()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    SymbolIcon(
                        Symbols.Close,
                        contentDescription = stringResource(R.string.x_browser_a_close_all),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }

    if (verifyRequested) {
        IncognitoTabsVerifyDialog(
            onDismiss = { verifyRequested = false },
            onVerified = {
                verifyRequested = false
                verifiedNow = true
                showIncognito = true
            },
            gateway = privateGateway,
        )
    }
}

/** SPEC-055/071/080: back + centered 50% mode capsule; tablet adds CloseAll left of Add. */
@Composable
private fun TabsModeTopBar(
    showIncognito: Boolean,
    normalCount: Int,
    incognitoCount: Int,
    onShowIncognitoChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNewTab: () -> Unit,
    showCloseAll: Boolean = false,
    onCloseAll: () -> Unit = {},
    applyStatusBarInsets: Boolean = true,
) {
    val scheme = LegadoTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.surface)
            .then(
                if (applyStatusBarInsets) {
                    Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            // SPEC-079: force Tonal — no liquid-glass sampling on tabs chrome.
            TopBarNavigationButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
                style = TopBarButtonStyle.Tonal,
            )
            TabsModeSegmentedControl(
                showIncognito = showIncognito,
                normalCount = normalCount,
                incognitoCount = incognitoCount,
                onShowIncognitoChange = onShowIncognitoChange,
                modifier = Modifier
                    .align(Alignment.Center)
                    // SPEC-275: 英文 Normal/Incognito 较长，控件由屏宽 50% 加宽到 62%。
                    .fillMaxWidth(0.62f),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = BrowserUiTokens.PagePaddingH),
                verticalAlignment = Alignment.CenterVertically,
                // SPEC-196: 关闭键与新建标签页至少 4dp 间距（原来无间距参数）。
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // SPEC-080: tablet CloseAll immediately left of New. SPEC-196: icon = Close.
                if (showCloseAll) {
                    TopBarActionButton(
                        onClick = onCloseAll,
                        symbol = Symbols.Close,
                        contentDescription = stringResource(R.string.x_browser_a_close_all),
                        style = TopBarButtonStyle.Tonal,
                    )
                }
                TopBarActionButton(
                    onClick = onNewTab,
                    symbol = Symbols.Add,
                    contentDescription = stringResource(R.string.x_browser_a_new_tab),
                    style = TopBarButtonStyle.Tonal,
                )
            }
        }
    }
}

@Composable
private fun TabsModeSegmentedControl(
    showIncognito: Boolean,
    normalCount: Int,
    incognitoCount: Int,
    onShowIncognitoChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LegadoTheme.colorScheme
    val shape = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(scheme.surfaceContainerHighest)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / 2
        val targetOffset = if (showIncognito) segmentWidth else 0.dp
        val indicatorOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = tween(durationMillis = 220),
            label = "tabsModeIndicator",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(shape)
                .background(scheme.surface)
                .zIndex(0f),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f),
        ) {
            ModeSegment(
                label = stringResource(R.string.x_browser_a_mode_normal, normalCount),
                selected = !showIncognito,
                onClick = { onShowIncognitoChange(false) },
            )
            ModeSegment(
                label = stringResource(R.string.x_browser_a_mode_incognito, incognitoCount),
                selected = showIncognito,
                onClick = { onShowIncognitoChange(true) },
            )
        }
    }
}

@Composable
private fun RowScope.ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SwipeCloseTabCard(
    tab: BrowserTab,
    selected: Boolean,
    thumbRev: Int,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.35f },
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onClose()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        backgroundContent = {},
    ) {
        TabCard(
            tab = tab,
            selected = selected,
            thumbRev = thumbRev,
            onClick = onClick,
            onClose = onClose,
            onToggleLock = onToggleLock,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabCard(
    tab: BrowserTab,
    selected: Boolean,
    thumbRev: Int,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    val transition = LocalTabTransition.current
    val memoryPreview = remember(tab.id, tab.url, tab.incognito, thumbRev) {
        when {
            tab.incognito -> null
            tab.url.isNullOrBlank() -> HomePreviews.get(tab.id)?.bitmap
            else -> BrowserTabThumbnailStore.peek(tab.id)
        }
    }
    val diskPreview by produceState<android.graphics.Bitmap?>(null, tab.id, tab.incognito, tab.url) {
        value = if (!tab.incognito && !tab.url.isNullOrBlank()) {
            BrowserTabThumbnailStore.load(tab.id)
        } else null
    }
    val preview = if (tab.incognito) null else memoryPreview ?: diskPreview
    if (transition != null && !tab.incognito && preview != null) {
        DisposableEffect(transition, tab.id) {
            onDispose { transition.cards.remove(tab.id) }
        }
    }
    // SPEC-318: 缩略图固定宽高比——手机竖 3:4、手机横 18:9；平板竖 2:3、平板横 3:2。
    val configuration = LocalConfiguration.current
    val isTablet = BrowserFormFactor.isTablet(configuration)
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val effectiveAspect = BrowserTabPreviewSize.aspect(isTablet, landscape)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BrowserUiTokens.CardCorner))
            .background(scheme.surfaceContainer)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onToggleLock,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BrowserUiTokens.SpaceSm, vertical = BrowserUiTokens.SpaceXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SymbolIcon(
                Symbols.Language,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = scheme.onSurfaceVariant,
            )
            Text(
                BrowserTabManager.tabGridTitle(tab, stringResource(R.string.x_engine_new_tab)),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = scheme.onSurface,
            )
            if (tab.locked) {
                SymbolIcon(
                    Symbols.Lock,
                    contentDescription = stringResource(R.string.x_browser_a_tab_locked),
                    modifier = Modifier.size(16.dp),
                    tint = scheme.primary,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(BrowserUiTokens.ControlSmall)) {
                SymbolIcon(
                    Symbols.Close,
                    contentDescription = stringResource(R.string.close),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(effectiveAspect)
                .padding(horizontal = BrowserUiTokens.SpaceSm)
                .padding(bottom = BrowserUiTokens.SpaceSm)
                .clip(RoundedCornerShape(BrowserUiTokens.SpaceLg))
                .background(
                    if (selected) BrowserUiTokens.Primary.copy(alpha = 0.12f) else scheme.surfaceVariant,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = BrowserTabManager.tabGridTitle(
                        tab,
                        stringResource(R.string.x_engine_new_tab),
                    ),
                    contentScale = ContentScale.Crop,
                    filterQuality = if (isTablet) FilterQuality.Medium else FilterQuality.Low,
                    modifier = Modifier.fillMaxSize().then(
                        if (transition != null && !tab.incognito) Modifier.onGloballyPositioned {
                            transition.cards[tab.id] = it
                        } else Modifier
                    ),
                )
            } else {
                Text(
                    if (tab.url.isNullOrBlank()) {
                        stringResource(R.string.x_engine_new_tab)
                    } else {
                        stringResource(R.string.x_browser_a_tab_web)
                    },
                    color = if (selected) BrowserUiTokens.Primary else scheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
        }
    }
}
