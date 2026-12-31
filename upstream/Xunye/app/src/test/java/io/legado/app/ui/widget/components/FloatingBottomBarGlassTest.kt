package io.legado.app.ui.widget.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.legado.app.domain.model.settings.AppUiConfiguration
import io.legado.app.domain.model.settings.ThemeSettings
import io.legado.app.ui.theme.AppTheme
import io.legado.app.ui.theme.ChromeSurfaceStyle
import io.legado.app.ui.theme.GlassReadiness
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.text.AppText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingBottomBarGlassTest {
    @Test
    fun mainNavigationSkipsBlurWhileWebButtonsRespectTheTheme() {
        for (radius in listOf(0, 8, 10)) {
            assertEquals(0.dp, floatingBarBlurRadius(persistentSelection = true, configuredRadius = radius))
            assertEquals(radius.dp, floatingBarBlurRadius(persistentSelection = false, configuredRadius = radius))
        }
    }

    @Test
    fun pressDragAndReselectKeepOneForegroundAndOneTouchTarget() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        val activity = controller.get()
        val decor = activity.window.decorView
        val config = AppUiConfiguration(
            theme = ThemeSettings(chromeSurfaceStyle = ChromeSurfaceStyle.LiquidGlass.storageValue)
        )
        val mounted = IntArray(3)
        val iconBounds = Array(3) { Rect.Zero }
        val selections = mutableListOf<Int>()
        val reselections = mutableListOf<Int>()
        var selected by mutableIntStateOf(0)
        var customIcons by mutableStateOf(false)
        var accent = Color.Unspecified
        var bounds = Rect.Zero
        val looper = shadowOf(Looper.getMainLooper())
        fun select(index: Int) {
            selections.add(index)
            selected = index
        }

        fun settle() {
            looper.idleFor(Duration.ofMillis(500))
            assertEquals(listOf(1, 1, 1), mounted.toList())
        }

        try {
            GlassReadiness.markReady()
            activity.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    AppTheme(config, applyBackground = false) {
                        accent = LegadoTheme.colorScheme.primary
                        Box(Modifier.fillMaxSize()) {
                            FloatingBottomBar(
                                modifier = Modifier.width(236.dp).onGloballyPositioned {
                                    bounds = it.boundsInWindow()
                                },
                                selectedIndex = { selected },
                                onSelected = { select(it) },
                                onReselected = { reselections.add(it) },
                                tabsCount = 3,
                                backdrop = rememberLayerBackdrop(),
                                isBlurEnabled = true,
                                hasCustomIcons = customIcons,
                            ) {
                                repeat(3) { index ->
                                    FloatingBottomBarItem(
                                        selected = selected == index,
                                        onClick = { select(index) },
                                    ) {
                                        // An invisible sampling copy also mounts this effect.
                                        DisposableEffect(index) {
                                            mounted[index]++
                                            onDispose { mounted[index]-- }
                                        }
                                        SymbolIcon(
                                            Symbols.Add, null,
                                            modifier = Modifier.onGloballyPositioned {
                                                iconBounds[index] = it.boundsInWindow()
                                            },
                                            tint = Color.Magenta,
                                        )
                                        if (selected == index) AppText("Tab $index")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            repeat(5) {
                looper.idleFor(Duration.ofMillis(32))
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                )
                decor.layout(0, 0, 1080, 1920)
            }
            settle()
            assertFalse(bounds.isEmpty)
            val frame = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            fun assertIconColor(index: Int, color: Color) {
                // The plus has a solid center. Its tint must come from the foreground itself.
                frame.eraseColor(android.graphics.Color.TRANSPARENT)
                decor.draw(Canvas(frame))
                assertFalse(iconBounds[index].isEmpty)
                val center = iconBounds[index].center
                assertEquals(color.toArgb(), frame.getPixel(center.x.toInt(), center.y.toInt()))
            }
            fun touch(down: Long, action: Int, index: Int) {
                val event = MotionEvent.obtain(
                    down, SystemClock.uptimeMillis(), action,
                    iconBounds[index].center.x, bounds.center.y, 0
                )
                try {
                    activity.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
                settle()
            }

            val drag = SystemClock.uptimeMillis()
            touch(drag, MotionEvent.ACTION_DOWN, 0)
            assertIconColor(0, accent)
            assertIconColor(1, Color.Magenta)
            touch(drag, MotionEvent.ACTION_MOVE, 1)
            touch(drag, MotionEvent.ACTION_UP, 1)
            assertEquals(listOf(1), selections)
            assertIconColor(1, accent)

            val tap = SystemClock.uptimeMillis()
            touch(tap, MotionEvent.ACTION_DOWN, 1)
            touch(tap, MotionEvent.ACTION_UP, 1)
            assertEquals(listOf(1), reselections)
            assertEquals(listOf(1), selections)
            customIcons = true
            settle()
            assertIconColor(1, Color.Magenta)

            val otherTab = SystemClock.uptimeMillis()
            touch(otherTab, MotionEvent.ACTION_DOWN, 2)
            touch(otherTab, MotionEvent.ACTION_UP, 2)
            assertEquals(listOf(1, 2), selections)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
