package io.legado.app.ui.config.browserConfig

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.browser.engine.BrowserChromePrefs
import io.legado.app.browser.engine.BrowserFormFactor
import io.legado.app.browser.engine.BrowserNtpPrefs
import io.legado.app.browser.engine.BrowserReaderPrefs
import io.legado.app.browser.engine.BrowserShieldPrefs
import io.legado.app.browser.engine.BrowserUa
import io.legado.app.ui.browser.BrowserTheme
import io.legado.app.ui.browser.selectorToWebDark
import io.legado.app.ui.browser.webDarkToSelector
import io.legado.app.ui.config.themeConfig.ThemeModeSelector
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.SwitchSettingItem
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserConfigScreen(
    onBackClick: () -> Unit,
    onOpenClearBrowsingData: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenPickBlock: () -> Unit = {},
) {
    BrowserTheme {
        BrowserConfigBody(
            onBackClick = onBackClick,
            onOpenClearBrowsingData = onOpenClearBrowsingData,
            onOpenPrivacy = onOpenPrivacy,
            onOpenPickBlock = onOpenPickBlock,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserConfigBody(
    onBackClick: () -> Unit,
    onOpenClearBrowsingData: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPickBlock: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { BrowserShieldPrefs(context) }
    val chromePrefs = remember { BrowserChromePrefs(context) }
    val ntpPrefs = remember { BrowserNtpPrefs(context) }
    val isTablet = remember { BrowserFormFactor.isTablet(context) }
    var adBlock by remember { mutableStateOf(prefs.adBlockEnabled) }
    var blockPopups by remember { mutableStateOf(prefs.blockPopups) }
    var blockExternal by remember { mutableStateOf(prefs.blockExternalApps) }
    var autoHideTop by remember { mutableStateOf(chromePrefs.autoHideTopBar) }
    var webDarkMode by remember { mutableStateOf(chromePrefs.webContentDarkMode) }
    var uaMode by remember { mutableStateOf(chromePrefs.uaModeOrDefault(isTablet)) }
    val pickRuleCount = remember { prefs.listedHosts().sumOf { prefs.rulesForHost(it).size } }

    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()

    AppScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            GlassMediumFlexibleTopAppBar(
                title = stringResource(R.string.browser),
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    TopBarNavigationButton(onClick = onBackClick)
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = adaptiveContentPadding(
                top = paddingValues.calculateTopPadding(),
                bottom = 120.dp,
            ),
        ) {
            item {
                // SPEC-059: 网页背景三档 = Force Dark；壳色跟 App 外观
                // SPEC-203: 「每日自动更换壁纸」仅保留主页自定义菜单入口，设置页不再放。
                SplicedColumnGroup(title = stringResource(R.string.x_settings_webpage_background)) {
                    ThemeModeSelector(
                        selectedMode = webDarkToSelector(webDarkMode),
                        onModeSelected = { value ->
                            webDarkMode = selectorToWebDark(value)
                            chromePrefs.webContentDarkMode = webDarkMode
                        },
                    )
                }
            }
            item {
                SplicedColumnGroup(title = stringResource(R.string.x_settings_browse_section)) {
                    ClickableSettingItem(
                        title = stringResource(R.string.x_settings_browser_ua),
                        description = stringResource(
                            R.string.x_settings_browser_ua_summary,
                            stringResource(uaMode.labelRes),
                        ),
                        onClick = {
                            uaMode = when (uaMode) {
                                BrowserUa.Mode.Mobile -> BrowserUa.Mode.Desktop
                                BrowserUa.Mode.Desktop -> BrowserUa.Mode.Mobile
                            }
                            chromePrefs.uaMode = uaMode
                        },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_hide_browser_bar_on_scroll),
                        // SPEC-310: 删除小字说明，只保留标题与开关。
                        checked = autoHideTop,
                        onCheckedChange = {
                            autoHideTop = it
                            chromePrefs.autoHideTopBar = it
                        },
                    )
                    if (!isTablet) {
                        var enabled by remember { mutableStateOf(chromePrefs.toolboxHome) }
                        SwitchSettingItem(
                            title = stringResource(R.string.x_toolbox_home),
                            checked = enabled,
                            onCheckedChange = {
                                enabled = it
                                chromePrefs.toolboxHome = it
                            },
                        )
                    }
                    // SPEC-122/296: restore open tabs on launch (default OFF now).
                    var restoreSession by remember {
                        mutableStateOf(chromePrefs.restoreSessionOnLaunch)
                    }
                    var continuePrompt by remember {
                        mutableStateOf(chromePrefs.continueBrowsingPrompt)
                    }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_restore_last_page),
                        // SPEC-310: 删除小字说明。
                        checked = restoreSession,
                        onCheckedChange = {
                            restoreSession = it
                            chromePrefs.restoreSessionOnLaunch = it
                            // Mutually exclusive: enabling restore turns the prompt off.
                            continuePrompt = chromePrefs.continueBrowsingPrompt
                            // SPEC-302: 标签列表始终保留，不再因关闭该开关而清空。
                            if (!it) {
                                io.legado.app.browser.engine.BrowserTabWebStateStore
                                    .clear(context)
                            }
                        },
                    )
                    // SPEC-309: 平板不显示「继续浏览」卡片，也不提供该设置项。
                    if (!isTablet) {
                        SwitchSettingItem(
                            title = stringResource(R.string.x_settings_continue_last_page),
                            // SPEC-310: 删除小字说明。
                            checked = continuePrompt,
                            onCheckedChange = {
                                continuePrompt = it
                                chromePrefs.continueBrowsingPrompt = it
                                // Mutually exclusive: enabling the prompt turns restore off.
                                restoreSession = chromePrefs.restoreSessionOnLaunch
                                // SPEC-302: 不在此清空标签列表，只丢弃页面快照。
                                if (it) {
                                    io.legado.app.browser.engine.BrowserTabWebStateStore
                                        .clear(context)
                                }
                            },
                        )
                    }
                    // SPEC-132: prompt to open sniffed streams in native player.
                    var videoPlayerPrompt by remember {
                        mutableStateOf(chromePrefs.videoPlayerPromptEnabled)
                    }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_video_player_prompt),
                        // SPEC-310: 删除小字说明。
                        checked = videoPlayerPrompt,
                        onCheckedChange = {
                            videoPlayerPrompt = it
                            chromePrefs.videoPlayerPromptEnabled = it
                        },
                    )
                    // SPEC-224: 默认悬浮球；关则先胶囊再收球。
                    var videoFloatingBall by remember {
                        mutableStateOf(chromePrefs.videoFloatingBallPreferred)
                    }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_video_floating_ball),
                        checked = videoFloatingBall,
                        onCheckedChange = {
                            videoFloatingBall = it
                            chromePrefs.videoFloatingBallPreferred = it
                        },
                    )
                    var onlineSuggestions by remember { mutableStateOf(ntpPrefs.onlineSuggestions) }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_online_suggestions),
                        checked = onlineSuggestions,
                        onCheckedChange = {
                            onlineSuggestions = it
                            ntpPrefs.onlineSuggestions = it
                        },
                    )
                    // SPEC-177: phone fullscreen search empty-state recent queries.
                    var showSearchHistory by remember {
                        mutableStateOf(ntpPrefs.showSearchHistory)
                    }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_show_search_history),
                        // SPEC-310: 说明改为「搜索栏显示最近5条记录」。
                        description = stringResource(R.string.x_settings_show_search_history_desc),
                        checked = showSearchHistory,
                        onCheckedChange = {
                            showSearchHistory = it
                            ntpPrefs.showSearchHistory = it
                        },
                    )
                }
            }
            item {
                SplicedColumnGroup(title = stringResource(R.string.x_settings_reader_mode)) {
                    val readerPrefs = remember { BrowserReaderPrefs(context) }
                    var trigger by remember { mutableStateOf(readerPrefs.triggerMode) }
                    var autoTranslate by remember { mutableStateOf(readerPrefs.autoTranslateOnOpen) }
                    ClickableSettingItem(
                        title = stringResource(R.string.x_settings_enter_reader_mode),
                        description = stringResource(
                            R.string.x_settings_reader_mode_summary,
                            stringResource(trigger.labelRes),
                        ),
                        onClick = {
                            trigger = when (trigger) {
                                BrowserReaderPrefs.TriggerMode.Manual ->
                                    BrowserReaderPrefs.TriggerMode.AutoDetect
                                BrowserReaderPrefs.TriggerMode.AutoDetect ->
                                    BrowserReaderPrefs.TriggerMode.SiteAuto
                                BrowserReaderPrefs.TriggerMode.SiteAuto ->
                                    BrowserReaderPrefs.TriggerMode.Manual
                            }
                            readerPrefs.triggerMode = trigger
                        },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_reader_auto_translate),
                        description = stringResource(R.string.x_settings_reader_auto_translate_desc),
                        checked = autoTranslate,
                        onCheckedChange = {
                            autoTranslate = it
                            readerPrefs.autoTranslateOnOpen = it
                        },
                    )
                    // SPEC-217/220: 「极致净化」default on; line filter always on.
                    var strongExtract by remember {
                        mutableStateOf(readerPrefs.strongContentExtract)
                    }
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_extreme_cleanup),
                        description = stringResource(R.string.x_settings_extreme_cleanup_desc),
                        checked = strongExtract,
                        onCheckedChange = {
                            strongExtract = it
                            readerPrefs.strongContentExtract = it
                        },
                    )
                }
            }
            item {
                // SPEC-120: dedicated privacy page (not inline switches).
                SplicedColumnGroup(title = stringResource(R.string.x_browser_privacy_title)) {
                    ClickableSettingItem(
                        title = stringResource(R.string.x_browser_privacy_title),
                        description = stringResource(R.string.x_settings_cookie_security_desc),
                        onClick = onOpenPrivacy,
                    )
                    ClickableSettingItem(
                        title = stringResource(R.string.x_browser_privacy_clear_data),
                        description = stringResource(R.string.x_browser_privacy_clear_data_desc),
                        onClick = onOpenClearBrowsingData,
                    )
                }
            }
            item {
                SplicedColumnGroup(title = stringResource(R.string.x_settings_shield)) {
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_ad_block),
                        description = stringResource(R.string.x_settings_ad_block_desc),
                        checked = adBlock,
                        onCheckedChange = {
                            adBlock = it
                            prefs.adBlockEnabled = it
                        },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_block_popups),
                        description = stringResource(R.string.x_settings_block_popups_desc),
                        checked = blockPopups,
                        onCheckedChange = {
                            blockPopups = it
                            prefs.blockPopups = it
                        },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_block_external_apps),
                        description = stringResource(R.string.x_settings_block_external_apps_desc),
                        checked = blockExternal,
                        onCheckedChange = {
                            blockExternal = it
                            prefs.blockExternalApps = it
                        },
                    )
                }
            }
            item {
                // SPEC-134: dedicated pick-block rules page.
                SplicedColumnGroup(title = stringResource(R.string.x_settings_pick_block)) {
                    ClickableSettingItem(
                        title = stringResource(R.string.x_settings_pick_block),
                        description = if (pickRuleCount > 0) {
                            stringResource(R.string.x_settings_pick_block_count, pickRuleCount)
                        } else {
                            stringResource(R.string.x_settings_pick_block_desc)
                        },
                        onClick = onOpenPickBlock,
                    )
                }
            }
        }
    }
}

