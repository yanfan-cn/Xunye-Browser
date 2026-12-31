package io.legado.app

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.github.liuyueyi.quick.transfer.constants.TransType
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.jeremyliao.liveeventbus.LiveEventBus
import com.jeremyliao.liveeventbus.logger.DefaultLogger
import com.script.rhino.ReadOnlyJavaObject
import com.script.rhino.RhinoScriptEngine
import com.script.rhino.RhinoWrapFactory
import io.legado.app.constant.AppConst.channelIdDownload
import io.legado.app.constant.AppConst.channelIdReadAloud
import io.legado.app.constant.AppConst.channelIdWeb
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.HttpTTS
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.rule.BookInfoRule
import io.legado.app.data.entities.rule.ContentRule
import io.legado.app.data.entities.rule.ExploreRule
import io.legado.app.data.entities.rule.SearchRule
import io.legado.app.di.appDatabaseModule
import io.legado.app.di.appModule
import io.legado.app.domain.gateway.AppLocaleGateway
import io.legado.app.domain.gateway.AppShellSettingsGateway
import io.legado.app.domain.gateway.BackupSettingsGateway
import io.legado.app.domain.gateway.OtherSettingsGateway
import io.legado.app.domain.gateway.ReadSettingsGateway
import io.legado.app.domain.gateway.ReadStyleGateway
import io.legado.app.domain.gateway.ThemeSettingsGateway
import io.legado.app.browser.engine.BrowserClearDataHelper
import io.legado.app.browser.engine.BrowserDownloadPaths
import io.legado.app.browser.engine.BrowserDrawMode
import io.legado.app.browser.engine.BrowserReaderPrefs
import io.legado.app.browser.engine.XunyeBromiumBootstrap
import io.legado.app.browser.engine.StorageCacheAutoTrim
import io.legado.app.help.AppFreezeMonitor
import android.util.Log
import io.legado.app.help.AppWebDav
import io.legado.app.help.CrashHandler
import io.legado.app.help.DefaultData
import io.legado.app.help.DispatchersMonitor
import io.legado.app.help.LifecycleHelp
import io.legado.app.help.RuleBigDataHelp
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfigStore
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ThemeConfigStore
import io.legado.app.help.config.ThemeConfigStore.applyDayNightInit
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.Cronet
import io.legado.app.help.http.ObsoleteUrlFactory
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.rhino.NativeBaseSource
import io.legado.app.help.source.SourceHelp
import io.legado.app.help.storage.Backup
import io.legado.app.lib.theme.primaryColor
import io.legado.app.model.BookCover
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.LogUtils
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isDebuggable
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext.startKoin
import splitties.init.appCtx
import splitties.systemservices.notificationManager
import java.io.File
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.logging.Level

class App : Application(), SingletonImageLoader.Factory {

    private val themeGateway get() = get<ThemeSettingsGateway>()
    private val otherGateway get() = get<OtherSettingsGateway>()
    private val backupGateway get() = get<BackupSettingsGateway>()
    private val readGateway get() = get<ReadSettingsGateway>()

    private var isReaderRenderer = false

    override fun attachBaseContext(base: Context?) {
        if (android.os.Build.VERSION.SDK_INT >= 28 &&
            Application.getProcessName() == base?.packageName + ":reader_pages"
        ) {
            super.attachBaseContext(base)
            isReaderRenderer = true
            io.legado.app.browser.reader.WebReaderRenderService.directoryReady = runCatching {
                android.webkit.WebView.setDataDirectorySuffix("reader_pages")
            }.isSuccess
            return
        }
        // SPEC-020: unlock RecordingCanvas.drawWebViewFunctor before any class init touches it.
        BrowserDrawMode.applyEarlyExemptions()
        super.attachBaseContext(base)
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return get()
    }

    override fun onCreate() {
        if (isReaderRenderer) {
            super.onCreate()
            return
        }
        // 首行初始化设置快照层：同步预加载 DataStore（触发 SP 迁移），
        // 之后所有 getPref* 门面读取均为纯内存查找，须先于一切主题/配置读取
        AppConfigStore.init(this)
        // Xunye SPEC-007 / SPEC-056: floating bar default; chrome surface by API.
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("shell_floating_default_v1", false)) {
                AppConfigStore.putBoolean(PreferKey.useFloatingBottomBar, true)
                AppConfigStore.putBoolean(PreferKey.useFloatingBottomBarLiquidGlass, true)
                ntp.edit().putBoolean("shell_floating_default_v1", true).apply()
            }
            if (!ntp.getBoolean("chrome_surface_style_v1", false)) {
                val style = io.legado.app.ui.theme.ChromeSurfaceStylePolicy.defaultStyle().storageValue
                AppConfigStore.putString(PreferKey.chromeSurfaceStyle, style)
                AppConfigStore.putString(
                    PreferKey.topBarButtonStyle,
                    io.legado.app.ui.theme.ChromeSurfaceStylePolicy
                        .effectiveTopBarButtonStyle(style),
                )
                ntp.edit().putBoolean("chrome_surface_style_v1", true).apply()
            }
            // SPEC-061: drop translucent; resync defaults for installs that still store it.
            if (!ntp.getBoolean("chrome_surface_style_v2", false)) {
                val stored = AppConfigStore.getString(PreferKey.chromeSurfaceStyle)
                val resolved =
                    io.legado.app.ui.theme.ChromeSurfaceStylePolicy.resolve(stored).storageValue
                if (stored != resolved) {
                    AppConfigStore.putString(PreferKey.chromeSurfaceStyle, resolved)
                }
                AppConfigStore.putString(
                    PreferKey.topBarButtonStyle,
                    io.legado.app.ui.theme.ChromeSurfaceStylePolicy
                        .effectiveTopBarButtonStyle(resolved),
                )
                ntp.edit().putBoolean("chrome_surface_style_v2", true).apply()
            }
            // SPEC-063: hide RSS tab by default (user can re-enable in main nav settings).
            if (!ntp.getBoolean("hide_rss_default_v1", false)) {
                AppConfigStore.putBoolean(PreferKey.showRss, false)
                ntp.edit().putBoolean("hide_rss_default_v1", true).apply()
            }
            // SPEC-113: 胶囊不自动收缩；浏览器进阅读不自动开翻译（含已装机）。
            if (!ntp.getBoolean("read_aloud_fav_defaults_spec113_v1", false)) {
                AppConfigStore.putBoolean(PreferKey.capsuleAutoCollapse, false)
                BrowserReaderPrefs(this).autoTranslateOnOpen = false
                ntp.edit().putBoolean("read_aloud_fav_defaults_spec113_v1", true).apply()
            }
            // SPEC-117: NTP 快捷书签强制换成新默认（百度/B站/热榜/IT之家/澎湃）。
            if (!ntp.getBoolean("ntp_shortcuts_spec117_v1", false)) {
                io.legado.app.browser.engine.BrowserShortcutStore(this).migrateDefaultsIfNeeded()
                ntp.edit().putBoolean("ntp_shortcuts_spec117_v1", true).apply()
            }
            // SPEC-119: 阅读顶/底栏图标容器默认色调；底栏圆角 24dp。
            if (!ntp.getBoolean("read_ui_defaults_spec119_v1", false)) {
                AppConfigStore.putInt(PreferKey.readMenuIconStyle, 1)
                AppConfigStore.putInt(PreferKey.readMenuBottomCornerRadius, 24)
                ntp.edit().putBoolean("read_ui_defaults_spec119_v1", true).apply()
            }
            // SPEC-208: 默认平板/横屏双页（含已装用户一次迁移）。
            if (!ntp.getBoolean("read_double_page_spec208_v1", false)) {
                AppConfigStore.putString(PreferKey.doublePageHorizontal, "3")
                ntp.edit().putBoolean("read_double_page_spec208_v1", true).apply()
            }
            // SPEC-216: 滚动动画专用点击区默认（上无/中菜单/下无）。
            if (!ntp.getBoolean("read_click_scroll_spec216_v1", false)) {
                AppConfigStore.putInt(PreferKey.clickActionScrollTL, -1)
                AppConfigStore.putInt(PreferKey.clickActionScrollTC, -1)
                AppConfigStore.putInt(PreferKey.clickActionScrollTR, -1)
                AppConfigStore.putInt(PreferKey.clickActionScrollML, 0)
                AppConfigStore.putInt(PreferKey.clickActionScrollMC, 0)
                AppConfigStore.putInt(PreferKey.clickActionScrollMR, 0)
                AppConfigStore.putInt(PreferKey.clickActionScrollBL, -1)
                AppConfigStore.putInt(PreferKey.clickActionScrollBC, -1)
                AppConfigStore.putInt(PreferKey.clickActionScrollBR, -1)
                ntp.edit().putBoolean("read_click_scroll_spec216_v1", true).apply()
            }
            // SPEC-112: 阅读/朗读默认强制覆盖（含已装机用户）。
            if (!ntp.getBoolean("read_ui_defaults_spec112_v1", false)) {
                AppConfigStore.putString(PreferKey.titleBarMode, "2")
                AppConfigStore.putBoolean(PreferKey.readMenuIconShowText, true)
                AppConfigStore.putInt(PreferKey.readMenuIconItemsPerRow, 5)
                AppConfigStore.putInt(PreferKey.readMenuIconRowCount, 2)
                AppConfigStore.putBoolean(PreferKey.readMenuTopBarTitleCapsule, true)
                AppConfigStore.putBoolean(PreferKey.volumeKeyPageOnPlay, false)
                AppConfigStore.putInt(
                    PreferKey.readAloudPlayerBgMode,
                    io.legado.app.constant.ReadAloudBgMode.FlowingLight,
                )
                val legacySpeed = AppConfigStore.getInt(PreferKey.ttsSpeechRate) ?: 5
                AppConfigStore.putInt(
                    PreferKey.ttsSpeechRate,
                    io.legado.app.help.readaloud.ReadAloudSpeechRate.migrateFromLegacy(legacySpeed),
                )
                val defaultButtons = io.legado.app.ui.book.read.DefaultEnabledBottomBarButtonIds
                    .map { io.legado.app.ui.book.read.ReadBookButtonConfigItem(it, true) } +
                    io.legado.app.ui.book.read.ReadBookButtonIds
                        .filter { it !in io.legado.app.ui.book.read.DefaultEnabledBottomBarButtonIds }
                        .map { io.legado.app.ui.book.read.ReadBookButtonConfigItem(it, false) }
                getSharedPreferences(
                    io.legado.app.ui.book.read.ReadButtonConfigDelegate.TOOL_BUTTON_PREFS,
                    MODE_PRIVATE,
                ).edit().putString(
                    io.legado.app.ui.book.read.ReadButtonConfigDelegate.TOOL_BUTTON_KEY,
                    io.legado.app.ui.book.read.ReadButtonConfigDelegate.encodeButtonConfig(defaultButtons),
                ).apply()
                ntp.edit().putBoolean("read_ui_defaults_spec112_v1", true).apply()
            }
        }
        // Xunye: cold-start Aloha before any UI that might touch WebView.
        // SPEC-230: 内核缓存自动控制须在内核启动前执行，避免运行中删缓存目录。
        runCatching { StorageCacheAutoTrim.trimIfNeededAtStartup(this) }
            .onFailure { Log.w("StorageCacheAutoTrim", "startup trim failed: ${it.message}") }
        try {
            XunyeBromiumBootstrap.initializeAll(this, R.array.config_key_system_uuid_map)
            BrowserDrawMode.init(this)
            Log.i("XunyeKernel", "Aloha init OK; plat=${XunyeBromiumBootstrap.platSupportSource}")
        } catch (t: Throwable) {
            Log.e("XunyeKernel", "Aloha init FAILED", t)
        }
        // SPEC-064: ensure Download/XunYeBrowser exists on cold start.
        runCatching { BrowserDownloadPaths.ensureRoot(this) }
        // SPEC-082: clear selected browsing data when app backgrounds (if enabled).
        runCatching { BrowserClearDataHelper.installClearOnExit(this) }
        // SPEC-122: restore open tabs when preference is ON (default).
        runCatching { io.legado.app.browser.engine.BrowserTabManager.init(this) }
        // 一次性迁移：把旧版语言偏好写入 AppCompat per-app locales，之后交由
        // autoStoreLocales 持久化。不能每次启动都执行——API 33+ 上会覆盖用户在
        // 系统设置里选择的应用语言，API <33 上此时 AppCompat 存储尚未加载、
        // getApplicationLocales() 恒为空，isEmpty 守卫会形同虚设
        val legacyLanguage = if (!LocalConfig.appLocaleMigrated) {
            LocalConfig.appLocaleMigrated = true
            AppConfigStore.getString(PreferKey.language) ?: "auto"
        } else null
        startKoin {
            androidContext(this@App)
            modules(appDatabaseModule, appModule)
        }
        @Suppress("DEPRECATION")
        AppConfig.initialize(
            shellGateway = get(),
            themeGateway = get(),
            bookshelfGateway = get(),
            otherGateway = get(),
            backupGateway = get(),
            cacheGateway = get(),
            coverGateway = get(),
            readGateway = get(),
            aloudGateway = get(),
            importBookGateway = get(),
            exportGateway = get(),
        )
        ReadBookConfig.initialize(
            configStore = get(),
            readSettingsGateway = get(),
        )
        // SPEC-112: 强制关闭页眉（全部样式 + 共享排版）。
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("read_ui_header_off_spec112_v1", false)) {
                get<ReadStyleGateway>().applyHeaderHiddenDefault()
                ntp.edit().putBoolean("read_ui_header_off_spec112_v1", true).apply()
            }
        }
        // SPEC-202: 页眉强制关闭再执行一次——SPEC-112 的覆盖只跑一次，之后样式被
        // 调整/导入会让页眉回来（真机截图：页眉章节名以约 4sp 渲染）。
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("read_ui_header_off_spec202_v1", false)) {
                get<ReadStyleGateway>().applyHeaderHiddenDefault()
                ntp.edit().putBoolean("read_ui_header_off_spec202_v1", true).apply()
            }
        }
        // SPEC-203: 正文章节标题一律隐藏（含已装用户）；异常 titleSize(<8) 纠正为 20。
        // 净读临时书在分页路径 forceShow，不受此迁移影响。
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("read_ui_title_off_spec203_v1", false)) {
                get<ReadStyleGateway>().applyTitleHiddenDefault()
                ntp.edit().putBoolean("read_ui_title_off_spec203_v1", true).apply()
            }
        }
        // SPEC-117: 阅读列表默认打开「已读」，并确保该系统分组可见。
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("read_list_default_read_spec117_v1", false)) {
                AppConfigStore.putLong(
                    PreferKey.saveTabPosition,
                    io.legado.app.data.entities.BookGroup.IdReadFinished,
                )
                runCatching {
                    io.legado.app.data.appDb.bookGroupDao
                        .enableGroup(io.legado.app.data.entities.BookGroup.IdReadFinished)
                }
                ntp.edit().putBoolean("read_list_default_read_spec117_v1", true).apply()
            }
        }
        // SPEC-205: 分组管理「本地」默认开启；不改默认 Tab。
        run {
            val ntp = getSharedPreferences("browsesth_ntp_prefs", MODE_PRIVATE)
            if (!ntp.getBoolean("read_list_local_group_on_spec205_v1", false)) {
                runCatching {
                    io.legado.app.data.appDb.bookGroupDao
                        .enableGroup(io.legado.app.data.entities.BookGroup.IdLocal)
                }
                ntp.edit().putBoolean("read_list_local_group_on_spec205_v1", true).apply()
            }
        }
        if (legacyLanguage != null) {
            get<AppLocaleGateway>().migrateLegacyLanguage(legacyLanguage)
        }
        applyDayNightInit(this)
        if (getPrefString("app_theme", "0") == "12") {
            if (themeGateway.currentSettings.customMode == "accent")
                setTheme(R.style.ThemeOverlay_WhiteBackground)

            val colorImagePath = getPrefString(PreferKey.colorImage)
            if (!colorImagePath.isNullOrBlank()) {
                val file = File(colorImagePath)
                if (file.exists()) {
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                    if (bitmap != null) {
                        val colorAccuracy = true
                        val targetWidth = if (colorAccuracy) (bitmap.width / 4).coerceAtMost(256) else 16
                        val targetHeight = if (colorAccuracy) (bitmap.height / 4).coerceAtMost(256) else 16
                        val scaledBitmap = bitmap.scale(targetWidth, targetHeight, false)

                        val options = DynamicColorsOptions.Builder()
                            .setContentBasedSource(scaledBitmap)
                            .build()

                        DynamicColors.applyToActivitiesIfAvailable(this, options)
                        bitmap.recycle()
                    }
                }
            }else{
                DynamicColors.applyToActivitiesIfAvailable(
                    this,
                    DynamicColorsOptions.Builder()
                        .setContentBasedSource(this.primaryColor)
                        .build()
                )
            }
        }
        super.onCreate()
        CrashHandler(this)
        // Aloha ThreadUtils may lack Cronet's setThreadAssertsDisabledForTesting — skip.
        registerActivityLifecycleCallbacks(LifecycleHelp)
        // SPEC-188: leave-to-stop for webpage / native video (听音频例外).
        io.legado.app.browser.engine.BrowserMediaSessionHooks.onWebContextLeft = {
            io.legado.app.ui.browser.video.BrowserVideoLeaveGuard.stopExceptAudioListen(this@App)
        }
        // SPEC-188: app fully backgrounded → same guard (LifecycleHelp tracks started
        // activities; lifecycle-process is not on the classpath).
        Coroutine.async {
            LifecycleHelp.appVisible.collect { visible ->
                if (!visible) {
                    io.legado.app.ui.browser.video.BrowserVideoLeaveGuard
                        .stopExceptAudioListen(this@App)
                }
            }
        }
        // Rhino 的全局 ContextFactory 必须在任何线程执行 Context.enter() 之前安装：
        // 它只在 RhinoScriptEngine 的 object init 里通过 ContextFactory.initGlobal 生效，
        // 而 Context.enter() 取的就是这个全局工厂。原先 initRhino() 排在下面那个
        // Coroutine.async 的末尾，冷启动早期执行的脚本（书源登录/换源/解析）可能先拿到
        // 普通 Context，强转 RhinoContext 会直接崩溃并把该线程永久污染。
        // 这里改为在 onCreate 中同步执行；RhinoWrapFactory 注册同理要早于任何脚本执行。
        initRhino()
        Coroutine.async {
            get<BackupSettingsGateway>().settings
                .map {
                    listOf(it.webDavUrl, it.webDavDir, it.webDavAccount, it.webDavPassword)
                }
                .distinctUntilChanged()
                .collect { AppWebDav.upConfig() }
        }
        // themeMode 是日夜的唯一来源，除外观设置外（阅读页快捷按钮、主题包、恢复备份）
        // 也会直接写网关。AppCompat 的夜间模式统一跟随网关，否则资源配置不变，
        // WebView、旧 View 界面拿到的仍是切换前的深浅色。
        Coroutine.async {
            get<AppShellSettingsGateway>().settings
                .map { it.themeMode }
                .distinctUntilChanged()
                .collect {
                    withContext(Main) { ThemeConfigStore.initNightMode() }
                }
        }
        Coroutine.async {
            LogUtils.init(this@App)
            LogUtils.d("App", "onCreate")
            LogUtils.logDeviceInfo()
            //预下载Cronet so
            Cronet.preDownload()
            createNotificationChannels()
            LiveEventBus.config()
                .lifecycleObserverAlwaysActive(true)
                .autoClear(false)
                .enableLogger(BuildConfig.DEBUG || otherGateway.currentSettings.recordLog)
                .setLogger(EventLogger())
            DefaultData.upVersion()
            AppFreezeMonitor.init(this@App)
            DispatchersMonitor.init()
            URL.setURLStreamHandlerFactory(ObsoleteUrlFactory(okHttpClient))
            launch { installGmsTlsProvider(appCtx) }
            //初始化封面
            BookCover.toString()
            //清除过期数据
            appDb.cacheDao.clearDeadline(System.currentTimeMillis())
            if (getPrefBoolean(PreferKey.autoClearExpired, true)) {
                val clearTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
                appDb.searchBookDao.clearExpired(clearTime)
            }
            RuleBigDataHelp.clearInvalid()
            BookHelp.clearInvalidCache()
            Backup.clearCache()
            get<ReadStyleGateway>().clearUnusedBackgrounds()
            ThemeConfigStore.clearBg()
            //初始化简繁转换引擎
            when (readGateway.currentSettings.chineseConverterType) {
                1 -> {
                    ChineseUtils.fixT2sDict()
                    ChineseUtils.preLoad(true, TransType.TRADITIONAL_TO_SIMPLE)
                }

                2 -> ChineseUtils.preLoad(true, TransType.SIMPLE_TO_TRADITIONAL)
            }
            //调整排序序号
            SourceHelp.adjustSortNumber()
            //同步阅读记录
            if (backupGateway.currentSettings.syncBookProgress) {
                AppWebDav.upConfig()
                AppWebDav.downloadAllBookProgress()
            }
        }
    }

    /**
     * 尝试在安装了GMS的设备上(GMS或者MicroG)使用GMS内置的Conscrypt
     * 作为首选JCE提供程序，而使Okhttp在低版本Android上
     * 能够启用TLSv1.3
     * https://f-droid.org/zh_Hans/2020/05/29/android-updates-and-tls-connections.html
     * https://developer.android.google.cn/reference/javax/net/ssl/SSLSocket
     *
     * @param context
     * @return
     */
    private fun installGmsTlsProvider(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return
        }
        try {
            val gmsPackageName = "com.google.android.gms"
            val appInfo = packageManager.getApplicationInfo(gmsPackageName, 0)
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                return
            }
            val gms = context.createPackageContext(
                gmsPackageName,
                CONTEXT_INCLUDE_CODE or CONTEXT_IGNORE_SECURITY
            )
            gms.classLoader
                .loadClass("com.google.android.gms.common.security.ProviderInstallerImpl")
                .getMethod("insertProvider", Context::class.java)
                .invoke(null, gms)
        } catch (e: java.lang.Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 创建通知ID
     */
    private fun createNotificationChannels() {
        val downloadChannel = NotificationChannel(
            channelIdDownload,
            getString(R.string.action_download),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val readAloudChannel = NotificationChannel(
            channelIdReadAloud,
            getString(R.string.read_aloud),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val webChannel = NotificationChannel(
            channelIdWeb,
            getString(R.string.web_service),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        //向notification manager 提交channel
        notificationManager.createNotificationChannels(
            listOf(
                downloadChannel,
                readAloudChannel,
                webChannel
            )
        )
    }

    private fun initRhino() {
        @Suppress("UNUSED_EXPRESSION")
        RhinoScriptEngine
        RhinoWrapFactory.register(RssSource::class.java, NativeBaseSource.factory)
        RhinoWrapFactory.register(HttpTTS::class.java, NativeBaseSource.factory)
        RhinoWrapFactory.register(BookChapter::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(Book.ReadConfig::class.java, ReadOnlyJavaObject.factory)
    }

    class EventLogger : DefaultLogger() {

        override fun log(level: Level, msg: String) {
            super.log(level, msg)
            LogUtils.d(TAG, msg)
        }

        override fun log(level: Level, msg: String, th: Throwable?) {
            super.log(level, msg, th)
            LogUtils.d(TAG, "$msg\n${th?.stackTraceToString()}")
        }

        companion object {
            private const val TAG = "[LiveEventBus]"
        }
    }

    companion object {
        init {
            if (BuildConfig.DEBUG) {
                System.setProperty("kotlinx.coroutines.debug", "on")
            }
        }
    }

}
