package io.legado.app.ui.main.my

import io.legado.app.ui.widget.components.icon.Symbols
import android.Manifest
import android.annotation.SuppressLint
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.button.series.SmallPlainButton
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.SwitchSettingItem
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("InlinedApi") // 仅 API 37+ 缺少权限时才发出该 effect，权限名常量会被内联
@Composable
fun MyRouteScreen(
    viewModel: MyViewModel = koinViewModel(),
    onOpenSettings: () -> Unit,
    onNavigateToChat: () -> Unit,
    onNavigate: (PrefClickEvent) -> Unit,
    panel: Boolean = false,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onIntent(MyIntent.StartWebService)
        } else {
            Toast.makeText(
                context,
                R.string.web_service_local_network_permission_denied,
                Toast.LENGTH_LONG
            ).show()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                MyEffect.RequestLocalNetworkPermission -> localNetworkPermissionLauncher.launch(
                    Manifest.permission.ACCESS_LOCAL_NETWORK
                )
            }
        }
    }
    MyScreen(
        state = uiState,
        onIntent = viewModel::onIntent,
        onOpenSettings = onOpenSettings,
        onNavigateToChat = onNavigateToChat,
        onNavigate = onNavigate,
        panel = panel,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyScreen(
    state: MyUiState,
    onIntent: (MyIntent) -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToChat: () -> Unit,
    onNavigate: (PrefClickEvent) -> Unit,
    panel: Boolean = false,
) {
    if (panel) {
        // SPEC-289: tablet floating panel — no scaffold/title bar, content-sized height.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            MyEntries(
                state = state,
                onIntent = onIntent,
                onOpenSettings = onOpenSettings,
                onNavigateToChat = onNavigateToChat,
                onNavigate = onNavigate,
            )
        }
        return
    }
    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()
    AppScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.systemBars
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        topBar = {
            GlassMediumFlexibleTopAppBar(
                title = stringResource(R.string.my),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    adaptiveContentPadding(
                        top = padding.calculateTopPadding(),
                        bottom = 120.dp
                    )
                )
        ) {
            MyEntries(
                state = state,
                onIntent = onIntent,
                onOpenSettings = onOpenSettings,
                onNavigateToChat = onNavigateToChat,
                onNavigate = onNavigate,
            )
        }
    }
}

/** SPEC-059/205/289: shared "My" entries — no "广告" placeholder. */
@Composable
private fun MyEntries(
    state: MyUiState,
    onIntent: (MyIntent) -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToChat: () -> Unit,
    onNavigate: (PrefClickEvent) -> Unit,
) {
    SplicedColumnGroup(
        title = ""
    ) {
        WebServiceSettingBlock(
            uiState = state,
            onToggleWebService = {
                onIntent(MyIntent.ToggleWebService)
            },
            onNavigate = onNavigate
        )
        ClickableSettingItem(
            title = stringResource(R.string.ai_chat),
            symbol = Symbols.AutoAwesome,
            onClick = onNavigateToChat
        )
        ClickableSettingItem(
            title = stringResource(R.string.setting),
            symbol = Symbols.Settings,
            onClick = {
                onOpenSettings()
            }
        )
        ClickableSettingItem(
            title = stringResource(R.string.bookmark),
            symbol = Symbols.Bookmark,
            onClick = {
                onNavigate(PrefClickEvent.OpenBrowserBookmarks)
            }
        )
        ClickableSettingItem(
            title = stringResource(R.string.read_record),
            symbol = Symbols.History,
            onClick = {
                onNavigate(PrefClickEvent.OpenReadRecord)
            }
        )
        ClickableSettingItem(
            title = stringResource(R.string.download_setting),
            symbol = Symbols.Download,
            onClick = {
                onNavigate(PrefClickEvent.OpenBrowserDownloads)
            }
        )
        // SPEC-205: 原阅读列表「添加本地」迁此，更名文件管理。
        ClickableSettingItem(
            title = stringResource(R.string.file_manage),
            symbol = Symbols.FolderOpen,
            onClick = {
                onNavigate(PrefClickEvent.OpenLocalImport)
            }
        )
        ClickableSettingItem(
            title = stringResource(R.string.software_update),
            symbol = Symbols.Update,
            onClick = { onNavigate(PrefClickEvent.OpenUpdate) }
        )
        ClickableSettingItem(
            title = stringResource(R.string.about),
            symbol = Symbols.Info,
            onClick = {
                onNavigate(PrefClickEvent.OpenAbout)
            }
        )
    }
}


@Composable
fun WebServiceSettingBlock(
    uiState: MyUiState,
    onToggleWebService: () -> Unit,
    onNavigate: (PrefClickEvent) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SwitchSettingItem(
            title = stringResource(R.string.web_service),
            description = if (uiState.isWebServiceRun) {
                uiState.webServiceAddress
            } else {
                stringResource(R.string.web_service_desc)
            },
            symbol = Symbols.Web,
            checked = uiState.isWebServiceRun,
            onCheckedChange = { onToggleWebService() }
        )

        AnimatedVisibility(
            visible = uiState.isWebServiceRun,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                SmallPlainButton(
                    onClick = {
                        onNavigate(PrefClickEvent.CopyUrl(uiState.webServiceAddress))
                    },
                    icon = Symbols.ContentCopy,
                    text = stringResource(R.string.copy_url)
                )

                Spacer(modifier = Modifier.width(12.dp))

                SmallPlainButton(
                    onClick = {
                        onNavigate(PrefClickEvent.OpenUrl(uiState.webServiceAddress))
                    },
                    icon = Symbols.OpenInBrowser,
                    text = stringResource(R.string.open_in_browser)
                )
            }
        }
    }
}
