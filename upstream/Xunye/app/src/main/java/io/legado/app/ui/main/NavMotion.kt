package io.legado.app.ui.main

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.theme.ChromeSurfaceStylePolicy
import io.legado.app.ui.theme.LocalAppUiConfiguration
import kotlin.math.roundToInt

/** SPEC-338. A child covers its parent from the right. Only native parents may move and dim. */
internal object NavMotion {
    const val PushMs = 280
    const val PopMs = 240
    const val PeerMs = 240
    const val TabletPeerMs = 160
    const val TabFadeMs = 190
    const val CloseAllTabsMs = 330
    const val ParentDim = 0.24f

    @Composable
    fun liquidGlassActive(): Boolean = ChromeSurfaceStylePolicy.isLiquidGlassActive(
        LocalAppUiConfiguration.current.theme.chromeSurfaceStyle,
    )

    fun <T> timing(ms: Int) = tween<T>(durationMillis = ms, easing = FastOutSlowInEasing)

    fun remainingMs(duration: Int, distance: Float): Int =
        (duration * distance.coerceIn(0f, 1f)).roundToInt()

    // SeekableTransitionState seeks in time. Undo the tween curve for a 1:1 finger distance.
    fun seekFraction(progress: Float): Float {
        if (progress <= 0f) return 0f
        if (progress >= 1f) return 1f
        var low = 0f
        var high = 1f
        repeat(12) {
            val mid = (low + high) / 2f
            if (FastOutSlowInEasing.transform(mid) < progress) low = mid else high = mid
        }
        return (low + high) / 2f
    }

    fun parentX(width: Int, covered: Float = 1f): Int =
        (-width * 0.2f * covered.coerceIn(0f, 1f)).roundToInt()

    fun childX(width: Int, covered: Float): Int =
        (width * (1f - covered.coerceIn(0f, 1f))).roundToInt()

    // A dark backing makes the covered page dim equally in light and dark themes.
    fun backdrop(stationary: Boolean): Modifier =
        if (stationary) Modifier else Modifier.background(Color.Black)

    fun enterChild() = slideInHorizontally(timing(PushMs)) { it }
    fun exitChild() = slideOutHorizontally(timing(PopMs)) { it }

    fun push(scope: AnimatedContentTransitionScope<*>, stationary: Boolean): ContentTransform {
        val parent = if (stationary) {
            with(scope) { ExitTransition.KeepUntilTransitionsFinished }
        } else {
            slideOutHorizontally(timing(PushMs)) { parentX(it) } +
                fadeOut(timing(PushMs), targetAlpha = 1f - ParentDim)
        }
        return enterChild() togetherWith parent
    }

    fun pop(stationary: Boolean): ContentTransform {
        val parent = if (stationary) EnterTransition.None else
            slideInHorizontally(timing(PopMs)) { parentX(it) } +
                fadeIn(timing(PopMs), initialAlpha = 1f - ParentDim)
        // AnimatedContent otherwise places the returning parent over the departing child.
        return (parent togetherWith exitChild()).apply { targetContentZIndex = -1f }
    }
}
