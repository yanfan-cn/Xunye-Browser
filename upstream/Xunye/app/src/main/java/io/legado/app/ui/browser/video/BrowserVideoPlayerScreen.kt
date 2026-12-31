package io.legado.app.ui.browser.video

import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.devbrackets.android.exomedia.core.state.PlaybackState
import com.devbrackets.android.exomedia.core.state.PlaybackStateListener
import com.devbrackets.android.exomedia.core.renderer.RendererType
import com.devbrackets.android.exomedia.listener.OnBufferUpdateListener
import com.devbrackets.android.exomedia.listener.OnErrorListener
import com.devbrackets.android.exomedia.listener.OnPreparedListener
import com.devbrackets.android.exomedia.ui.widget.VideoView
import androidx.compose.runtime.key
import io.legado.app.browser.engine.BrowserDlnaCast
import io.legado.app.browser.engine.BrowserDownloadHelper
import io.legado.app.browser.engine.BrowserUa
import io.legado.app.browser.engine.BrowserVideoMedia
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.browser.engine.BrowseStore
import io.legado.app.browser.engine.BrowserDownloadRepository
import io.legado.app.browser.engine.BrowserDownloadStatus
import io.legado.app.browser.engine.BrowserVideoOffer
import io.legado.app.browser.engine.BrowserVideoOfferBus
import io.legado.app.ui.main.MainIntent
import io.legado.app.ui.main.MainRouteConst
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.progressIndicator.AppCircularProgressIndicator
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** SPEC-136/137: Expressive player chrome + gestures. */
@Composable
fun BrowserVideoPlayerScreen(
    offer: BrowserVideoOffer,
    inPipMode: Boolean = false,
    playlistEnabled: Boolean = true,
    onClose: () -> Unit,
    onPrepared: () -> Unit = {},
    onVideoViewReady: (VideoView) -> Unit,
    onBackgroundService: (playing: Boolean, title: String) -> Unit,
    onPlayingChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as BrowserVideoPlayerActivity
    val scope = rememberCoroutineScope()
    var showControls by remember { mutableStateOf(true) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var baseSpeed by remember { mutableFloatStateOf(1.0f) }
    var currentSpeed by remember { mutableFloatStateOf(1.0f) }
    var longPressing by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    // SPEC-143: keep showing the scrub target until ExoPlayer's seek lands
    // (playhead within 900ms of target), else the thumb flashes back to the
    // pre-seek position for a few frames.
    var pendingSeekMs by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var dlnaDialog by remember { mutableStateOf(false) }
    var dlnaLoading by remember { mutableStateOf(false) }
    var dlnaDevices by remember { mutableStateOf<List<BrowserDlnaCast.Device>>(emptyList()) }
    // SPEC-143: multi-video — sniffed list for the page + currently loaded entry.
    var playlistMenu by remember { mutableStateOf(false) }
    val allOffers by BrowserVideoOfferBus.offers.collectAsState()
    // SPEC-283: only the current page's videos; external launches have no playlist.
    val playlist = remember(allOffers, offer.pageUrl, playlistEnabled) {
        if (!playlistEnabled || offer.pageUrl.isBlank()) {
            emptyList()
        } else {
            allOffers.filter { BrowserVideoOfferBus.belongsToPage(it, offer.pageUrl) }
        }
    }
    var currentOffer by remember { mutableStateOf(offer) }
    // SPEC-319: 播放列表时长（探测得到后缓存）+ 用户是否手动选过片。
    val probedDurations = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    var userPickedVideo by remember(offer.pageUrl) { mutableStateOf(false) }
    LaunchedEffect(playlist) {
        playlist.take(12).forEach { entry ->
            if (probedDurations.containsKey(entry.url)) return@forEach
            // SPEC-321: 页面 JS 已写入的时长直接用。
            VideoDurationProbe.cached(entry.url)?.let {
                probedDurations[entry.url] = it
                return@forEach
            }
            val ms = VideoDurationProbe.probe(entry.url, entry.headers) ?: return@forEach
            if (ms > 0L) probedDurations[entry.url] = ms
        }
    }
    // SPEC-145 R2/R3: 更多菜单 + 分辨率档位。
    var moreMenu by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }
    var qualities by remember { mutableStateOf<List<VideoQualityOption>>(emptyList()) }
    var selectedQualityHeight by remember { mutableStateOf<Int?>(null) }
    // SPEC-147 R8/R9: 视频实际宽高（onPrepared 后提取），画中画/截图按此比例。
    var videoSize by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var videoRotation by remember { mutableIntStateOf(0) }
    // SPEC-283: encoded (pre-rotation) size used as PixelCopy destination.
    var videoCaptureSize by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }
    var windowBrightness by remember {
        mutableFloatStateOf(
            activity.window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f,
        )
    }
    // SPEC-166: recreate the player after the surface callback is dropped.
    var playerEpoch by remember { mutableIntStateOf(0) }
    /** SPEC-224: 当前 UA 失败后改桌面 UA 重建播放器（每条 offer 只重试一次）。 */
    var desktopUaRetry by remember(currentOffer.url) { mutableStateOf(false) }
    var pendingResumeMs by remember { mutableLongStateOf(0L) }
    var pendingAutoStart by remember { mutableStateOf(true) }
    // SPEC-241: center loading until prepared / while re-buffering.
    var mediaLoading by remember(currentOffer.url, playerEpoch, desktopUaRetry) {
        mutableStateOf(true)
    }
    var bufferPercent by remember(currentOffer.url, playerEpoch, desktopUaRetry) {
        mutableIntStateOf(0)
    }
    var bitrateEstimateBps by remember(currentOffer.url, playerEpoch, desktopUaRetry) {
        mutableLongStateOf(0L)
    }
    var activeDownloadId by remember { mutableStateOf<String?>(null) }
    val downloads by BrowserDownloadRepository.get(context).items.collectAsState()
    val activeDownload = downloads.firstOrNull { it.id == activeDownloadId }

    // SPEC-319: 同页多个视频时默认播放最长的；用户手动选片后不再自动切换。
    LaunchedEffect(durationMs, probedDurations.size) {
        if (userPickedVideo || playlist.size < 2 || durationMs <= 0L) return@LaunchedEffect
        val best = playlist.maxByOrNull { probedDurations[it.url] ?: 0L } ?: return@LaunchedEffect
        val bestMs = probedDurations[best.url] ?: return@LaunchedEffect
        if (best.url != currentOffer.url && bestMs > durationMs + 2_000L && positionMs < 8_000L) {
            playing = false
            positionMs = 0L
            durationMs = 0L
            pendingSeekMs = Long.MIN_VALUE
            pendingResumeMs = 0L
            pendingAutoStart = true
            errorText = null
            qualities = emptyList()
            selectedQualityHeight = null
            currentOffer = best
        }
    }

    fun applySpeed(speed: Float, vv: VideoView?) {
        val s = speed.coerceIn(0.5f, 3.0f)
        vv?.setPlaybackSpeed(s)
        currentSpeed = s
    }

    /** SPEC-143: show all long-press speed steps so the slide gesture is discoverable. */
    fun speedHint(current: Float): String =
        BrowserVideoSpeed.GESTURE_STEPS.joinToString("　") { s ->
            if (s == current) "【${BrowserVideoSpeed.label(s)}】" else BrowserVideoSpeed.label(s)
        }

    fun seekBy(deltaMs: Long) {
        val vv = videoViewRef ?: return
        val cur = vv.currentPosition
        val dur = vv.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        vv.seekTo((cur + deltaMs).coerceIn(0L, dur))
    }

    /** SPEC-145 R3: prepared 后从 ExoPlayer 视频轨提取可用分辨率档位。
     * SPEC-147 R8/R9: 同时提取最高档视频宽高，回传 Activity（画中画比例）。
     * SPEC-152: 按旋转度数换算显示宽高（竖拍视频编码 1920×1080+90°，显示为 1080×1920）；
     * 拿不到视频轨尺寸时清空 videoSize（截图不做比例裁剪，宁可有黑边不裁错）。 */
    fun refreshQualities(vv: VideoView?) {
        if (vv == null) return
        var bestW = 0
        var bestH = 0
        var bestRotation = 0
        var bestEncodedW = 0
        var bestEncodedH = 0
        var selectedW = 0
        var selectedH = 0
        var selectedRotation = 0
        var selectedEncodedW = 0
        var selectedEncodedH = 0
        qualities = runCatching {
            val groups = vv.availableTracks?.get(RendererType.VIDEO) ?: return@runCatching emptyList()
            val list = mutableListOf<VideoQualityOption>()
            for (g in 0 until groups.length) {
                val group = groups.get(g)
                val selected = runCatching { vv.getSelectedTrackIndex(RendererType.VIDEO, g) }
                    .getOrDefault(-1)
                for (t in 0 until group.length) {
                    val format = group.getFormat(t)
                    val height = format.height
                    if (height > 0) list.add(VideoQualityOption(height, g, t))
                    val rotation = runCatching { format.rotationDegrees }.getOrDefault(0)
                    val ratio = format.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
                    val encodedW = (format.width * ratio).toInt()
                    val encodedH = format.height
                    val displayW = if (rotation % 180 == 0) encodedW else encodedH
                    val displayH = if (rotation % 180 == 0) encodedH else encodedW
                    if (displayW > 0 && displayH > 0 && displayW > bestW) {
                        bestW = displayW
                        bestH = displayH
                        bestRotation = rotation
                        bestEncodedW = encodedW
                        bestEncodedH = encodedH
                    }
                    if (t == selected && displayW > 0 && displayH > 0) {
                        selectedW = displayW
                        selectedH = displayH
                        selectedRotation = rotation
                        selectedEncodedW = encodedW
                        selectedEncodedH = encodedH
                    }
                }
            }
            list.distinctBy { it.height }.sortedByDescending { it.height }
        }.getOrDefault(emptyList())
        val useW = if (selectedW > 0) selectedW else bestW
        val useH = if (selectedH > 0) selectedH else bestH
        videoSize = if (useW > 0 && useH > 0) useW to useH else null
        videoRotation = if (selectedW > 0) selectedRotation else bestRotation
        val captureW = if (selectedW > 0) selectedEncodedW else bestEncodedW
        val captureH = if (selectedW > 0) selectedEncodedH else bestEncodedH
        videoCaptureSize = if (captureW > 0 && captureH > 0) captureW to captureH else null
        if (useW > 0 && useH > 0) {
            activity.setVideoSize(useW, useH)
        }
    }

    /** SPEC-145 R3: 档位切换（null = 自动）；切换后回跳原进度。 */
    fun selectQuality(option: VideoQualityOption?) {
        val vv = videoViewRef ?: return
        val resumeAt = vv.currentPosition
        runCatching {
            if (option == null) {
                vv.clearSelectedTracks(RendererType.VIDEO)
            } else {
                vv.setTrack(RendererType.VIDEO, option.groupIndex, option.trackIndex)
            }
        }.onFailure {
            Toast.makeText(
                context,
                it.message ?: context.getString(R.string.x_browser_d_quality_switch_failed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        if (resumeAt > 0L) vv.seekTo(resumeAt)
        selectedQualityHeight = option?.height
        Toast.makeText(
            context,
            if (option == null) {
                context.getString(R.string.x_browser_d_quality_auto_restored)
            } else {
                context.getString(R.string.x_browser_d_quality_switched, option.height)
            },
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun replayFromStart() {
        // SPEC-166: seek+start leaves a black surface after the holder callback
        // was removed. A new player binds the current surface.
        pendingResumeMs = 0L
        pendingAutoStart = true
        playerEpoch++
    }

    fun toggleOrientation() {
        // SPEC-159: 恢复 1.3.8 的整页横竖切换。画面内 rotationZ 放大黑边会裁切变形。
        val landscape = activity.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        activity.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    LaunchedEffect(videoViewRef) {
        while (isActive) {
            val vv = videoViewRef
            if (vv != null && !scrubbing) {
                positionMs = vv.currentPosition
                durationMs = vv.duration.coerceAtLeast(0L)
                if (pendingSeekMs != Long.MIN_VALUE &&
                    abs(positionMs - pendingSeekMs) < 900L
                ) {
                    // SPEC-143: seek landed — hand the thumb back to the playhead.
                    pendingSeekMs = Long.MIN_VALUE
                }
                val nowPlaying = vv.isPlaying
                if (nowPlaying != playing) {
                    playing = nowPlaying
                    onPlayingChanged(nowPlaying)
                } else {
                    playing = nowPlaying
                }
            }
            delay(250)
        }
    }

    DisposableEffect(Unit) {
        onDispose { onBackgroundService(false, "") }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // ExoMedia drops its surface listener when the window surface is
        // destroyed (home, recents, picture-in-picture). Progress keeps
        // moving and a plain seek stays black. Rebuild on the next resume.
        var rebindAfterPause = false
        var heldPosition = 0L
        var heldPlaying = true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (activity.isChangingConfigurations) return@LifecycleEventObserver
                    val vv = videoViewRef ?: return@LifecycleEventObserver
                    heldPosition = vv.currentPosition
                    heldPlaying = vv.isPlaying
                    rebindAfterPause = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!rebindAfterPause) return@LifecycleEventObserver
                    rebindAfterPause = false
                    pendingResumeMs = heldPosition
                    pendingAutoStart = heldPlaying
                    playerEpoch++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    BackHandler { onClose() }

    // SPEC-152: 控制层隐藏（或画中画）时隐藏状态栏；显示时恢复。滑动手势可临时唤出。
    val insetsView = LocalView.current
    DisposableEffect(showControls, inPipMode, insetsView) {
        val controller = WindowCompat.getInsetsController(activity.window, insetsView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showControls && !inPipMode) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { }
    }
    // SPEC-152: 离开播放器（含进画中画销毁视图）时恢复状态栏，避免泄漏到其它界面。
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // SPEC-143: key by URL so picking another sniffed video tears down the
        // old player instead of feeding it a new source.
        key(currentOffer.url, playerEpoch, desktopUaRetry) {
            // SPEC-152: 换视频复位画面旋转与截图比例（feed 类连播避免用上一部的比例裁错）。
            LaunchedEffect(currentOffer.url) {
                videoSize = null
                videoRotation = 0
                videoCaptureSize = null
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    videoViewRef?.let { old ->
                        runCatching {
                            old.pause()
                            old.release()
                        }
                    }
                    videoViewRef = null
                    val forceUa = if (desktopUaRetry) BrowserUa.DESKTOP else null
                    VideoView(ctx).also { vv ->
                        vv.releaseOnDetachFromWindow = false
                        vv.handleAudioFocus = true
                        vv.videoControls = null
                        mediaLoading = true
                        bufferPercent = 0
                        bitrateEstimateBps = 0L
                        vv.setOnBufferUpdateListener(object : OnBufferUpdateListener {
                            override fun onBufferingUpdate(percent: Int) {
                                bufferPercent = percent.coerceIn(0, 100)
                            }
                        })
                        vv.setPlaybackStateListener(object : PlaybackStateListener {
                            override fun onPlaybackStateChange(state: PlaybackState) {
                                mediaLoading = state == PlaybackState.PREPARING ||
                                    state == PlaybackState.BUFFERING
                            }
                        })
                        vv.setAnalyticsListener(object : AnalyticsListener {
                            override fun onBandwidthEstimate(
                                eventTime: AnalyticsListener.EventTime,
                                totalLoadTimeMs: Int,
                                totalBytesLoaded: Long,
                                bitrateEstimate: Long,
                            ) {
                                if (bitrateEstimate > 0L) {
                                    bitrateEstimateBps = bitrateEstimate
                                }
                            }
                        })
                        vv.setOnPreparedListener(OnPreparedListener {
                            mediaLoading = false
                            val resumeAt = pendingResumeMs
                            if (resumeAt > 0L) {
                                vv.seekTo(resumeAt)
                                pendingResumeMs = 0L
                            }
                            applySpeed(baseSpeed, vv)
                            if (pendingAutoStart) {
                                vv.start()
                                playing = true
                                onPlayingChanged(true)
                                onBackgroundService(
                                    true,
                                    currentOffer.title.ifBlank {
                                        context.getString(R.string.x_browser_d_video_playing)
                                    },
                                )
                            } else {
                                vv.pause()
                                playing = false
                                onPlayingChanged(false)
                            }
                            // SPEC-145 R3: prepared 后刷新分辨率档位。
                            refreshQualities(vv)
                            onPrepared()
                        })
                        vv.setOnErrorListener(object : OnErrorListener {
                            override fun onError(e: Exception?): Boolean {
                                mediaLoading = false
                                // SPEC-225: capture CDN body before UA retry / final fail UI.
                                BrowserVideoMedia.peekLastBuildFailure(
                                    e?.message ?: e?.javaClass?.simpleName,
                                )
                                // SPEC-224: 任意视频 — 当前 UA 失败后自动桌面 UA 重试一次。
                                if (!desktopUaRetry) {
                                    desktopUaRetry = true
                                    return true
                                }
                                errorText = context.getString(R.string.x_browser_d_playback_failed)
                                return true
                            }
                        })
                        runCatching {
                            vv.setMedia(
                                BrowserVideoMedia.buildSource(
                                    ctx,
                                    currentOffer,
                                    forceUserAgent = forceUa,
                                ),
                            )
                        }.onFailure { err ->
                            mediaLoading = false
                            BrowserVideoMedia.peekLastBuildFailure(err.message)
                            if (!desktopUaRetry) {
                                desktopUaRetry = true
                            } else {
                                errorText = err.message
                                    ?: context.getString(R.string.x_browser_d_cannot_open_video)
                            }
                        }
                        videoViewRef = vv
                        onVideoViewReady(vv)
                    }
                },
                update = {},
            )
        }

        // SPEC-241: center loading indicator with buffer % / bandwidth when available.
        if (mediaLoading && errorText == null && !inPipMode) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppCircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    progress = bufferPercent.takeIf { it > 0 }?.div(100f),
                )
                Spacer(modifier = Modifier.height(12.dp))
                val speedLabel = formatBandwidthLabel(bitrateEstimateBps)
                val loadingText = if (bufferPercent > 0) {
                    stringResource(R.string.x_browser_d_buffering, bufferPercent)
                } else {
                    stringResource(R.string.x_browser_d_loading)
                }
                val status = buildString {
                    append(loadingText)
                    if (speedLabel != null) {
                        append(" · ")
                        append(speedLabel)
                    }
                }
                Text(status, color = Color.White, fontSize = 14.sp)
            }
        }

        if (!inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // SPEC-143: tap-only here. Long-press used to live in
                        // detectTapGestures, which consumes the whole gesture and
                        // starves the drag detectors — that's what broke
                        // long-press + slide speed control.
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                        )
                    }
                    .pointerInput(Unit) {
                        // SPEC-143: long-press starts 2x, then horizontal slide
                        // walks through 1.5x / 2x / 3x; release restores base speed.
                        var totalDx = 0f
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                totalDx = 0f
                                longPressing = true
                                applySpeed(BrowserVideoSpeed.LONG_PRESS_DEFAULT, videoViewRef)
                                gestureHint = speedHint(currentSpeed)
                            },
                            onDragEnd = {
                                longPressing = false
                                applySpeed(baseSpeed, videoViewRef)
                                gestureHint = null
                            },
                            onDragCancel = {
                                longPressing = false
                                applySpeed(baseSpeed, videoViewRef)
                                gestureHint = null
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalDx += dragAmount.x
                                val baseIdx = BrowserVideoSpeed.nearestIndex(
                                    BrowserVideoSpeed.LONG_PRESS_DEFAULT,
                                    BrowserVideoSpeed.GESTURE_STEPS,
                                )
                                val idx = BrowserVideoSpeed.gestureIndex(
                                    totalDx,
                                    size.width.toFloat(),
                                    baseIdx,
                                )
                                val speed = BrowserVideoSpeed.GESTURE_STEPS[idx]
                                if (speed != currentSpeed) {
                                    applySpeed(speed, videoViewRef)
                                    gestureHint = speedHint(speed)
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        var totalDx = 0f
                        var totalDy = 0f
                        var mode: GestureMode? = null
                        var startVol = 0
                        var startBright = windowBrightness
                        var seekFired = false
                        detectDragGestures(
                            onDragStart = {
                                totalDx = 0f
                                totalDy = 0f
                                mode = null
                                seekFired = false
                                startVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                // SPEC-143: when the window value is -1 (follow
                                // system), start from the real system brightness
                                // instead of a fixed 50%.
                                startBright = activity.window.attributes.screenBrightness
                                    .takeIf { it >= 0f }
                                    ?: runCatching {
                                        Settings.System.getInt(
                                            activity.contentResolver,
                                            Settings.System.SCREEN_BRIGHTNESS,
                                            128,
                                        ) / 255f
                                    }.getOrDefault(0.5f)
                            },
                            onDragEnd = {
                                if (mode == GestureMode.Seek && !seekFired && abs(totalDx) > 48f) {
                                    val delta = if (totalDx > 0) SEEK_GESTURE_MS else -SEEK_GESTURE_MS
                                    seekBy(delta)
                                    gestureHint = if (delta > 0) "+15s" else "-15s"
                                }
                                gestureHint = null
                                mode = null
                            },
                            onDragCancel = {
                                gestureHint = null
                                mode = null
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalDx += dragAmount.x
                                totalDy += dragAmount.y
                                val x = change.position.x
                                if (mode == null) {
                                    mode = when {
                                        abs(totalDx) > abs(totalDy) && abs(totalDx) > 48f ->
                                            GestureMode.Seek
                                        abs(totalDy) > abs(totalDx) && abs(totalDy) > 16f ->
                                            if (x < size.width / 2f) GestureMode.Brightness else GestureMode.Volume
                                        else -> null
                                    }
                                }
                                when (mode) {
                                    GestureMode.Brightness -> {
                                        val next = (startBright - totalDy / size.height).coerceIn(0.01f, 1f)
                                        windowBrightness = next
                                        val lp = activity.window.attributes
                                        lp.screenBrightness = next
                                        activity.window.attributes = lp
                                        gestureHint = context.getString(
                                            R.string.x_browser_d_brightness_percent,
                                            (next * 100).toInt(),
                                        )
                                    }
                                    GestureMode.Volume -> {
                                        val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                                        val next = (startVol + (-totalDy / size.height * max).toInt())
                                            .coerceIn(0, max)
                                        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                        gestureHint = context.getString(
                                            R.string.x_browser_d_volume_percent,
                                            ((next * 100f) / max).toInt(),
                                        )
                                    }
                                    GestureMode.Seek -> {
                                        if (!seekFired && abs(totalDx) > 48f) {
                                            seekFired = true
                                            val delta = if (totalDx > 0) SEEK_GESTURE_MS else -SEEK_GESTURE_MS
                                            seekBy(delta)
                                            gestureHint = if (delta > 0) "+15s" else "-15s"
                                        }
                                    }
                                    null -> Unit
                                }
                            },
                        )
                    },
            )
        }

        if (longPressing) {
            SpeedGesturePopup(
                current = currentSpeed,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 62.dp),
            )
        } else {
            gestureHint?.let { hint ->
                Text(
                    text = hint,
                    color = Color.White,
                    fontSize = 18.sp,
                    modifier = Modifier
                        // SPEC-143: park the overlay under the top bar, not mid-screen.
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 62.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        activeDownload?.let { item ->
            val scheme = LegadoTheme.colorScheme
            val failed = item.status == BrowserDownloadStatus.FAILED
            val percent = item.progressPercent
            val label = when (item.status) {
                BrowserDownloadStatus.COMPLETED ->
                    stringResource(R.string.x_browser_d_download_completed)
                BrowserDownloadStatus.FAILED ->
                    stringResource(R.string.x_browser_d_download_failed)
                BrowserDownloadStatus.PAUSED ->
                    stringResource(R.string.x_browser_d_download_paused)
                else -> if (percent >= 0) {
                    stringResource(R.string.x_browser_d_downloading_percent, percent)
                } else {
                    stringResource(R.string.x_browser_d_downloading)
                }
            }
            AnimatedVisibility(
                visible = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = if (showControls) 62.dp else 12.dp, end = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .wrapContentWidth()
                        .width(if (failed) 148.dp else 168.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(scheme.surfaceContainer)
                        .then(
                            if (failed) {
                                Modifier
                            } else {
                                Modifier.clickable {
                                    context.startActivity(
                                        MainIntent.createLauncherIntent(context).apply {
                                            addFlags(
                                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
                                            )
                                            putExtra(
                                                MainIntent.EXTRA_START_ROUTE,
                                                MainRouteConst.ROUTE_BROWSER_DOWNLOADS,
                                            )
                                        },
                                    )
                                }
                            },
                        )
                        .padding(start = 14.dp, end = if (failed) 4.dp else 14.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            color = scheme.onSurface,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!failed) {
                            Spacer(modifier = Modifier.height(6.dp))
                            if (item.status == BrowserDownloadStatus.RUNNING ||
                                item.status == BrowserDownloadStatus.QUEUED
                            ) {
                                if (percent >= 0) {
                                    LinearProgressIndicator(
                                        progress = { percent / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = scheme.primary,
                                        trackColor = scheme.surfaceVariant,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = scheme.primary,
                                        trackColor = scheme.surfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (failed) {
                        IconButton(onClick = { activeDownloadId = null }) {
                            SymbolIcon(
                                Symbols.Close,
                                stringResource(R.string.close),
                                tint = scheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        errorText?.let { err ->
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
            ) {
                Text(text = err, color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.back), color = Color.White)
                }
            }
        }

        if (showControls && errorText == null && !inPipMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // SPEC-152: 背景先于 statusBarsPadding，状态栏区域与顶栏同底色。
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    SymbolIcon(
                        Symbols.ArrowBack,
                        stringResource(R.string.back),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = currentOffer.title.ifBlank { Uri.parse(currentOffer.url).host.orEmpty() },
                    modifier = Modifier.weight(1f),
                    color = Color.White,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // SPEC-145 R7: 选集菜单加宽（默认 wrap 宽度约 ~200dp 的 1.5 倍），容纳更多文字。
                if (playlist.size > 1) {
                    Box {
                        IconButton(onClick = { playlistMenu = true }) {
                            SymbolIcon(
                                Symbols.PlaylistPlay,
                                stringResource(R.string.x_browser_d_playlist),
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        val menuColors = androidx.compose.material3.MaterialTheme.colorScheme
                        DropdownMenu(
                            expanded = playlistMenu,
                            onDismissRequest = { playlistMenu = false },
                            modifier = Modifier.width(300.dp),
                            // SPEC-319: 明确容器/文字颜色，浅色模式下不再出现白字白底。
                            containerColor = menuColors.surfaceContainerHigh,
                            // SPEC-147 R4: M3 Expressive 圆角。
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            playlist.forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        // SPEC-319: 播放列表显示每条视频时长。
                                        val knownMs = probedDurations[item.url]
                                            ?: VideoDurationProbe.cached(item.url)
                                            ?: if (item.url == currentOffer.url) durationMs else null
                                        androidx.compose.foundation.layout.Column {
                                            Text(
                                                text = item.title.ifBlank {
                                                    Uri.parse(item.url).host.orEmpty()
                                                },
                                                color = menuColors.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            if (knownMs != null && knownMs > 0L) {
                                                Text(
                                                    text = formatTime(knownMs),
                                                    fontSize = 11.sp,
                                                    color = menuColors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    },
                                    trailingIcon = {
                                        if (item.url == currentOffer.url) {
                                            SymbolIcon(
                                                Symbols.PlayArrow,
                                                stringResource(R.string.x_browser_d_now_playing),
                                            )
                                        }
                                    },
                                    onClick = {
                                        playlistMenu = false
                                        userPickedVideo = true
                                        if (item.url != currentOffer.url) {
                                            playing = false
                                            positionMs = 0L
                                            durationMs = 0L
                                            pendingSeekMs = Long.MIN_VALUE
                                            pendingResumeMs = 0L
                                            pendingAutoStart = true
                                            errorText = null
                                            qualities = emptyList()
                                            selectedQualityHeight = null
                                            currentOffer = item
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                // SPEC-145 R2: 更多菜单（投屏/下载/分辨率/重新播放）。
                Box {
                    IconButton(onClick = { moreMenu = true }) {
                        SymbolIcon(
                            Symbols.MoreVert,
                            stringResource(R.string.more),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = moreMenu,
                        onDismissRequest = { moreMenu = false },
                        // SPEC-147 R4: M3 Expressive 圆角。
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.browser_add_favorite)) },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.BookmarkAdd,
                                    stringResource(R.string.browser_add_favorite),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                val page = currentOffer.pageUrl.trim()
                                if (!page.startsWith("http")) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.x_browser_d_no_favorite_link),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    BrowseStore(context).addBookmark(
                                        page,
                                        currentOffer.title.ifBlank { page },
                                    )
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.browser_favorite_added),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.x_browser_d_listen_video)) },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.Headphones,
                                    stringResource(R.string.x_browser_d_listen_video),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                val vv = videoViewRef ?: return@DropdownMenuItem
                                val audioTracks = vv.availableTracks?.get(RendererType.AUDIO)
                                if (audioTracks != null && audioTracks.length == 0) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.x_browser_d_no_audio_track),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return@DropdownMenuItem
                                }
                                BrowserVideoPlaybackService.startAudio(
                                    context = context,
                                    offer = currentOffer,
                                    startPositionMs = vv.currentPosition,
                                    fromVideo = true,
                                )
                                activity.finish()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.x_browser_d_cast)) },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.Cast,
                                    stringResource(R.string.x_browser_d_cast),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                dlnaDialog = true
                                dlnaLoading = true
                                dlnaDevices = emptyList()
                                scope.launch {
                                    dlnaDevices = BrowserDlnaCast.discover(context)
                                    dlnaLoading = false
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_download)) },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.Download,
                                    stringResource(R.string.action_download),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                val result = BrowserDownloadHelper.enqueue(
                                    context = context,
                                    url = currentOffer.url,
                                    userAgent = BrowserDownloadHelper.headerIgnoreCase(
                                        currentOffer.headers,
                                        "User-Agent",
                                    ) ?: BrowserUa.resolve(context),
                                    mimeType = if (currentOffer.isHls) {
                                        "application/vnd.apple.mpegurl"
                                    } else {
                                        "video/mp4"
                                    },
                                    title = currentOffer.title,
                                    toMovies = true,
                                    headers = currentOffer.headers,
                                    referer = currentOffer.pageUrl,
                                )
                                if (result.ok && result.id.isNotBlank()) {
                                    activeDownloadId = result.id
                                } else {
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                val qualityHeight = selectedQualityHeight
                                Text(
                                    if (qualityHeight == null) {
                                        stringResource(R.string.x_browser_d_quality_auto)
                                    } else {
                                        stringResource(
                                            R.string.x_browser_d_quality_current,
                                            qualityHeight,
                                        )
                                    },
                                )
                            },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.Hd,
                                    stringResource(R.string.x_browser_d_quality),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                qualityMenu = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.x_browser_d_replay)) },
                            leadingIcon = {
                                SymbolIcon(
                                    Symbols.Replay,
                                    stringResource(R.string.x_browser_d_replay),
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                moreMenu = false
                                replayFromStart()
                            },
                        )
                    }
                    // SPEC-147 R2: 清晰度菜单从底栏迁到「更多」锚点。
                    DropdownMenu(
                        expanded = qualityMenu,
                        onDismissRequest = { qualityMenu = false },
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (qualities.size <= 1) {
                            // SPEC-145 拍板：MP4 单档显示「自动」+提示。
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.x_browser_d_single_quality)) },
                                onClick = { qualityMenu = false },
                                enabled = false,
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.x_browser_d_auto)) },
                                trailingIcon = {
                                    if (selectedQualityHeight == null) {
                                        SymbolIcon(
                                            Symbols.Check,
                                            stringResource(R.string.x_browser_d_current),
                                        )
                                    }
                                },
                                onClick = {
                                    qualityMenu = false
                                    selectQuality(null)
                                },
                            )
                            qualities.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text("${option.height}P") },
                                    trailingIcon = {
                                        if (selectedQualityHeight == option.height) {
                                            SymbolIcon(
                                                Symbols.Check,
                                                stringResource(R.string.x_browser_d_current),
                                            )
                                        }
                                    },
                                    onClick = {
                                        qualityMenu = false
                                        selectQuality(option)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // SPEC-145 R5: 右侧中部纵向侧栏（右边距 24dp）：截图 + 旋转。
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(
                    onClick = {
                        val vv = videoViewRef ?: return@IconButton
                        val size = videoCaptureSize
                        if (size == null) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.x_browser_d_capture_no_ratio),
                                Toast.LENGTH_SHORT,
                            ).show()
                            return@IconButton
                        }
                        BrowserVideoCapture.captureToPictures(
                            root = vv,
                            titleHint = currentOffer.title,
                            captureWidth = size.first,
                            captureHeight = size.second,
                            rotationDegrees = videoRotation,
                        ) { result ->
                            result.onSuccess {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.x_browser_d_screenshot_saved),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    it.message
                                        ?: context.getString(R.string.x_browser_d_screenshot_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                ) {
                    SymbolIcon(
                        Symbols.PhotoCamera,
                        stringResource(R.string.x_browser_d_screenshot),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = { toggleOrientation() },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                ) {
                    SymbolIcon(
                        Symbols.ScreenRotation,
                        stringResource(R.string.x_browser_d_rotate),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // SPEC-152: 背景先于 navigationBarsPadding，导航栏区域与底栏同底色。
                    .background(Color.Black.copy(alpha = 0.45f))
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                // SPEC-147 R2: 删除进度条上方整行（清晰度/时间）；时间移到进度条右侧；
                // 分辨率入口保留在「更多」菜单。底栏纵向内边距收紧更紧凑。
                val displayPos = when {
                    scrubbing && durationMs > 0 -> (scrubValue * durationMs).toLong()
                    pendingSeekMs != Long.MIN_VALUE -> pendingSeekMs
                    else -> positionMs
                }
                val progress = when {
                    durationMs <= 0 -> 0f
                    scrubbing -> scrubValue
                    pendingSeekMs != Long.MIN_VALUE ->
                        (pendingSeekMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    else -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Slider(
                        value = progress,
                        onValueChange = {
                            scrubbing = true
                            scrubValue = it
                            pendingSeekMs = Long.MIN_VALUE
                        },
                        onValueChangeFinished = {
                            val vv = videoViewRef
                            if (vv != null && durationMs > 0) {
                                val target = (scrubValue * durationMs).toLong()
                                vv.seekTo(target)
                                // SPEC-143: hold the thumb at the target until the
                                // playhead catches up, so it doesn't flash back.
                                pendingSeekMs = target
                            }
                            scrubbing = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                    )
                    Text(
                        text = "${formatTime(displayPos)} / ${formatTime(durationMs)}",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        IconButton(onClick = { speedMenu = true }) {
                            SymbolIcon(
                                Symbols.Speed,
                                stringResource(R.string.x_browser_d_speed),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }, shape = RoundedCornerShape(24.dp)) {
                            BrowserVideoSpeed.STEPS.forEach { speed ->
                                DropdownMenuItem(
                                    text = { Text(BrowserVideoSpeed.label(speed)) },
                                    onClick = {
                                        baseSpeed = speed
                                        applySpeed(speed, videoViewRef)
                                        speedMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { seekBy(-20_000L) }) {
                        SymbolIcon(
                            Symbols.Replay,
                            stringResource(R.string.x_browser_d_rewind_20s),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val vv = videoViewRef ?: return@IconButton
                            if (vv.isPlaying) {
                                vv.pause()
                                playing = false
                                onPlayingChanged(false)
                            } else {
                                vv.start()
                                playing = true
                                onPlayingChanged(true)
                                onBackgroundService(
                                    true,
                                    currentOffer.title.ifBlank {
                                        context.getString(R.string.x_browser_d_video_playing)
                                    },
                                )
                            }
                        },
                    ) {
                        SymbolIcon(
                            if (playing) Symbols.Pause else Symbols.PlayArrow,
                            if (playing) {
                                stringResource(R.string.pause)
                            } else {
                                stringResource(R.string.audio_play)
                            },
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = { seekBy(20_000L) }) {
                        SymbolIcon(
                            Symbols.ForwardMedia,
                            stringResource(R.string.x_browser_d_forward_20s),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    // SPEC-145 R4: 右下角截图键 → 画中画键（截图移至右侧侧栏）。
                    IconButton(onClick = { activity.enterPipMode() }) {
                        SymbolIcon(
                            Symbols.PictureInPictureAlt,
                            stringResource(R.string.x_browser_d_pip),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }

    if (dlnaDialog) {
        AlertDialog(
            onDismissRequest = { dlnaDialog = false },
            // SPEC-147 R4: M3 Expressive 圆角。
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.x_browser_d_cast_to_tv)) },
            text = {
                when {
                    dlnaLoading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppCircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(stringResource(R.string.x_browser_d_dlna_searching))
                        }
                    }
                    dlnaDevices.isEmpty() -> Text(stringResource(R.string.x_browser_d_dlna_none))
                    else -> {
                        Column {
                            dlnaDevices.forEach { device ->
                                Text(
                                    text = device.friendlyName,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch {
                                                val r = BrowserDlnaCast.castUrl(
                                                    device,
                                                    currentOffer.url,
                                                    currentOffer.title,
                                                )
                                                dlnaDialog = false
                                                val msg = if (r.isSuccess) {
                                                    context.getString(
                                                        R.string.x_browser_d_cast_sent,
                                                        device.friendlyName,
                                                    )
                                                } else {
                                                    val err = r.exceptionOrNull()?.message
                                                        ?: context.getString(R.string.unknown_error)
                                                    context.getString(
                                                        R.string.x_browser_d_cast_failed,
                                                        err,
                                                    )
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dlnaDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
}

@Composable
private fun SpeedGesturePopup(current: Float, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val popup = if (dark) Color(0xFF2A2A2A) else Color.White
    val ink = if (dark) Color(0xFFF6F1EA) else Color(0xFF1C1B19)
    val selectedFill = if (dark) Color(0xFF121212) else Color(0xFFF6F1EA)
    Row(
        modifier = modifier
            .background(popup, RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrowserVideoSpeed.GESTURE_STEPS.forEach { speed ->
            val selected = speed == current
            Text(
                text = BrowserVideoSpeed.label(speed),
                color = ink,
                fontSize = 16.sp,
                modifier = Modifier
                    .background(
                        if (selected) selectedFill else Color.Transparent,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}

private const val SEEK_GESTURE_MS = 15_000L

/** SPEC-241: ExoPlayer bandwidth estimate (bits/s) → human label. */
private fun formatBandwidthLabel(bitrateEstimateBps: Long): String? {
    if (bitrateEstimateBps <= 0L) return null
    val kbps = bitrateEstimateBps / 1000.0
    return if (kbps >= 1000.0) {
        "%.1f Mbps".format(kbps / 1000.0)
    } else {
        "%.0f Kbps".format(kbps)
    }
}

/** SPEC-145 R3: 分辨率档位（height 为显示值，group/track 定位 ExoPlayer 轨道）。 */
data class VideoQualityOption(val height: Int, val groupIndex: Int, val trackIndex: Int)

private enum class GestureMode { Brightness, Volume, Seek }
