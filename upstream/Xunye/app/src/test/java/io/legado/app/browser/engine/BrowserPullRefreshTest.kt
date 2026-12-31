package io.legado.app.browser.engine

import android.app.Application
import android.view.MotionEvent
import android.view.MotionEvent.ACTION_CANCEL
import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_MOVE
import android.view.MotionEvent.ACTION_POINTER_DOWN
import android.view.MotionEvent.ACTION_UP
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserPullRefreshTest {
    private val gesture = BrowserPullRefresh(slop = 8f, threshold = 80f, longPressMs = 500)
    private val top = BrowserScrollMetrics("https://example.org", 0, 100, 0, false)

    private fun send(action: Int, dy: Int = 0, dx: Int = 0, time: Long = 90, eligible: Boolean = true): Boolean {
        val event = MotionEvent.obtain(0L, time, action, 50f + dx, 100f + dy, 0)
        return try {
            gesture.onTouch(event, eligible)
        } finally {
            event.recycle()
        }
    }

    @Test
    fun onlyReleaseAfterAPullCanRefreshAndEachDragFiresOnce() {
        assertFalse(send(ACTION_DOWN))
        assertFalse(send(ACTION_MOVE, 48))
        assertEquals(0.5f, gesture.progress, 0f)
        assertFalse(send(ACTION_MOVE, 160))
        assertEquals(1f, gesture.progress, 0f)
        assertTrue(send(ACTION_UP, 88))
        assertEquals(0f, gesture.progress, 0f)
        assertFalse(send(ACTION_UP, 88))
        send(ACTION_DOWN)
        assertFalse(send(ACTION_UP, 160))
    }

    @Test
    fun shortAndRetractedPullsDoNotRefresh() {
        for (distance in listOf(30, 88, 140)) {
            send(ACTION_DOWN)
            send(ACTION_MOVE, distance)
            assertFalse(send(ACTION_UP, 87))
        }
    }

    @Test
    fun incompatibleGesturesCannotResumeDuringTheSameTouch() {
        val interrupts = listOf<() -> Unit>(
            { send(ACTION_MOVE, 1, dx = 40) },
            { send(ACTION_MOVE, -18) },
            { send(ACTION_MOVE, 2, time = 510) },
            { send(ACTION_POINTER_DOWN) },
            { send(ACTION_CANCEL) },
            { send(ACTION_MOVE, 64, eligible = false) },
            { gesture.onScroll(top.copy(y = 45)) },
            { gesture.onScroll(top.copy(blocksPull = true)) },
            { gesture.onScroll(top.copy(leaving = true)) },
            { gesture.resetPage() },
        )
        for (interrupt in interrupts) {
            send(ACTION_DOWN)
            interrupt()
            gesture.onScroll(top)
            send(ACTION_MOVE, 135)
            assertEquals(0f, gesture.progress, 0f)
            assertFalse(send(ACTION_UP, 135))
        }
    }

    @Test
    fun reachingTheTopMidDragOrBecomingEligibleRequiresANewDown() {
        gesture.onScroll(top.copy(y = 5))
        send(ACTION_DOWN)
        gesture.onScroll(top)
        send(ACTION_MOVE, 125)
        assertFalse(send(ACTION_UP, 125))
        send(ACTION_DOWN, eligible = false)
        send(ACTION_MOVE, 125)
        assertFalse(send(ACTION_UP, 125))
        send(ACTION_DOWN)
        send(ACTION_MOVE, 125)
        assertFalse(send(ACTION_UP, 125, eligible = false))
    }

    @Test
    fun observingTheWebContainerLeavesTheChildEventSequenceIntact() {
        val context = RuntimeEnvironment.getApplication()
        val childEvents = mutableListOf<Int>()
        var refreshes = 0
        val parent = BrowserPageContainer(context)
        parent.addView(object : View(context) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                childEvents += event.actionMasked
                return true
            }
        })
        val size = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
        parent.measure(size, size)
        parent.layout(0, 0, 400, 400)
        parent.onPageTouch = { if (gesture.onTouch(it, true)) refreshes++ }
        val actions = listOf(ACTION_DOWN, ACTION_MOVE, ACTION_UP, ACTION_DOWN, ACTION_MOVE, ACTION_CANCEL)
        actions.forEachIndexed { i, action ->
            val y = if (action == ACTION_DOWN) 10f else 160f
            val event = MotionEvent.obtain(0, i * 40L, action, 40f, y, 0)
            try {
                parent.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
        assertEquals(actions, childEvents)
        assertEquals(1, refreshes)
        assertEquals(0f, gesture.progress, 0f)
    }
}
