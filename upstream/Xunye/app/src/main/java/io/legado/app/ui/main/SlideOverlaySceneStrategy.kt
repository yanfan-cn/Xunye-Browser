package io.legado.app.ui.main

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** SPEC-139/159/338. Keep the actual underlay composed, including across stacked overlays. */
class SlideOverlaySceneStrategy(
    private val stillInBackStack: (Any) -> Boolean,
) : SceneStrategy<NavKey> {

    private val states = SlideOverlayStates()
    internal val homeMotion = states.parentMotion(MainRouteHome)

    override fun SceneStrategyScope<NavKey>.calculateScene(
        entries: List<NavEntry<NavKey>>,
    ): Scene<NavKey>? {
        val entry = entries.lastOrNull() ?: return null
        entry.metadata[MetadataKey] ?: return null
        val previousEntries = entries.dropLast(1)
        if (previousEntries.isEmpty()) return null
        return SlideOverlayScene(entry, previousEntries, states, stillInBackStack)
    }

    companion object {
        private object MetadataKey : NavMetadataKey<Unit>
        fun slideOverlay(onBack: (() -> Unit)? = null): Map<String, Any> = metadata {
            put(MetadataKey, Unit)
            if (onBack != null) put(SlideOverlayBackKey, onBack)
        }
    }
}

internal fun slideOverlayContentKey(route: NavKey): String = "$route:${route::class}"

internal fun slideOverlayStillInStack(contentKey: Any, backStack: List<NavKey>): Boolean {
    val keyText = contentKey.toString()
    return backStack.any { route ->
        contentKey == route ||
            contentKey == slideOverlayContentKey(route) ||
            keyText == slideOverlayContentKey(route) ||
            keyText == route.toString()
    }
}

internal object TabSnapshotKey : NavMetadataKey<Unit>
internal object SlideOverlayBackKey : NavMetadataKey<() -> Unit>
internal object HomeMotionKey : NavMetadataKey<Unit>
internal object WebMotionKey : NavMetadataKey<Unit>

// For a normal NavDisplay transition the entire home scene may contain a live web surface.
// For an overlay MainScreen can check the actual session and pager before enabling movement.
internal fun Scene<*>.keepsParentStill(): Boolean {
    val entry = entries.lastOrNull() ?: return true
    return entry.metadata[HomeMotionKey] != null || entry.metadata[WebMotionKey] != null
}

internal class SlideOverlayState {
    // A single fraction drives both pages, including a back gesture interrupting a push.
    val covered = Animatable(0f)
    var removing = false
    var committing = false

    suspend fun settle(visible: Boolean) {
        val target = if (visible) 1f else 0f
        val distance = if (visible) 1f - covered.value else covered.value
        val ms = NavMotion.remainingMs(if (visible) NavMotion.PushMs else NavMotion.PopMs, distance)
        covered.animateTo(target, NavMotion.timing(ms))
    }
}

/** Scoped to one NavDisplay. No Activity, page or gesture is cached across hosts. */
private class SlideOverlayStates {
    val pages = mutableMapOf<Any, SlideOverlayState>()
    val covering = mutableStateMapOf<Any, SlideOverlayState>()

    // Read animation state during placement / drawing only, never recompose the page per frame.
    fun parentMotion(key: Any) = Modifier
        .layout { measurable, constraints ->
            val page = measurable.measure(constraints)
            layout(page.width, page.height) {
                val fraction = covering[key]?.covered?.value ?: 0f
                page.place(NavMotion.parentX(page.width, fraction), 0)
            }
        }
        .drawWithContent {
            drawContent()
            val fraction = covering[key]?.covered?.value ?: 0f
            if (fraction > 0f) drawRect(Color.Black, alpha = NavMotion.ParentDim * fraction)
        }
}

private data class SlideOverlayScene(
    private val entry: NavEntry<NavKey>,
    override val previousEntries: List<NavEntry<NavKey>>,
    private val states: SlideOverlayStates,
    private val stillInBackStack: (Any) -> Boolean,
) : OverlayScene<NavKey> {
    override val key: Any = entry.contentKey
    override val entries: List<NavEntry<NavKey>> = listOf(entry)
    override val overlaidEntries: List<NavEntry<NavKey>> = previousEntries.takeLast(1)

    override suspend fun onRemove() {
        val state = states.pages[key] ?: return
        if (stillInBackStack(key)) return
        state.removing = true
        try {
            // A completed predictive gesture has already taken the page all the way off screen.
            if (state.covered.value > 0f) state.settle(visible = false)
        } finally {
            if (states.pages[key] === state) states.pages.remove(key)
        }
    }

    override val content: @Composable () -> Unit = content@{
        if (entry.metadata[TabSnapshotKey] != null) {
            entry.Content()
            return@content
        }
        val state = remember(states, key) {
            states.pages[key]?.takeUnless { it.removing }
                ?: SlideOverlayState().also { states.pages[key] = it }
        }
        val parent = previousEntries.last()
        val parentKey = if (parent.metadata[HomeMotionKey] != null) MainRouteHome else parent.contentKey
        val glass = NavMotion.liquidGlassActive()
        if (!glass && parent.metadata[WebMotionKey] == null) {
            DisposableEffect(states, parentKey, state) {
                states.covering[parentKey] = state
                onDispose {
                    if (states.covering[parentKey] === state) states.covering.remove(parentKey)
                }
            }
        }

        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val lifecycleState by lifecycle.currentStateAsState()
        val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
        LaunchedEffect(state, resumed) {
            if (resumed && !state.removing && !state.committing && state.covered.value < 1f) {
                state.settle(visible = true)
            }
        }
        val pageScope = rememberCoroutineScope()
        val backCallback = entry.metadata[SlideOverlayBackKey]
        PredictiveBackHandler(enabled = backCallback != null && resumed) { events ->
            if (state.removing || state.committing) return@PredictiveBackHandler
            val start = state.covered.value
            try {
                events.collect { event ->
                    state.covered.snapTo(start * (1f - event.progress.coerceIn(0f, 1f)))
                }
            } catch (abort: CancellationException) {
                // The gesture job is already cancelled. The page owns the rollback.
                pageScope.launch {
                    if (!state.removing && !state.committing) state.settle(visible = true)
                }
                throw abort
            }
            state.committing = true
            try {
                state.settle(visible = false)
                if (!state.removing && stillInBackStack(key) &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    MainNavigator.resetBackNavigationGuard()
                    backCallback?.invoke()
                }
            } finally {
                state.committing = false
            }
        }
        val underlay = if (glass) Modifier else states.parentMotion(key)
        Box(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val page = measurable.measure(constraints)
                layout(page.width, page.height) {
                    page.place(NavMotion.childX(page.width, state.covered.value), 0)
                }
            }.then(underlay),
        ) {
            entry.Content()
        }
    }
}
