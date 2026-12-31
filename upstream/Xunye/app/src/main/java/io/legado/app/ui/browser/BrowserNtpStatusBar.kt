package io.legado.app.ui.browser

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import io.legado.app.browser.engine.NtpCapsuleInk
import io.legado.app.ui.theme.LocalAppUiConfiguration

internal const val NtpNewsTopAlpha = 0.86f

/** Android's light status bar flag means dark glyphs on a light background. */
internal fun ntpDarkStatusIcons(background: Int, dim: Float, news: Int, progress: Float): Boolean {
    val shaded = NtpCapsuleInk.composite(background, 0xFF000000.toInt(), dim)
    val top = NtpCapsuleInk.composite(shaded, news, NtpNewsTopAlpha * progress)
    return NtpCapsuleInk.contrastRatio(top, 0xFF000000.toInt()) >= NtpCapsuleInk.contrastRatio(top, -1)
}

interface NtpStatusBarHost {
    fun applyHomeStatusBar(darkIcons: Boolean)
    fun releaseHomeStatusBar(themeDarkIcons: Boolean)
}

@Composable
internal fun NtpStatusBarEffect(
    background: Int,
    dim: Float,
    news: Int,
    progress: State<Float>,
    activity: NtpStatusBarHost? = LocalActivity.current as? NtpStatusBarHost,
) {
    if (activity == null) return
    // The pager keeps inactive pages composed. Only its resumed page owns the window.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val ui = LocalAppUiConfiguration.current
    if (state != Lifecycle.State.RESUMED || !ui.appShell.showStatusBar) return
    // Read in composition, so a contrast change invalidates the effect even if only drawing scrolls.
    val darkIcons = remember(background, dim, news, progress) {
        derivedStateOf { ntpDarkStatusIcons(background, dim, news, progress.value) }
    }.value
    val fallback by rememberUpdatedState(!ui.isDarkTheme)
    DisposableEffect(activity) {
        onDispose { activity.releaseHomeStatusBar(fallback) }
    }
    SideEffect { activity.applyHomeStatusBar(darkIcons) }
}

/** Sample the part of a center-cropped photo behind the clock and system icons. */
internal fun ntpTopSample(
    width: Int, height: Int, viewWidth: Int, viewHeight: Int, inset: Int,
    pixel: (Int, Int) -> Int,
): Int? {
    if (minOf(width, height, viewWidth, viewHeight) <= 0 || inset <= 0) return null
    val scale = maxOf(viewWidth.toFloat() / width, viewHeight.toFloat() / height)
    val left = (width - viewWidth / scale) / 2f
    val top = (height - viewHeight / scale) / 2f
    var red = 0
    var green = 0
    var blue = 0
    var count = 0
    for (row in 0..2) {
        val y = (top + (row + 0.5f) * inset / (3 * scale)).toInt().coerceIn(0, height - 1)
        for (col in 0..15) {
            if (col in 5..10) continue
            val x = (left + (col + 0.5f) * viewWidth / (16 * scale)).toInt().coerceIn(0, width - 1)
            val color = pixel(x, y)
            red += (color ushr 16) and 255
            green += (color ushr 8) and 255
            blue += color and 255
            count++
        }
    }
    return 0xFF000000.toInt() or ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
}

@Composable
internal fun NtpWallpaperPhoto(model: Any, modifier: Modifier, onTopColor: ((Int?) -> Unit)?) {
    val context = LocalContext.current
    val view = LocalView.current
    val inset = WindowInsets.statusBarsIgnoringVisibility.getTop(LocalDensity.current)
    val sample = onTopColor != null
    // Reuse the displayed image, without fetching a second copy or capturing the window.
    val request = remember(context, model, sample) {
        if (sample) ImageRequest.Builder(context).data(model).allowHardware(false).build() else model
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        onSuccess = { result ->
            val bitmap = (result.result.image as? BitmapImage)?.bitmap
            if (onTopColor != null && bitmap != null && !bitmap.isRecycled &&
                bitmap.config != android.graphics.Bitmap.Config.HARDWARE
            ) {
                onTopColor(ntpTopSample(bitmap.width, bitmap.height, view.width, view.height, inset, bitmap::getPixel))
            }
        },
        onError = { onTopColor?.invoke(null) },
    )
}
