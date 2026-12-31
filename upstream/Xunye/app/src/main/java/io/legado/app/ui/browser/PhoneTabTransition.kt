package io.legado.app.ui.browser

import android.graphics.Bitmap
import android.graphics.Rect as ViewRect
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.legado.app.browser.engine.BrowserSessionHolder
import io.legado.app.browser.engine.BrowserTab
import io.legado.app.browser.engine.BrowserTabManager
import io.legado.app.browser.engine.BrowserTabThumbnailStore
import io.legado.app.ui.main.MainNavigator
import io.legado.app.ui.main.NavMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class TabPositions {
    var root: LayoutCoordinates? = null
    val cards = mutableMapOf<String, LayoutCoordinates>()

    fun bounds(id: String): Rect? {
        val parent = root?.takeIf { it.isAttached } ?: return null
        val child = cards[id]?.takeIf { it.isAttached } ?: return null
        val visible = parent.localBoundingBoxOf(child)
        val full = parent.localBoundingBoxOf(child, clipBounds = false)
        return full.takeIf { !it.isEmpty && visible.width >= it.width - 1 &&
            visible.height >= it.height - 1 }
    }
}

internal val LocalTabTransition = staticCompositionLocalOf<TabPositions?> { null }

internal fun canAnimateTab(tab: BrowserTab?, openingCard: Boolean = false): Boolean =
    tab != null && !tab.incognito && !tab.url.isNullOrBlank() && (openingCard || !tab.showHome)

private fun snapshot(tab: BrowserTab?, openingCard: Boolean = false): Bitmap? {
    if (tab == null || tab.incognito) return null
    return when {
        tab.url.isNullOrBlank() -> HomePreviews.get(tab.id)?.bitmap
        canAnimateTab(tab, openingCard) -> BrowserTabThumbnailStore.peek(tab.id)
        else -> null
    }
}

internal fun tabPreviewScale(bitmap: Size, frame: Rect, viewport: Rect, cardFraction: Float): Float {
    val widthScale = frame.width / bitmap.width
    val heightScale = frame.height / bitmap.height
    val cover = maxOf(widthScale, heightScale)
    val fit = minOf(widthScale, heightScale)
    val viewportFit = minOf(viewport.width / bitmap.width, viewport.height / bitmap.height)
    return minOf(viewportFit, fit + (cover - fit) * cardFraction)
}

// Only the bitmap moves. Keep the grid and native browser at their own measured sizes.
@Composable
internal fun PhoneTabTransition(
    onBack: () -> Unit,
    onOpen: () -> Unit,
    content: @Composable (() -> Unit, (BrowserTab) -> Unit, () -> Unit) -> Unit,
) {
    val positions = remember { TabPositions() }
    val scope = rememberCoroutineScope()
    val initial = remember { BrowserTabManager.activeTab() }
    val progress = remember { Animatable(0f) }
    var image by remember { mutableStateOf(snapshot(initial)) }
    var viewport by remember { mutableStateOf(Rect.Zero) }
    var card by remember { mutableStateOf(Rect.Zero) }
    var closingAll by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var animation by remember { mutableStateOf<Job?>(null) }

    fun webBounds(tabId: String?): Rect? {
        val root = positions.root?.takeIf { it.isAttached } ?: return null
        val host = BrowserSessionHolder.activeHostFor(tabId ?: return null) ?: return null
        if (!host.isAttachedToWindow || !host.isLaidOut || host.isLayoutRequested) return null
        val visible = ViewRect()
        if (!host.getLocalVisibleRect(visible)) return null
        val xy = IntArray(2)
        host.getLocationInWindow(xy)
        val origin = Offset(xy[0].toFloat(), xy[1].toFloat()) - root.positionInWindow()
        val rootBounds = Rect(Offset.Zero, Size(root.size.width.toFloat(), root.size.height.toFloat()))
        return Rect(visible.left.toFloat(), visible.top.toFloat(),
            visible.right.toFloat(), visible.bottom.toFloat())
            .translate(origin).intersect(rootBounds).takeUnless { it.isEmpty }
    }

    suspend fun awaitWebBounds(tabId: String): Rect? = withTimeoutOrNull(120L) {
        var previous: Rect? = null
        var settled: Rect? = null
        while (settled == null) {
            withFrameNanos { }
            val current = webBounds(tabId)
            if (current != null && current == previous) settled = current
            previous = current
        }
        settled
    }

    fun prepare(tab: BrowserTab?, webViewport: Rect?, openingCard: Boolean = false) {
        val target = tab?.let { positions.bounds(it.id) }
        val root = positions.root?.takeIf { it.isAttached }
        val home = tab?.takeIf { !it.incognito && it.url.isNullOrBlank() }
            ?.let { HomePreviews.get(it.id) }
        val destination = if (home != null && root != null) {
            home.bounds.translate(-root.positionInWindow())
        } else {
            webViewport
        }
        image = if (target != null && destination != null) {
            card = target
            viewport = destination
            snapshot(tab, openingCard)
        } else null
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (exiting) return@LaunchedEffect
        prepare(initial, webBounds(initial?.id))
        animation = scope.launch {
            progress.animateTo(1f, NavMotion.timing(if (image == null) NavMotion.TabFadeMs else NavMotion.PushMs))
            image = null
        }
    }

    fun startExit(tab: BrowserTab?, openingCard: Boolean = false) {
        exiting = true
        animation?.cancel()
        if (openingCard) image = null else prepare(tab, webBounds(tab?.id))
    }

    suspend fun finish(selected: BrowserTab?) {
        if (selected != null) {
            BrowserTabManager.switchTo(selected.id)
            // Keep the grid in place until the selected host has a stable endpoint.
            val readyViewport = if (canAnimateTab(selected, openingCard = true) &&
                snapshot(selected, openingCard = true) != null
            ) awaitWebBounds(selected.id) else null
            prepare(selected, readyViewport, openingCard = true)
        }
        val duration = when {
            closingAll -> NavMotion.CloseAllTabsMs
            image == null -> NavMotion.TabFadeMs
            else -> NavMotion.PopMs
        }
        progress.animateTo(0f, NavMotion.timing(NavMotion.remainingMs(duration, progress.value)))
        MainNavigator.resetBackNavigationGuard()
        onBack()
        if (selected != null) onOpen()
    }

    fun close(selected: BrowserTab?) {
        if (exiting) return
        startExit(selected ?: BrowserTabManager.activeTab(), openingCard = selected != null)
        scope.launch { finish(selected) }
    }

    fun closeAll() {
        if (exiting) return
        exiting = true
        closingAll = true
        animation?.cancel()
        image = null
        scope.launch {
            progress.snapTo(1f)
            finish(null)
        }
    }

    val exitOffset = with(LocalDensity.current) { 24.dp.toPx() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { positions.root = it }) {
        // The grid fades independently. The browser beneath stays at its measured size.
        Box(Modifier.fillMaxSize().layout { measurable, constraints ->
            val grid = measurable.measure(constraints)
            layout(grid.width, grid.height) {
                val y = if (closingAll) exitOffset * (1f - progress.value) else 0f
                grid.place(0, y.roundToInt())
            }
        }.graphicsLayer {
            // This layer contains only the grid, which opts out of glass and content sampling.
            alpha = progress.value
            compositingStrategy = if (alpha < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }) {
            CompositionLocalProvider(LocalTabTransition provides positions) {
                content({ close(null) }, { close(it) }, { closeAll() })
            }
        }
        PredictiveBackHandler { events ->
            if (exiting) {
                events.collect {}
                return@PredictiveBackHandler
            }
            startExit(BrowserTabManager.activeTab())
            val start = progress.value
            try {
                events.collect { event ->
                    progress.snapTo(start * (1f - event.progress.coerceIn(0f, 1f)))
                }
            } catch (cancelled: CancellationException) {
                animation = scope.launch {
                    progress.animateTo(1f, NavMotion.timing(NavMotion.remainingMs(NavMotion.PopMs, 1f - progress.value)))
                    image = null
                    exiting = false
                }
                throw cancelled
            }
            finish(null)
        }
        if (exiting || image != null) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        .changes.forEach { it.consume() }
                }
            })
        }
        val bitmap = image
        if (bitmap != null && !viewport.isEmpty && !card.isEmpty) {
            val preview = remember(bitmap) { bitmap.asImageBitmap() }
            val path = remember { Path() }
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) {
                val fraction = progress.value
                val rect = lerp(viewport, card, fraction)
                if (rect.isEmpty || bitmap.isRecycled) return@Canvas
                path.reset()
                path.addRoundRect(RoundRect(rect, CornerRadius(BrowserUiTokens.SpaceLg.toPx() * fraction)))
                val scale = tabPreviewScale(
                    Size(preview.width.toFloat(), preview.height.toFloat()), rect, viewport, fraction,
                )
                val width = (preview.width * scale).roundToInt().coerceAtLeast(1)
                val height = (preview.height * scale).roundToInt().coerceAtLeast(1)
                val alpha = (fraction / 0.18f).coerceIn(0f, 1f)
                clipPath(path) {
                    drawImage(preview, dstOffset = IntOffset(
                        (rect.center.x - width / 2f).roundToInt(),
                        (rect.center.y - height / 2f).roundToInt(),
                    ), dstSize = IntSize(width, height), alpha = alpha)
                }
            }
        }
    }
}
