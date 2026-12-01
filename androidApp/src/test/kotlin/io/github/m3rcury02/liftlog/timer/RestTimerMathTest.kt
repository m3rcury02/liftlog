package io.github.m3rcury02.liftlog.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerMathTest {
    private val t0 = 1_000_000L

    @Test
    fun startStoresAnAbsoluteEnd() {
        val t = RestTimerMath.start(t0, 90, "Leg press · set 2", "C")
        assertEquals(t0 + 90_000, t.endAtMs)
        assertEquals(90, t.totalSec)
        assertEquals(90, t.secondsLeft(t0))
        assertEquals(89, t.secondsLeft(t0 + 1_000))
        assertEquals(1, t.secondsLeft(t0 + 89_500)) // rounds up, never shows 0 early
    }

    @Test
    fun minusAndPlusMoveTheEndWhileRunning() {
        val t = RestTimerMath.start(t0, 90, null, null)
        val minus = RestTimerMath.adjust(t, t0 + 10_000, -15)
        assertEquals(t0 + 75_000, minus.endAtMs)
        assertEquals(75, minus.totalSec)
        val plus = RestTimerMath.adjust(t, t0 + 10_000, 15)
        assertEquals(t0 + 105_000, plus.endAtMs)
    }

    @Test
    fun minusNeverGoesIntoThePast() {
        val t = RestTimerMath.start(t0, 30, null, null)
        val m = RestTimerMath.adjust(t, t0 + 20_000, -15)
        assertEquals(t0 + 20_000, m.endAtMs)
        assertTrue(m.isOver(t0 + 20_000))
    }

    @Test
    fun afterZeroMinusDoesNothingAndPlusRestartsFromNow() {
        val t = RestTimerMath.start(t0, 30, null, null).copy(alerted = true)
        val now = t0 + 40_000
        assertSame(t, RestTimerMath.adjust(t, now, -15))
        val p = RestTimerMath.adjust(t, now, 15)
        assertEquals(now + 15_000, p.endAtMs)
        assertEquals(15, p.totalSec)
        assertFalse(p.alerted)
    }

    @Test
    fun rescheduleOnlyWhenTheEndIsStillAhead() {
        val t = RestTimerMath.start(t0, 90, null, null)
        assertTrue(RestTimerMath.needsSchedule(t, t0 + 60_000))
        assertFalse(RestTimerMath.needsSchedule(t, t0 + 91_000))
        assertFalse(RestTimerMath.needsSchedule(null, t0))
        assertFalse(RestTimerMath.needsSchedule(t.copy(alerted = true), t0))
    }

    @Test
    fun alertsOnceAndNotForAStaleTimer() {
        val t = RestTimerMath.start(t0, 90, null, null)
        assertFalse(RestTimerMath.shouldAlert(t, t0 + 80_000))
        assertTrue(RestTimerMath.shouldAlert(t, t0 + 89_500)) // a moment early is fine
        assertTrue(RestTimerMath.shouldAlert(t, t0 + 95_000))
        assertFalse(RestTimerMath.shouldAlert(t.copy(alerted = true), t0 + 95_000))
        assertFalse(RestTimerMath.shouldAlert(t, t0 + 90_000 + RestTimer.STALE_AFTER_MS + 1))
    }

    @Test
    fun overrunAndProgress() {
        val t = RestTimerMath.start(t0, 60, null, null)
        assertEquals(0.5f, t.fractionLeft(t0 + 30_000), 0.001f)
        assertEquals(12, t.secondsOver(t0 + 72_000))
        assertEquals("1:30", RestTimerMath.clock(90))
    }
}
