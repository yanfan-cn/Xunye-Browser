package io.legado.app.browser.engine

import android.content.res.Configuration
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

object BrowserTabPreviewSize {
    const val PHONE_WEB_WIDTH = 360
    const val TABLET_COLUMNS = 4
    private const val TABLET_MAX_WIDTH = 960
    private const val TABLET_MAX_PIXELS = 1_048_576

    fun aspect(tablet: Boolean, landscape: Boolean): Float = when {
        tablet && landscape -> 3f / 2f
        tablet -> 2f / 3f
        landscape -> 18f / 9f
        else -> 3f / 4f
    }

    fun tabletWidth(sourceWidth: Int, sourceHeight: Int, windowWidth: Int, landscape: Boolean): Int {
        require(sourceWidth > 0 && sourceHeight > 0)
        val cardWidth = windowWidth.coerceAtLeast(1).toDouble() / TABLET_COLUMNS
        val cardHeight = cardWidth / aspect(tablet = true, landscape = landscape)
        val widthForCrop = maxOf(cardWidth, cardHeight * sourceWidth / sourceHeight)
        val areaLimitedWidth = sqrt(TABLET_MAX_PIXELS.toDouble() * sourceWidth / sourceHeight).toInt()
        return minOf(
            ceil(widthForCrop).toInt().coerceAtLeast(PHONE_WEB_WIDTH),
            sourceWidth, TABLET_MAX_WIDTH, areaLimitedWidth.coerceAtLeast(1),
        )
    }

    fun tabletWidth(sourceWidth: Int, sourceHeight: Int, configuration: Configuration, density: Float): Int =
        tabletWidth(
            sourceWidth, sourceHeight,
            (configuration.screenWidthDp * density).roundToInt().takeIf { it > 0 } ?: sourceWidth,
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        )
}
