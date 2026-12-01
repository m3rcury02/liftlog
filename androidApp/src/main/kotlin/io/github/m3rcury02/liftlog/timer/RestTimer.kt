package io.github.m3rcury02.liftlog.timer

import kotlin.math.max

/**
 * One running rest timer. The end is an absolute wall-clock time (epoch ms), so killing the
 * process or rotating the screen never changes it (SPEC 7.1).
 */
data class RestTimer(
    val endAtMs: Long,
    val totalSec: Int,
    /** "Leg press · set 2", shown in the notification and the rest bar. */
    val upNext: String? = null,
    /** The day the timer was started on, so "up next" can be recomputed. */
    val dayId: String? = null,
    /** The alert for this end time has already played (or is playing). */
    val alerted: Boolean = false,
) {
    fun isOver(nowMs: Long): Boolean = nowMs >= endAtMs

    /** Whole seconds left, rounded up, as the countdown shows them. */
    fun secondsLeft(nowMs: Long): Int = if (isOver(nowMs)) 0 else ((endAtMs - nowMs + 999) / 1000).toInt()

    /** Whole seconds since the end, for the "+0:12" read-out after zero. */
    fun secondsOver(nowMs: Long): Int = if (isOver(nowMs)) ((nowMs - endAtMs) / 1000).toInt() else 0

    /** Share of the rest still to go, 1 → 0, for the progress bar. */
    fun fractionLeft(nowMs: Long): Float =
        if (isOver(nowMs)) 0f else ((endAtMs - nowMs).toFloat() / (totalSec * 1000f)).coerceIn(0f, 1f)

    /** The rest bar closes itself this long after zero (prototype: OVER_MAX_MS). */
    fun isStale(nowMs: Long): Boolean = nowMs - endAtMs > STALE_AFTER_MS

    companion object {
        const val STALE_AFTER_MS = 5 * 60 * 1000L
        const val ALERT_MAX_MS = 30 * 1000L
        const val MAX_SEC = 3600
    }
}

/** The timer's time maths, kept free of Android so it can be tested on the JVM. */
object RestTimerMath {
    fun start(nowMs: Long, sec: Int, upNext: String?, dayId: String?): RestTimer {
        val s = sec.coerceIn(1, RestTimer.MAX_SEC)
        return RestTimer(endAtMs = nowMs + s * 1000L, totalSec = s, upNext = upNext, dayId = dayId)
    }

    /**
     * −15 / +15 (prototype `adjustRest`). While running, moves the end (never into the past).
     * After zero, a minus does nothing and a plus starts a fresh rest of that length from now.
     */
    fun adjust(t: RestTimer, nowMs: Long, deltaSec: Int): RestTimer {
        if (t.isOver(nowMs)) {
            if (deltaSec <= 0) return t
            return t.copy(endAtMs = nowMs + deltaSec * 1000L, totalSec = deltaSec, alerted = false)
        }
        return t.copy(
            endAtMs = max(nowMs, t.endAtMs + deltaSec * 1000L),
            totalSec = max(1, t.totalSec + deltaSec),
        )
    }

    /** After a reboot or clock change, only a timer that still ends in the future comes back (SPEC 7.2). */
    fun needsSchedule(t: RestTimer?, nowMs: Long): Boolean = t != null && !t.alerted && t.endAtMs > nowMs

    /** An alarm that fires for a timer that's due and hasn't alerted yet should alert now. */
    fun shouldAlert(t: RestTimer?, nowMs: Long): Boolean =
        t != null && !t.alerted && nowMs + EARLY_TOLERANCE_MS >= t.endAtMs && !t.isStale(nowMs)

    /** Alarms can arrive a moment early; anything sooner than this before the end is rescheduled. */
    const val EARLY_TOLERANCE_MS = 1000L

    fun clock(sec: Int): String {
        val s = max(0, sec)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}
