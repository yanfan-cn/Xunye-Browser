package io.legado.app.ui.book.manga

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import io.legado.app.R
import io.legado.app.ui.controlsNamed
import io.legado.app.ui.setTestControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MangaReaderMenuTest {
    @Test
    fun tabletSurfaceUsesSeventyPercentWithoutSubtractingPhoneMargins() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val root = activity.window.decorView
            var pageWidth = 0
            val observed = mutableMapOf<Pair<Boolean, Boolean>, Pair<Float, Int>>()
            val frames = activity.setTestControls {
                Box(Modifier.fillMaxSize().onGloballyPositioned { pageWidth = it.size.width }) {
                    for (tablet in listOf(true, false)) {
                        for (floating in listOf(true, false)) {
                            Box(
                                Modifier.align(Alignment.BottomCenter)
                                    .mangaBottomBarFrame(tablet, floating)
                                    .height(40.dp),
                            ) {
                                // Measure inside the padding, not the outer layout node.
                                Box(Modifier.fillMaxSize().onGloballyPositioned {
                                    observed[tablet to floating] = it.boundsInRoot().left to it.size.width
                                })
                            }
                        }
                    }
                }
            }
            frames.layout(root)
            assertTrue(pageWidth > 0)
            assertEquals(4, observed.size)
            for ((style, bounds) in observed) {
                val (tablet, floating) = style
                val (left, width) = bounds
                val margin = when {
                    tablet -> pageWidth * 0.15f
                    floating -> 16f * activity.resources.displayMetrics.density
                    else -> 0f
                }
                assertEquals(style.toString(), margin, left, 1f)
                assertEquals(style.toString(), pageWidth - 2 * margin, width.toFloat(), 1f)
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun refreshIsDirectAndEyeButtonSelectsAndOpensTheSharedSettings() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val root = activity.window.decorView
            val intents = mutableListOf<MangaReaderIntent>()
            var state by mutableStateOf(MangaReaderUiState(menuVisible = true))
            val frames = activity.setTestControls {
                Box(Modifier.fillMaxSize()) {
                    MangaReaderMenu(state, onIntent = { intents.add(it) })
                }
            }
            frames.layout(root)
            fun button(id: Int) = root.controlsNamed(activity.getString(id)).single()
            assertTrue(root.controlsNamed(activity.getString(R.string.more_actions)).isEmpty())
            button(R.string.refresh)[SemanticsActions.OnClick].action!!.invoke()
            assertFalse(button(R.string.eye_protection)[SemanticsProperties.Selected])
            button(R.string.eye_protection)[SemanticsActions.OnClick].action!!.invoke()
            state = state.copy(eyeProtection = state.eyeProtection.copy(enabled = true))
            frames.layout(root)
            assertTrue(button(R.string.eye_protection)[SemanticsProperties.Selected])
            button(R.string.eye_protection)[SemanticsActions.OnLongClick].action!!.invoke()
            assertEquals(
                listOf(
                    MangaReaderIntent.RefreshChapter,
                    MangaReaderIntent.ToggleEyeProtection,
                    MangaReaderIntent.OpenEyeProtection,
                ),
                intents,
            )
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
