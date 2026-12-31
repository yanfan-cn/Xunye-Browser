package io.legado.app.browser.engine

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/** SPEC-339. The child keeps its entire event stream, including the original UP/CANCEL. */
internal class BrowserPageContainer(context: Context) : FrameLayout(context) {
    var onPageTouch: ((MotionEvent) -> Unit)? = null

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(event)
        if (handled || event.actionMasked == MotionEvent.ACTION_CANCEL) onPageTouch?.invoke(event)
        return handled
    }
}

internal class BrowserPullRefresh(
    private val slop: Float,
    private val threshold: Float,
    private val longPressMs: Long,
) {
    constructor(context: Context) : this(
        ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        80f * context.resources.displayMetrics.density,
        ViewConfiguration.getLongPressTimeout().toLong(),
    )

    var progress by mutableFloatStateOf(0f)
        private set
    private var pageAtTop = true
    private var tracking = false
    private var pulling = false
    private var startX = 0f
    private var startY = 0f

    fun cancel() {
        tracking = false
        pulling = false
        progress = 0f
    }

    fun resetPage() {
        cancel()
        pageAtTop = true
    }

    fun onScroll(metrics: BrowserScrollMetrics) {
        pageAtTop = metrics.y == 0
        if (!pageAtTop || metrics.leaving || metrics.blocksPull) cancel()
    }

    /** A refresh can only originate from a native, single-finger UP belonging to a tracked drag. */
    fun onTouch(event: MotionEvent, eligible: Boolean): Boolean {
        if (!eligible || !pageAtTop || event.pointerCount != 1 ||
            event.getToolType(0) !in MotionEvent.TOOL_TYPE_UNKNOWN..MotionEvent.TOOL_TYPE_FINGER
        ) {
            cancel()
            return false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancel()
                startX = event.x
                startY = event.y
                tracking = true
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (!tracking) return false
                val dx = abs(event.x - startX)
                val dy = event.y - startY
                if (!pulling && event.eventTime - event.downTime >= longPressMs) {
                    cancel()
                    return false
                }
                if (dx > slop && dx * 1.25f >= dy || dy < -slop) {
                    cancel()
                    return false
                }
                val distance = dy - slop
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    val refresh = pulling && distance >= threshold
                    cancel()
                    return refresh
                }
                if (distance > 0f) pulling = true
                progress = (distance / threshold).coerceIn(0f, 1f)
            }
            else -> cancel()
        }
        return false
    }
}
