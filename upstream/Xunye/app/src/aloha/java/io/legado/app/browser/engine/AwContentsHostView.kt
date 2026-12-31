package io.legado.app.browser.engine

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.Log
import android.view.ActionMode
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import org.chromium.android_webview.AwContents
import org.chromium.android_webview.AwContentsClient
import org.chromium.android_webview.AwSettings
import org.chromium.base.Callback
import org.chromium.content_public.browser.SelectionPopupController
/**
 * Hosts Aloha [AwContents] in place of android.webkit.WebView.
 *
 * SPEC-011/020: prefer hardware DrawFn; failure → SOFTWARE for this process only
 * (no sticky prefs; SPEC-009 blank-page rollback path).
 * SPEC-073: forward window insets; align touch/draw scroll path with Chromium host.
 * SPEC-218: track floating text ActionMode; clear on tap / page scroll (tablet stuck selection).
 */
class AwContentsHostView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private var awContents: AwContents? = null
    private var awSettings: AwSettings? = null
    private val internalAccessDelegate = InternalAccessAdapter()

    // SPEC-123 diag: last logged sizes to throttle logs.
    private var diagLastMeasuredW = -1
    private var diagLastMeasuredH = -1
    private var diagLastCanvasW = -1
    private var diagLastCanvasH = -1
    private var diagLastInsets = ""

    /** SPEC-218: Chromium floating text-selection ActionMode (copy/share bar). */
    private var activeActionMode: ActionMode? = null
    /** SPEC-280 R2: coalesce drag targets to one JS call per frame. */
    private var pendingScrollFraction: Float? = null
    private var scrollFractionScheduled = false
    private val selectionGestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                // Let Chromium receive the short tap before ending any visible selection.
                if (activeActionMode != null) post { clearTextSelectionIfActive() }
                return false
            }
        },
    )

    init {
        applyLayerForDrawMode()
        overScrollMode = OVER_SCROLL_ALWAYS
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private fun applyLayerForDrawMode() {
        if (BrowserDrawMode.preferHardware()) {
            setLayerType(LAYER_TYPE_HARDWARE, null)
        } else {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }
    }

    fun attach(client: AwContentsClient, incognito: Boolean = false): AwContents {
        // SPEC-124 diag: stage timing inside composition-frame attach.
        val t0 = android.os.SystemClock.uptimeMillis()
        destroyContents()
        applyLayerForDrawMode()
        BrowserIncognitoRuntime.activateCookieJar(incognito)
        val browserContext = BrowserIncognitoRuntime.browserContext(incognito)
        val settings = AwSettings(
            context,
            /* isAccessFromFileUrlsGrantedByDefault= */ false,
            /* supportsLegacyQuirks= */ false,
            /* allowEmptyDocumentPersistence= */ false,
            /* allowGeolocationOnInsecureOrigins= */ true,
            /* doNotUpdateSelectionOnMutatingSelectionRange= */ false,
        )
        settings.javaScriptEnabled = true
        // SPEC-299: 无痕也必须允许网页本地存储，否则澎湃等站点启动即抛异常。
        // 真实隔离由 [BrowserIncognitoStorageJs] 在文档起始把 localStorage 换成内存实现，
        // 常规页面仍读写默认配置的真实存储。
        settings.domStorageEnabled = true
        // Wide viewport ON, overview OFF: overview mode often squashes mobile chrome.
        settings.setUseWideViewPort(true)
        settings.setLoadWithOverviewMode(false)
        settings.setMediaPlaybackRequiresUserGesture(true)
        // SPEC-180: system WebView glue auto-calls AwSettings.setFullscreenSupported(true)
        // when setWebChromeClient(non-null) is invoked; direct AwContents wiring never does.
        // Without it document.fullscreenEnabled=false and the page's fullscreen button stays grey.
        runCatching { settings.setFullscreenSupported(true) }
            .onFailure { Log.w(TAG, "setFullscreenSupported: ${it.message}") }
        // SPEC-093: disable built-in Aw hyperlink menu; we show Compose sheet instead.
        runCatching {
            settings.setHyperlinkContextMenuItems(0)
        }.onFailure { Log.w(TAG, "setHyperlinkContextMenuItems: ${it.message}") }
        // SPEC-018/029: phone/desktop UA + Client Hints aligned to 150.0.7871.46.
        val ua = BrowserUa.resolve(context)
        val chromePrefs = BrowserChromePrefs(context)
        val uaMobile = chromePrefs.uaModeOrDefault(
            BrowserFormFactor.isTablet(context),
        ) == BrowserUa.Mode.Mobile
        runCatching {
            settings.setUserAgentString(ua)
        }
        runCatching {
            settings.setUserAgentIsMobile(uaMobile)
        }
        runCatching {
            settings.setUserAgentMetadataFromMap(BrowserUaHints.clientHintMap(uaMobile))
        }.onFailure { Log.w(TAG, "UA metadata: ${it.message}") }
        // SPEC-120: privacy + force zoom from prefs.
        BrowserPrivacyControls.applyCookieManagers(context)
        BrowserPrivacyControls.applyToSettings(context, settings)
        BrowserPrivacyControls.applyForceZoom(context, settings)
        // SPEC-013: keep images on for SERP thumbnails / faster perceived load.
        // SPEC-153: direct calls — by-name reflection broke under R8 (methods
        // renamed/removed in release, NoSuchMethodException swallowed silently).
        runCatching { settings.setImagesEnabled(true) }
            .onFailure { Log.w(TAG, "setImagesEnabled: ${it.message}") }
        runCatching { settings.setLoadsImagesAutomatically(true) }
            .onFailure { Log.w(TAG, "setLoadsImagesAutomatically: ${it.message}") }
        runCatching {
            // WebSettings.LOAD_DEFAULT = -1
            settings.cacheMode = -1
        }.onFailure { Log.w(TAG, "setCacheMode: ${it.message}") }
        // SPEC-043/259: Chromium Force Dark / algorithmic darkening (Edge-like).
        applyWebContentDarkMode(
            settings,
            chromePrefs.webContentDarkMode,
            BrowserChromePrefs.isSystemNightMode(context),
        )
        // SPEC-107: Chrome/Edge-style accessibility text zoom for webpage fonts only.
        runCatching {
            settings.textZoom = chromePrefs.textZoomPercent
        }.onFailure { Log.w(TAG, "setTextZoom: ${it.message}") }
        // SPEC-066: allow local file / content loads for saved pages.
        // SPEC-153: direct calls (see setImagesEnabled note).
        runCatching { settings.setAllowFileAccess(true) }
            .onFailure { Log.w(TAG, "setAllowFileAccess: ${it.message}") }
        runCatching { settings.setAllowContentAccess(true) }
            .onFailure { Log.w(TAG, "setAllowContentAccess: ${it.message}") }

        val drawFnAccess = BrowserDrawMode.createDrawFnAccess(this)
        val tA = android.os.SystemClock.uptimeMillis()
        val contents = AwContents(
            browserContext,
            this,
            context,
            internalAccessDelegate,
            drawFnAccess,
            client,
            settings,
        )
        awContents = contents
        awSettings = settings
        if (incognito) {
            // SPEC-299: 文档起始注入内存版 localStorage，保证无痕不落盘、常规不受影响。
            runCatching {
                contents.addDocumentStartJavaScript(
                    BrowserIncognitoStorageJs.SCRIPT,
                    arrayOf("*"),
                )
            }.onFailure {
                settings.domStorageEnabled = false
                Log.w(TAG, "Incognito storage unavailable")
            }
        }
        val mode = if (BrowserDrawMode.preferHardware()) "hardware DrawFn" else "software"
        Log.i(TAG, "AwContents attached (incognito=$incognito, $mode)")
        Log.i(
            TAG,
            "diag124 attach total=${android.os.SystemClock.uptimeMillis() - t0}ms " +
                "(settings=${tA - t0}ms, ctor+wire=${android.os.SystemClock.uptimeMillis() - tA}ms)",
        )
        // SPEC-123 diag: geometry at attach time.
        Log.i(
            TAG,
            "diag123 attach: densityDpi=${resources.displayMetrics.densityDpi} " +
                "view=${width}x${height} attachedToWindow=$isAttachedToWindow " +
                "parent=${parent?.javaClass?.simpleName}",
        )
        if (isAttachedToWindow) {
            contents.viewMethods.onAttachedToWindow()
            requestApplyInsets()
        }
        return contents
    }

    fun contentsOrNull(): AwContents? = awContents

    /** SPEC-066: turn off Force Dark before loading offline HTML snapshots. */
    fun applyForceDarkOff() {
        val settings = awSettings ?: return
        applyWebContentDarkMode(settings, BrowserChromePrefs.WEB_DARK_OFF)
    }

    /** SPEC-107/259: apply webpage Force Dark to the live session (settings + toolbox). */
    fun applyWebContentDarkMode(mode: String) {
        val settings = awSettings ?: return
        Companion.applyWebContentDarkMode(
            settings,
            mode,
            BrowserChromePrefs.isSystemNightMode(context),
        )
    }

    /** SPEC-107: Chrome/Edge accessibility-equivalent webpage text zoom. */
    fun applyTextZoom(percent: Int) {
        val settings = awSettings ?: return
        val zoom = percent.coerceIn(
            BrowserChromePrefs.TEXT_ZOOM_MIN,
            BrowserChromePrefs.TEXT_ZOOM_MAX,
        )
        runCatching {
            settings.textZoom = zoom
        }.onFailure { Log.w(TAG, "applyTextZoom: ${it.message}") }
    }

    /** SPEC-120: re-apply force-zoom prefs to live session. */
    fun applyForcePageZoom(enabled: Boolean) {
        val settings = awSettings ?: return
        BrowserChromePrefs(context).forcePageZoom = enabled
        BrowserPrivacyControls.applyForceZoom(context, settings)
        if (enabled) {
            evaluateJavaScript(BrowserPrivacyControls.forceZoomViewportScript(true), null)
        }
    }

    /** SPEC-120: re-apply privacy prefs to live session. */
    fun applyPrivacySettings() {
        val settings = awSettings ?: return
        BrowserPrivacyControls.applyCookieManagers(context)
        BrowserPrivacyControls.applyToSettings(context, settings)
    }

    /** SPEC-267: Chromium requires Chrome_UIThread; never call from Default/IO. */
    private fun runOnChromeUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            post(block)
        }
    }

    fun loadUrl(url: String) {
        // SPEC-242: 浏览导航不再按站抬桌面 UA；播放端见 BrowserVideoMedia.playbackUserAgent。
        runOnChromeUi {
            pendingScrollFraction = null
            awContents?.loadUrl(url) ?: Log.w(TAG, "loadUrl before attach")
        }
    }

    fun loadDataWithBaseURL(
        baseUrl: String,
        data: String,
        mimeType: String,
        encoding: String,
        historyUrl: String?,
    ) {
        runOnChromeUi {
            pendingScrollFraction = null
            awContents?.loadDataWithBaseURL(baseUrl, data, mimeType, encoding, historyUrl)
        }
    }

    fun evaluateJavaScript(script: String, callback: BrowserJsCallback?) {
        // SPEC-267 hotfix: gesture switch crash — evaluateJavaScript from DefaultDispatch
        // → FATAL Must be called on Chrome_UIThread (see gesture_crash.txt).
        runOnChromeUi {
            runCatching {
                awContents?.evaluateJavaScript(
                    script,
                    callback?.let { c -> Callback<String> { value -> c.onResult(value) } },
                ) ?: callback?.onResult(null)
            }.onFailure {
                Log.w(TAG, "evaluateJavaScript: ${it.message}")
                callback?.onResult(null)
            }
        }
    }

    /** SPEC-064: save current page as MHTML (.mht), Chrome/Edge offline style. */
    fun saveWebArchive(
        basename: String,
        autoname: Boolean,
        callback: BrowserJsCallback?,
    ) {
        awContents?.saveWebArchive(
            basename,
            autoname,
            callback?.let { c -> Callback<String> { value -> c.onResult(value) } },
        ) ?: callback?.onResult(null)
    }

    fun canGoBack(): Boolean = awContents?.canGoBack() == true
    fun canGoForward(): Boolean = awContents?.canGoForward() == true

    /**
     * SPEC-127: drop in-page back stack after an explicit NTP/omnibox navigation so
     * system back returns to the browser home feed instead of the previous article.
     */
    fun clearHistory() {
        runCatching { awContents?.clearHistory() }
            .onFailure { Log.w(TAG, "clearHistory: ${it.message}") }
    }

    /** SPEC-073: mark history nav so session can skip layout-affecting injects / restore scroll. */
    fun goBack() {
        BrowserScrollMemory.markHistoryNavigation()
        awContents?.goBack()
    }

    fun goForward() {
        BrowserScrollMemory.markHistoryNavigation()
        awContents?.goForward()
    }

    /** SPEC-163: jump [steps] entries in the tab navigation stack (negative = back). */
    fun goBackOrForward(steps: Int) {
        if (steps == 0) return
        BrowserScrollMemory.markHistoryNavigation()
        awContents?.goBackOrForward(steps)
    }

    /** SPEC-163: long-press back/forward menus. */
    fun navigationHistoryItems(direction: BrowserNavHistory.Direction): List<BrowserNavHistory.Item> {
        val history = runCatching { awContents?.navigationHistory }.getOrNull()
            ?: return emptyList()
        val entries = buildList {
            for (i in 0 until history.entryCount) {
                val entry = history.getEntryAtIndex(i) ?: continue
                val url = entry.url?.getValidSpecOrEmpty()
                    ?.ifEmpty { entry.virtualUrl?.getValidSpecOrEmpty().orEmpty() }
                    .orEmpty()
                add(
                    BrowserNavHistory.Entry(
                        title = entry.title.orEmpty(),
                        url = url,
                        isInitial = entry.isInitialEntry,
                    ),
                )
            }
        }
        return BrowserNavHistory.slice(
            entries = entries,
            currentIndex = history.currentEntryIndex,
            direction = direction,
        )
    }

    fun reload() { awContents?.reload() }

    /** SPEC-163: long-press refresh → top of page, no reload. */
    fun scrollToTop() {
        evaluateJavaScript(io.legado.app.browser.reader.WebChapterExpandJs.SCROLL_TOP, null)
    }

    /** SPEC-119: apply UA live, then caller should [reload]. */
    fun applyUserAgent(mode: BrowserUa.Mode) {
        val settings = awSettings ?: return
        val mobile = mode == BrowserUa.Mode.Mobile
        runCatching { settings.setUserAgentString(BrowserUa.stringFor(mode)) }
        runCatching { settings.setUserAgentIsMobile(mobile) }
        runCatching {
            settings.setUserAgentMetadataFromMap(BrowserUaHints.clientHintMap(mobile))
        }.onFailure { Log.w(TAG, "applyUserAgent metadata: ${it.message}") }
    }

    /**
     * SPEC-121: find-in-page via TreeWalker + mark highlights (window.find unreliable).
     * Callback receives JSON `{n,i}` or legacy digit string.
     */
    fun findInPage(query: String, findNext: Boolean, forward: Boolean, callback: BrowserJsCallback?) {
        evaluateJavaScript(
            BrowserFindInPageScript.build(query, findNext = findNext, forward = forward),
            callback,
        )
    }

    /** SPEC-073/279: restore document scroll after history navigation. */
    fun restoreScrollY(scrollY: Int) {
        if (scrollY <= 0) return
        evaluateJavaScript(BrowserScrollBridge.restoreScript(scrollY), null)
    }

    /**
     * SPEC-280 R2: fast-scroll handle drag (0f..1f).
     * Keep only the latest target and issue at most one JS call per frame.
     */
    fun scrollToFraction(fraction: Float) {
        val target = fraction.coerceIn(0f, 1f)
        if (Looper.myLooper() != Looper.getMainLooper()) {
            post { scrollToFraction(target) }
            return
        }
        pendingScrollFraction = target
        if (scrollFractionScheduled) return
        scrollFractionScheduled = true
        postOnAnimation {
            scrollFractionScheduled = false
            val pending = pendingScrollFraction ?: return@postOnAnimation
            pendingScrollFraction = null
            evaluateJavaScript(BrowserScrollBridge.scrollToFractionScript(pending), null)
        }
    }

    fun onHostResume() {
        runOnChromeUi { awContents?.onResume() }
        // SPEC-282: reattached/parked hosts must ask for a fresh frame; otherwise a
        // page that finished before attach can stay visually blank until a reload.
        post { postInvalidateOnAnimation() }
    }

    fun onHostPause() {
        runOnChromeUi { awContents?.onPause() }
    }

    /**
     * SPEC-301: 页面已完成且 DOM 有内容，却一帧都没画上屏时，PixelCopy 拿到的是
     * 一块整色、接近纯黑的表面。这里只回答「这一帧是不是没画」，不解释页面内容。
     */
    fun sampleUniformAsync(onDone: (Boolean) -> Unit) {
        capturePreviewAsync(64) { bmp ->
            if (bmp == null) {
                onDone(false)
                return@capturePreviewAsync
            }
            val unpainted = runCatching { looksUnpainted(bmp) }.getOrDefault(false)
            runCatching { bmp.recycle() }
            onDone(unpainted)
        }
    }

    /**
     * 整块同色**且**接近纯黑才算没画。只判“同色”会把大面积纯色的正常页面
     * （纯白开屏、全屏黑底播放器）误判成卡死；卡住的表面实测是黑的。
     */
    private fun looksUnpainted(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return false
        var min = 255
        var max = 0
        var sum = 0L
        var count = 0L
        val row = IntArray(w)
        var y = 0
        while (y < h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (p in row) {
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r < min) min = r
                if (r > max) max = r
                if (g < min) min = g
                if (g > max) max = g
                if (b < min) min = b
                if (b > max) max = b
                if (max - min > 2) return false
                sum += (r + g + b) / 3
                count++
            }
            y++
        }
        if (count == 0L) return false
        return sum / count <= 12L
    }

    /**
     * SPEC-300/301: 页面已完成却一直不绘制时，轻量踢一次渲染。
     * 关键是复刻“切后台再回前台”的窗口可见性变化：只做 onPause/onResume 不会触发重新合成。
     */
    fun kickFrameLight() {
        val contents = awContents ?: return
        runCatching { contents.viewMethods.onWindowVisibilityChanged(View.INVISIBLE) }
        runCatching { contents.onPause() }
        post {
            runCatching { contents.viewMethods.onWindowVisibilityChanged(View.VISIBLE) }
            runCatching { contents.onResume() }
            runCatching { postInvalidateOnAnimation() }
        }
    }

    /**
     * SPEC-300/301: 轻量恢复无效后，重建渲染表面。
     * 调用方需先把本 View 从父容器摘下再挂回，这里负责通知 AwContents 的窗口/可见性变化。
     */
    fun kickFrameHeavy() {
        val contents = awContents ?: return
        runCatching { contents.viewMethods.onWindowVisibilityChanged(View.INVISIBLE) }
        runCatching { contents.onPause() }
        post {
            runCatching { contents.viewMethods.onAttachedToWindow() }
            runCatching { contents.viewMethods.onWindowVisibilityChanged(View.VISIBLE) }
            runCatching { contents.onResume() }
            requestLayout()
            invalidate()
        }
    }

    /** SPEC-267: current document URL after restoreState / navigation. */
    fun currentUrl(): String? {
        val gurl = runCatching { awContents?.url }.getOrNull() ?: return null
        return gurl.getValidSpecOrEmpty().takeIf { it.isNotBlank() }
    }

    /** SPEC-267: persist back/forward list across process death. */
    fun saveNavigationState(): Bundle? {
        val bundle = Bundle()
        val ok = runCatching { awContents?.saveState(bundle) == true }.getOrDefault(false)
        return bundle.takeIf { ok && !it.isEmpty }
    }

    fun restoreNavigationState(state: Bundle): Boolean =
        runCatching { awContents?.restoreState(state) == true }.getOrDefault(false)

    /**
     * SPEC-053: downscaled still of the current page for the tab grid.
     * Software canvas only — never used as liquid-glass backdrop.
     *
     * SPEC-124: sync full-res software raster (draw() on a 1080p ARGB_8888
     * canvas) blocked the main thread 500ms+ at every tab switch/back exit,
     * killing the NavDisplay transition and causing the perceived 1–2s delay.
     * Primary path is now async PixelCopy (render-thread copy, main thread
     * returns immediately); the software fallback is low-res only (1/9 of
     * the pixels, tens of ms) and used solely when PixelCopy is unavailable
     * or fails.
     */
    fun capturePreviewAsync(maxWidthPx: Int = 360, onDone: (Bitmap?) -> Unit) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) {
            onDone(null)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isAttachedToWindow) {
            val window = resolveHostWindow()
            if (window != null) {
                val requested = runCatching {
                    // PixelCopy scales into the destination. Avoid a full-screen allocation and UI-thread rescale.
                    val targetWidth = maxWidthPx.coerceIn(1, w)
                    val targetHeight = (h.toLong() * targetWidth / w).toInt().coerceAtLeast(1)
                    val full = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val loc = IntArray(2)
                    getLocationInWindow(loc)
                    val srcRect = Rect(loc[0], loc[1], loc[0] + w, loc[1] + h)
                    PixelCopy.request(
                        window,
                        srcRect,
                        full,
                        PixelCopy.OnPixelCopyFinishedListener { result ->
                            if (result == PixelCopy.SUCCESS) {
                                onDone(full)
                            } else {
                                full.recycle()
                                Log.i("Diag124", "thumb pixelcopy result=$result -> lowres fallback")
                                onDone(capturePreviewLowRes(maxWidthPx))
                            }
                        },
                        Handler(Looper.getMainLooper()),
                    )
                }
                if (requested.isSuccess) {
                    return
                }
                Log.i("Diag124", "thumb pixelcopy request threw: ${requested.exceptionOrNull()}")
            } else {
                Log.i("Diag124", "thumb pixelcopy unavailable (no host window) -> lowres fallback")
            }
        }
        Log.i("Diag124", "thumb sync lowres fallback ${w}x${h} max=$maxWidthPx")
        onDone(capturePreviewLowRes(maxWidthPx))
    }

    /** SPEC-124: unwrap ContextWrapper chain to the hosting Activity's Window. */
    private fun resolveHostWindow(): Window? {
        var ctx: Context? = context
        while (ctx != null) {
            if (ctx is Activity) return ctx.window
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return null
    }

    /** SPEC-124: never full-res sync raster; draw scaled so pixels ≈ 1/9. */
    private fun capturePreviewLowRes(maxWidthPx: Int): Bitmap? {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val bw = maxWidthPx.coerceAtMost(w)
            val bh = (h.toFloat() / w * bw).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(bw.toFloat() / w, bh.toFloat() / h)
            draw(canvas)
            bmp
        }.getOrNull()
    }

    /**
     * SPEC-221: pause rendering/timers before destroy to cut races when the user
     * rapidly taps/swipes while the host is being torn down (偶发闪退加固).
     */
    fun clearHttpCache() {
        checkNotNull(awContents).clearCache(true)
    }

    fun destroyContents() {
        val contents = awContents ?: return
        runCatching { contents.onPause() }
        runCatching { contents.destroy() }
        awContents = null
        awSettings = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        awContents?.viewMethods?.onAttachedToWindow()
        requestApplyInsets()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        clearTextSelection()
        // A queued frame callback may never run after detach; clear the gate so
        // the handle still works after the host is re-attached.
        pendingScrollFraction = null
        scrollFractionScheduled = false
        awContents?.viewMethods?.onDetachedFromWindow()
        super.onDetachedFromWindow()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        awContents?.viewMethods?.onConfigurationChanged(newConfig)
        // SPEC-259: re-resolve「跟随系统」when system night flips.
        val prefs = BrowserChromePrefs(context)
        if (prefs.webContentDarkMode == BrowserChromePrefs.WEB_DARK_AUTO) {
            applyWebContentDarkMode(BrowserChromePrefs.WEB_DARK_AUTO)
        }
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        awContents?.viewMethods?.onFocusChanged(focused, direction, previouslyFocusedRect)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        return awContents?.viewMethods?.onCreateInputConnection(outAttrs)
            ?: super.onCreateInputConnection(outAttrs)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        return awContents?.viewMethods?.onKeyUp(keyCode, event) == true || super.onKeyUp(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return awContents?.viewMethods?.dispatchKeyEvent(event) == true || super.dispatchKeyEvent(event)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        awContents?.viewMethods?.onMeasure(widthMeasureSpec, heightMeasureSpec)
        // SPEC-123 diag
        if (measuredWidth != diagLastMeasuredW || measuredHeight != diagLastMeasuredH) {
            Log.i(
                TAG,
                "diag123 onMeasure: $measuredWidth x $measuredHeight " +
                    "(specW=${View.MeasureSpec.toString(widthMeasureSpec)} " +
                    "specH=${View.MeasureSpec.toString(heightMeasureSpec)})",
            )
            diagLastMeasuredW = measuredWidth
            diagLastMeasuredH = measuredHeight
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // SPEC-123 diag
        Log.i(TAG, "diag123 onSizeChanged: $w x $h (old $oldw x $oldh)")
        awContents?.viewMethods?.onSizeChanged(w, h, oldw, oldh)
    }

    override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
        awContents?.viewMethods?.onContainerViewOverScrolled(scrollX, scrollY, clampedX, clampedY)
            ?: super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        awContents?.viewMethods?.onContainerViewScrollChanged(l, t, oldl, oldt)
    }

    override fun computeScroll() {
        awContents?.viewMethods?.computeScroll() ?: super.computeScroll()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        awContents?.viewMethods?.onVisibilityChanged(changedView, visibility)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        awContents?.viewMethods?.onWindowVisibilityChanged(visibility)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        // SPEC-073: Chromium host must receive system insets (visual viewport / sticky bars).
        // SPEC-123 diag: log insets once per change.
        runCatching {
            val key = insets.toString()
            if (key != diagLastInsets) {
                Log.i(TAG, "diag123 insets: $key")
                diagLastInsets = key
            }
        }
        val aw = awContents
        return if (aw != null) {
            aw.onApplyWindowInsets(insets)
        } else {
            super.onApplyWindowInsets(insets)
        }
    }

    /**
     * SPEC-218: finish floating selection ActionMode and drop DOM ranges.
     * Safe to call when no selection is active.
     */
    fun clearTextSelection() {
        val mode = activeActionMode
        activeActionMode = null
        runCatching { mode?.finish() }
        runOnChromeUi { selectionController()?.clearSelection() }
        evaluateJavaScript(CLEAR_SELECTION_JS, null)
    }

    private fun selectionController(): SelectionPopupController? =
        awContents?.webContents?.let(SelectionPopupController::fromWebContentsNoCreate)

    fun clearTextSelectionIfActive() {
        if (activeActionMode != null || selectionController()?.hasSelection() == true) {
            clearTextSelection()
        }
    }

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? {
        val mode = super.startActionMode(wrapActionModeCallback(callback))
        if (mode != null) activeActionMode = mode
        return mode
    }

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        val mode = super.startActionMode(wrapActionModeCallback(callback), type)
        if (mode != null) activeActionMode = mode
        return mode
    }

    override fun startActionModeForChild(
        originalView: View?,
        callback: ActionMode.Callback?,
    ): ActionMode? {
        val mode = super.startActionModeForChild(originalView, wrapActionModeCallback(callback))
        if (mode != null) activeActionMode = mode
        return mode
    }

    override fun startActionModeForChild(
        originalView: View?,
        callback: ActionMode.Callback?,
        type: Int,
    ): ActionMode? {
        val mode = super.startActionModeForChild(
            originalView,
            wrapActionModeCallback(callback),
            type,
        )
        if (mode != null) activeActionMode = mode
        return mode
    }

    private fun wrapActionModeCallback(original: ActionMode.Callback?): ActionMode.Callback? {
        if (original == null) return null
        return object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean =
                original.onCreateActionMode(mode, menu)

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean =
                original.onPrepareActionMode(mode, menu)

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean =
                original.onActionItemClicked(mode, item)

            override fun onDestroyActionMode(mode: ActionMode) {
                if (activeActionMode === mode) activeActionMode = null
                original.onDestroyActionMode(mode)
            }

            override fun onGetContentRect(mode: ActionMode, view: View?, outRect: Rect) {
                if (original is ActionMode.Callback2) {
                    original.onGetContentRect(mode, view, outRect)
                } else {
                    super.onGetContentRect(mode, view, outRect)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Keep vertical/horizontal scrolls inside AwContents; do not let HorizontalPager steal them.
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // An invisible selection must not consume the next browser touch.
                if (activeActionMode == null) clearTextSelectionIfActive()
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE ->
                parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                parent?.requestDisallowInterceptTouchEvent(false)
        }
        // SPEC-218: tap-up clears stuck floating selection (before/alongside Chromium).
        selectionGestureDetector.onTouchEvent(event)
        // SPEC-073: match AwTestContainerView — super first, then AwContents.
        super.onTouchEvent(event)
        val handled = awContents?.viewMethods?.onTouchEvent(event) == true
        if (event.actionMasked == MotionEvent.ACTION_CANCEL && activeActionMode == null) {
            clearTextSelectionIfActive()
        }
        return handled
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        super.onGenericMotionEvent(event)
        return awContents?.viewMethods?.onGenericMotionEvent(event) == true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        super.onHoverEvent(event)
        return awContents?.viewMethods?.onHoverEvent(event) == true
    }

    override fun onDraw(canvas: Canvas) {
        // SPEC-123 diag: log draw canvas size once per change (software path surface).
        if (canvas.width != diagLastCanvasW || canvas.height != diagLastCanvasH) {
            Log.i(TAG, "diag123 onDraw canvas: ${canvas.width} x ${canvas.height} (view $width x $height)")
            diagLastCanvasW = canvas.width
            diagLastCanvasH = canvas.height
        }
        awContents?.viewMethods?.onDraw(canvas)
        super.onDraw(canvas)
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider? {
        return awContents?.viewMethods?.accessibilityNodeProvider
            ?: super.getAccessibilityNodeProvider()
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        return awContents?.viewMethods?.performAccessibilityAction(action, arguments) == true ||
            super.performAccessibilityAction(action, arguments)
    }

    private fun hostScrollTo(scrollX: Int, scrollY: Int) {
        scrollTo(scrollX, scrollY)
    }

    private fun hostOverScrollBy(
        deltaX: Int,
        deltaY: Int,
        scrollX: Int,
        scrollY: Int,
        scrollRangeX: Int,
        scrollRangeY: Int,
        maxOverScrollX: Int,
        maxOverScrollY: Int,
        isTouchEvent: Boolean,
    ) {
        overScrollBy(
            deltaX, deltaY, scrollX, scrollY,
            scrollRangeX, scrollRangeY, maxOverScrollX, maxOverScrollY, isTouchEvent,
        )
    }

    private inner class InternalAccessAdapter : AwContents.InternalAccessDelegate {
        override fun super_onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
            super@AwContentsHostView.onKeyUp(keyCode, event)

        override fun super_dispatchKeyEvent(event: KeyEvent): Boolean =
            super@AwContentsHostView.dispatchKeyEvent(event)

        override fun super_onGenericMotionEvent(event: MotionEvent): Boolean =
            super@AwContentsHostView.onGenericMotionEvent(event)

        override fun super_onConfigurationChanged(newConfig: Configuration) {
            super@AwContentsHostView.onConfigurationChanged(newConfig)
        }

        override fun super_scrollTo(scrollX: Int, scrollY: Int) {
            hostScrollTo(scrollX, scrollY)
        }

        override fun overScrollBy(
            deltaX: Int,
            deltaY: Int,
            scrollX: Int,
            scrollY: Int,
            scrollRangeX: Int,
            scrollRangeY: Int,
            maxOverScrollX: Int,
            maxOverScrollY: Int,
            isTouchEvent: Boolean,
        ) {
            hostOverScrollBy(
                deltaX, deltaY, scrollX, scrollY,
                scrollRangeX, scrollRangeY, maxOverScrollX, maxOverScrollY, isTouchEvent,
            )
        }

        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            // SPEC-218: page scroll should dismiss stuck text selection (tap-scroll path).
            if (l != oldl || t != oldt) {
                clearTextSelectionIfActive()
            }
            super@AwContentsHostView.onScrollChanged(l, t, oldl, oldt)
        }

        override fun setMeasuredDimension(measuredWidth: Int, measuredHeight: Int) {
            super@AwContentsHostView.setMeasuredDimension(measuredWidth, measuredHeight)
        }

        override fun super_getScrollBarStyle(): Int =
            super@AwContentsHostView.getScrollBarStyle()

        override fun super_startActivityForResult(intent: Intent, requestCode: Int) {}
    }

    companion object {
        private const val TAG = "XunyeAwHost"

        /** SPEC-218: drop DOM selection ranges when finishing ActionMode (no input blur). */
        const val CLEAR_SELECTION_JS =
            "(function(){try{if(window.__browsesthClearContextPress)window.__browsesthClearContextPress();" +
                "var s=window.getSelection();if(s&&s.rangeCount)s.removeAllRanges();}" +
                "catch(e){}})();"

        /**
         * SPEC-043: map pref → AwSettings Force Dark.
         * Constants match Chromium AwSettings: OFF=0, AUTO=1, ON=2;
         * behavior PREFER_MEDIA_QUERY_OVER_FORCE_DARK=2.
         * SPEC-153: direct calls — by-name reflection broke under R8 (release
         * renamed/stripped the members, NoSuchMethodException was swallowed and
         * the 网页背景 toggle silently did nothing).
         * SPEC-259: AUTO resolves via [nightMode] to ON/OFF (Chromium AUTO was a no-op
         * for many light sites when parent View force-dark was unset).
         */
        fun applyWebContentDarkMode(
            settings: AwSettings,
            mode: String,
            nightMode: Boolean = false,
        ) {
            val resolved = BrowserChromePrefs.resolveWebContentDarkMode(mode, nightMode)
            val forceMode = when (resolved) {
                BrowserChromePrefs.WEB_DARK_ON -> 2
                else -> 0
            }
            runCatching { settings.setForceDarkMode(forceMode) }
                .onFailure { Log.w(TAG, "setForceDarkMode: ${it.message}") }
            if (forceMode != 0) {
                runCatching { settings.setForceDarkBehavior(2) }
                    .onFailure { Log.w(TAG, "setForceDarkBehavior: ${it.message}") }
                runCatching { settings.setAlgorithmicDarkeningAllowed(true) }
                    .onFailure { Log.w(TAG, "setAlgorithmicDarkeningAllowed: ${it.message}") }
            } else {
                runCatching { settings.setAlgorithmicDarkeningAllowed(false) }
                    .onFailure { Log.w(TAG, "setAlgorithmicDarkeningAllowed(false): ${it.message}") }
            }
        }
    }
}
