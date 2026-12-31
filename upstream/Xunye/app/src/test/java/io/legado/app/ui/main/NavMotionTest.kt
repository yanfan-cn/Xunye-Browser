package io.legado.app.ui.main

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavMotionTest {
    @Test
    fun nativePageMovesOneFifthAsFarAsItsChildWithoutOvershooting() {
        assertEquals(280, NavMotion.PushMs)
        assertEquals(240, NavMotion.PopMs)
        assertEquals(0.24f, NavMotion.ParentDim, 0f)
        for (width in listOf(0, 360, 1080, 1441, 2560)) {
            assertEquals(width, NavMotion.childX(width, -0.1f))
            assertEquals(0, NavMotion.parentX(width, -0.1f))
            assertEquals(0, NavMotion.childX(width, 1.1f))
            assertEquals(-width / 5f, NavMotion.parentX(width, 1.1f).toFloat(), 0.51f)
            for (step in 0..100) {
                val covered = step / 100f
                val child = NavMotion.childX(width, covered)
                val parent = NavMotion.parentX(width, covered)
                assertEquals((width - child) * -0.2f, parent.toFloat(), 0.61f)
            }
        }
    }

    @Test
    fun folderSeekTracksFingerInBothDirections() {
        for (step in (0..100) + (100 downTo 0)) {
            val finger = step / 100f
            val fraction = NavMotion.seekFraction(finger)
            assertEquals(finger, FastOutSlowInEasing.transform(fraction), 0.001f)
        }
        assertEquals(0f, NavMotion.seekFraction(-1f))
        assertEquals(1f, NavMotion.seekFraction(2f))
    }

    @Test
    fun gestureCommitAndCancelOnlyAnimateTheRemainingDistance() {
        assertEquals(0, NavMotion.remainingMs(NavMotion.PopMs, -0.01f))
        assertEquals(60, NavMotion.remainingMs(NavMotion.PopMs, 0.25f))
        assertEquals(210, NavMotion.remainingMs(NavMotion.PushMs, 0.75f))
        assertEquals(240, NavMotion.remainingMs(NavMotion.PopMs, 1.1f))
    }

    @Test
    fun protectedParentHasNoEnterEffectAndChildStaysInFront() {
        assertEquals(EnterTransition.None, NavMotion.pop(stationary = true).targetContentEnter)
        assertTrue(NavMotion.pop(stationary = false).targetContentZIndex < 0f)
        assertTrue(NavMotion.pop(stationary = true).targetContentZIndex < 0f)
    }
}
