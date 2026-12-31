package io.legado.app.ui.widget.components.icon

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.VectorDrawable
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection.Ltr
import androidx.compose.ui.unit.LayoutDirection.Rtl
import io.legado.app.R
import io.legado.app.api.ShortCuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialSymbolTest {
    @Test
    fun everySymbolLoadsInComposeAndDrawsATintedAndroidVector() {
        val app = RuntimeEnvironment.getApplication()
        // Discover both states of every catalog entry, including future additions.
        val ids = Symbols::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == MaterialSymbol::class.java }
            .map { it.invoke(Symbols) as MaterialSymbol }
            .flatMap { listOf(it.outlined, it.filled) }
            .toSet()
        assertTrue("Missing entries in the symbol catalog", ids.size >= 355)

        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val pixels = IntArray(bitmap.width * bitmap.height)
        for (id in ids) {
            val name = app.resources.getResourceEntryName(id)
            val vector = ImageVector.vectorResource(app.theme, app.resources, id)
            assertEquals(name, 960f, vector.viewportWidth, 0f)
            assertEquals(name, 960f, vector.viewportHeight, 0f)
            assertTrue(name, vector.root.size > 0)

            val drawable = app.getDrawable(id)!!.mutate()
            assertTrue(name, drawable is VectorDrawable)
            drawable.setTint(Color.MAGENTA)
            drawable.setBounds(0, 0, bitmap.width, bitmap.height)
            bitmap.eraseColor(Color.TRANSPARENT)
            drawable.draw(canvas)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            assertTrue("Empty or untinted icon: $name", pixels.any { it == Color.MAGENTA })
            assertTrue("Missing transparent background: $name", pixels.any { it == Color.TRANSPARENT })
        }
    }

    @Test
    fun composeDrawsTheExpectedIconInEachSlotEvenAtDoubleFontScale() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val symbols = listOf(
                Symbols.Home, Symbols.Book, Symbols.Person, Symbols.Add,
                Symbols.ChevronRight, Symbols.Web, Symbols.Settings, Symbols.AutoAwesome,
            )
            val tint = 0xFFE5E1EB.toInt()
            val slot = 96
            val width = slot * symbols.size
            val height = slot * 2
            val view = ComposeView(activity)
            view.setContent {
                CompositionLocalProvider(LocalDensity provides Density(4f, fontScale = 2f)) {
                    Column {
                        for (selected in listOf(false, true)) {
                            Row {
                                for (symbol in symbols) {
                                    SymbolIcon(symbol, null, tint = ComposeColor(tint), filled = selected)
                                }
                            }
                        }
                    }
                }
            }
            activity.setContentView(view)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, width, height)
            val actual = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(actual))

            // Compare each slot with the corresponding Android drawable. Allow for antialiasing.
            val expected = Bitmap.createBitmap(slot, slot, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(expected)
            val drawn = IntArray(slot * slot)
            val reference = IntArray(slot * slot)
            for ((column, symbol) in symbols.withIndex()) {
                for ((row, id) in listOf(symbol.outlined, symbol.filled).withIndex()) {
                    expected.eraseColor(Color.TRANSPARENT)
                    activity.getDrawable(id)!!.mutate().apply {
                        setTint(tint)
                        setBounds(0, 0, slot, slot)
                        draw(canvas)
                    }
                    expected.getPixels(reference, 0, slot, 0, 0, slot, slot)
                    actual.getPixels(drawn, 0, slot, column * slot, row * slot, slot, slot)
                    val mismatches = drawn.indices.count {
                        (drawn[it] == tint) != (reference[it] == tint)
                    }
                    val name = activity.resources.getResourceEntryName(id)
                    assertTrue("Missing symbol $name", drawn.any { it == tint })
                    assertTrue("$name differs in $mismatches pixels", mismatches < drawn.size / 20)
                }
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun homeAndProfileUseTheExpectedSymbolsAndFillStates() {
        assertEquals(R.drawable.ms_home, Symbols.Home.drawable(false, Ltr))
        assertEquals(R.drawable.ms_home_filled, Symbols.Home.drawable(true, Ltr))
        assertEquals(R.drawable.ms_book, Symbols.Book.drawable(false, Ltr))
        assertEquals(R.drawable.ms_book_filled, Symbols.Book.drawable(true, Ltr))
        assertEquals(R.drawable.ms_person, Symbols.Person.drawable(false, Ltr))
        assertEquals(R.drawable.ms_person_filled, Symbols.Person.drawable(true, Ltr))
        assertEquals(R.drawable.ms_add, Symbols.Add.drawable(true, Ltr))
        assertEquals(R.drawable.ms_web, Symbols.Web.drawable(false, Ltr))
        assertEquals(R.drawable.ms_settings, Symbols.Settings.drawable(false, Ltr))
        assertEquals(R.drawable.ms_chevron_right, Symbols.ChevronRight.drawable(false, Ltr))
    }

    @Test
    fun rtlSwapsOnlyTheOriginalDirectionalPairs() {
        val pairs = listOf(
            Symbols.ArrowBack to Symbols.ArrowForwardIos,
            Symbols.NavigateBefore to Symbols.ArrowForward,
            Symbols.ArrowLeft to Symbols.ArrowRight,
            Symbols.KeyboardArrowLeft to Symbols.KeyboardArrowRight,
        )
        for ((back, forward) in pairs) {
            assertEquals(back.outlined, back.drawable(false, Ltr))
            assertEquals(forward.outlined, back.drawable(false, Rtl))
            assertEquals(back.filled, forward.drawable(true, Rtl))
        }
        assertEquals(R.drawable.ms_chevron_left, Symbols.ChevronRight.drawable(false, Rtl))
        assertEquals(R.drawable.ms_home_filled, Symbols.Home.drawable(true, Rtl))
        assertEquals(R.drawable.ms_search, Symbols.Search.drawable(false, Rtl))
    }

    @Test
    fun launcherIconsHaveCenteredTintedArtworkOnRoundedLightAndDarkBackgrounds() {
        val app = RuntimeEnvironment.getApplication()
        val shortcuts = listOf(Symbols.Bookmarks, Symbols.Add, Symbols.QrCodeScanner, Symbols.Book)
        for (night in listOf(false, true)) {
            val (bg, fg) = ShortCuts.shortcutPalette(night)
            assertNotEquals(bg, fg)
            for (symbol in shortcuts) {
                val bitmap = ShortCuts.shortcutBitmap(app, symbol, night)
                assertEquals(192, bitmap.width)
                assertEquals(192, bitmap.height)
                assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
                assertEquals(bg, bitmap.getPixel(96, 24))
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val ink = pixels.indices.filter { pixels[it] == fg }
                assertTrue(ink.isNotEmpty())
                assertTrue(ink.all { it % bitmap.width in 52..139 && it / bitmap.width in 52..139 })
            }
        }
    }
}
