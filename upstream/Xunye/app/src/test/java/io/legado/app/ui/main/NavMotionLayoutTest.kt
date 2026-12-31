package io.legado.app.ui.main

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class NavMotionLayoutTest {
    @Test fun nativePushAndPop() = verifyMotion(overlay = false, stationary = false)
    @Test fun protectedPushAndPop() = verifyMotion(overlay = false, stationary = true)
    @Test fun nativeOverlayReopensWithItsParent() = verifyMotion(overlay = true, stationary = false)
    @Test fun overlayAboveWebDoesNotMoveParent() = verifyMotion(overlay = true, stationary = true)

    private fun verifyMotion(overlay: Boolean, stationary: Boolean) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        // Drive Compose explicitly. Robolectric can reset Choreographer between activities.
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Main.immediate + clock)
        val recomposer = Recomposer(scope.coroutineContext)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        var frameNanos = 0L
        val stack = mutableStateListOf<NavKey>(MainRouteHome)
        val strategy = SlideOverlaySceneStrategy { slideOverlayStillInStack(it, stack) }
        var parent: LayoutCoordinates? = null
        var child: LayoutCoordinates? = null
        var commits = 0

        val decor = activity.window.decorView
        val display = activity.resources.displayMetrics
        val w = display.widthPixels
        val h = display.heightPixels
        val canvas = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))

        fun frame() {
            Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idle()
            frameNanos += 16_000_000
            clock.sendFrame(frameNanos)
            Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, w, h)
            decor.draw(canvas)
        }

        fun drag(width: Int) {
            val back = activity.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.4f, BackEventCompat.EDGE_LEFT))
            repeat(4) { frame() }
            assertEquals(width * 0.4f, checkNotNull(child).positionInRoot().x, 1f)
            val expected = if (stationary) 0f else -width * 0.12f
            assertEquals(expected, checkNotNull(parent).positionInRoot().x, 1f)
        }

        fun checkSlide(entering: Boolean, width: Int) {
            var observedMotion = false
            val trace = mutableListOf<String>()
            repeat(30) {
                frame()
                val coords = listOf(parent, child).map {
                    it?.takeIf { page -> page.isAttached }?.positionInRoot()?.x
                }
                trace.add(coords.toString())
                val top = child?.takeIf { it.isAttached } ?: return@repeat
                val base = parent?.takeIf { it.isAttached } ?: return@repeat
                val x = top.positionInRoot().x
                if (x < width * 0.1f || x > width * 0.9f) return@repeat
                observedMotion = true
                assertEquals(width, top.size.width)
                assertEquals(width, base.size.width)
                val expected = if (stationary) 0f else (x - width) / 5f
                assertEquals("parent during slide $trace", expected, base.positionInRoot().x, 2f)
            }
            assertTrue("No intermediate frame, entering=$entering, width=$width, offsets=$trace", observedMotion)
            val shown = checkNotNull(if (entering) child else parent)
            assertTrue(shown.isAttached)
            assertEquals(0f, shown.positionInRoot().x, 0.5f)
        }

        try {
            activity.setContent(parent = recomposer) {
                NavDisplay(
                    backStack = stack,
                    sceneStrategies = listOf(strategy, SinglePaneSceneStrategy()),
                    transitionSpec = { NavMotion.push(this, stationary) },
                    popTransitionSpec = { NavMotion.pop(stationary) },
                    entryProvider = entryProvider {
                        entry<MainRouteHome>(metadata = metadata { put(HomeMotionKey, Unit) }) {
                            val motion = if (overlay && !stationary) strategy.homeMotion else Modifier
                            Box(motion.fillMaxSize().onGloballyPositioned { parent = it })
                        }
                        entry<MainRouteBrowserBookmarks>(
                            metadata = if (overlay) SlideOverlaySceneStrategy.slideOverlay {
                                commits++
                                stack.removeAt(stack.lastIndex)
                            } else emptyMap(),
                        ) {
                            Box(Modifier.fillMaxSize().onGloballyPositioned { child = it })
                        }
                    },
                )
            }
            repeat(8) { frame() }
            val width = checkNotNull(parent).size.width
            assertTrue(width > 0)
            repeat(2) { pass ->
                stack.add(MainRouteBrowserBookmarks)
                checkSlide(entering = true, width)
                if (overlay && pass == 1) {
                    drag(width)
                    activity.onBackPressedDispatcher.dispatchOnBackCancelled()
                    repeat(22) { frame() }
                    assertEquals(0, commits)
                    assertEquals(2, stack.size)
                    assertEquals(0f, checkNotNull(child).positionInRoot().x, 0.5f)
                    drag(width)
                    activity.onBackPressedDispatcher.onBackPressed()
                } else {
                    stack.removeAt(stack.lastIndex)
                }
                checkSlide(entering = false, width)
                assertTrue(child?.isAttached == false)
                assertEquals(1, stack.size)
                assertEquals(if (overlay && pass == 1) 1 else 0, commits)
            }
        } finally {
            controller.pause().stop().destroy()
            recomposer.cancel()
            scope.cancel()
        }
    }
}
