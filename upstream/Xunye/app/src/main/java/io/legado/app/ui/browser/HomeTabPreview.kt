package io.legado.app.ui.browser

import android.graphics.Bitmap
import android.graphics.Rect as PixelRect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import io.legado.app.browser.engine.BrowserFormFactor
import io.legado.app.browser.engine.BrowserTabManager
import io.legado.app.browser.engine.BrowserTabPreviewSize
import kotlin.math.roundToInt

internal class HomeTabPreview {
    var coordinates: LayoutCoordinates? = null
    private var pending = false

    fun open(window: Window?, openTabs: () -> Unit) {
        if (pending) return
        val tab = BrowserTabManager.activeTab()
        val bounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
        if (window == null || tab == null || tab.incognito ||
            !tab.url.isNullOrBlank() || bounds == null || bounds.isEmpty
        ) {
            openTabs()
            return
        }

        val area = PixelRect(bounds.left.roundToInt(), bounds.top.roundToInt(),
            bounds.right.roundToInt(), bounds.bottom.roundToInt())
        if (area.isEmpty) {
            openTabs()
            return
        }
        val resources = window.context.resources
        val configuration = resources.configuration
        val tablet = BrowserFormFactor.isTablet(configuration)
        val scale = if (tablet) {
            BrowserTabPreviewSize.tabletWidth(
                area.width(), area.height(), configuration, resources.displayMetrics.density,
            ).toFloat() / area.width()
        } else minOf(1f, 640f / maxOf(area.width(), area.height()))
        val width = (area.width() * scale).roundToInt().coerceAtLeast(1)
        val height = if (tablet) (area.height().toLong() * width / area.width()).toInt()
            else (area.height() * scale).roundToInt()
        val bitmap = Bitmap.createBitmap(width, height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        pending = true
        try {
            PixelCopy.request(window, area, bitmap, { result ->
                pending = false
                val current = BrowserTabManager.activeTab()
                if (coordinates?.isAttached == true && current?.id == tab.id &&
                    !current.incognito && current.url.isNullOrBlank()
                ) {
                    if (result == PixelCopy.SUCCESS) {
                        HomePreviews.put(tab.id, bitmap, bounds)
                    } else bitmap.recycle()
                    openTabs()
                } else bitmap.recycle()
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            pending = false
            bitmap.recycle()
            openTabs()
        }
    }
}

internal object HomePreviews {
    data class Preview(val bitmap: Bitmap, val bounds: Rect)
    private val entries = LinkedHashMap<String, Preview>(8, .75f, true)

    fun put(id: String, bitmap: Bitmap, bounds: Rect) {
        entries[id] = Preview(bitmap, bounds)
        if (entries.size > 4) entries.remove(entries.keys.first())
    }

    fun get(id: String): Preview? = entries[id]
}
