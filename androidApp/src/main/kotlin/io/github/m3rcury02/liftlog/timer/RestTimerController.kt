package io.github.m3rcury02.liftlog.timer

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the end of the current rest will be detected. */
enum class TimerMode { EXACT_ALARM, FALLBACK_SERVICE }

/**
 * The one rest timer (SPEC 7). Every entry point — the app, notification actions, the alarm,
 * reboot — goes through here, and the state is written to [TimerStore] before anything is
 * scheduled, so a killed process never loses the end time.
 */
class RestTimerController(
    private val context: Context,
    private val store: TimerStore,
    private val prefs: TimerPrefs,
    private val scheduler: AlarmScheduler,
    private val notifications: TimerNotifications,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<RestTimer?> = _state.asStateFlow()

    private val _mode =
        MutableStateFlow(if (scheduler.canScheduleExact()) TimerMode.EXACT_ALARM else TimerMode.FALLBACK_SERVICE)
    val mode: StateFlow<TimerMode> = _mode.asStateFlow()

    /** Logging a set starts (or restarts) the timer. One timer at a time. */
    fun start(sec: Int, upNext: String?, dayId: String?) {
        stopAlert()
        commit(RestTimerMath.start(now(), sec, upNext, dayId))
    }

    fun adjust(deltaSec: Int) {
        val t = _state.value ?: return
        val next = RestTimerMath.adjust(t, now(), deltaSec)
        if (next == t) return
        if (!next.isOver(now())) stopAlert()
        commit(next)
    }

    /** Skip while running, Close after zero. */
    fun skip() {
        stopAlert()
        scheduler.cancel()
        stopFallbackService()
        notifications.cancelAll()
        save(null)
    }

    /** Recompute "up next" after a set is logged or corrected. */
    fun updateUpNext(upNext: String?) {
        val t = _state.value ?: return
        if (t.upNext == upNext) return
        val next = t.copy(upNext = upNext)
        save(next)
        if (!next.isOver(now())) showRunning(next)
    }

    /** The scheduled end arrived (exact alarm, backstop alarm or the fallback service). */
    fun onAlarm(fromFallbackService: Boolean = false): Boolean {
        val t = store.load()
        _state.value = t
        if (t == null) return false
        if (!RestTimerMath.shouldAlert(t, now())) {
            if (RestTimerMath.needsSchedule(t, now())) schedule(t)
            return false
        }
        val alerted = t.copy(alerted = true)
        save(alerted)
        notifications.cancelCountdown()
        if (fromFallbackService) return true // that service plays the alert itself
        startAlertService(alerted)
        return true
    }

    /** Stop the sound and vibration; the "Rest over" bar stays until closed. */
    fun dismissAlert() {
        stopAlert()
        val t = _state.value
        if (t != null && t.isOver(now())) notifications.showRestOver(t)
    }

    /** After reboot, clock change, app update or permission change: bring back a future timer only. */
    fun reschedule() {
        _mode.value = if (scheduler.canScheduleExact()) TimerMode.EXACT_ALARM else TimerMode.FALLBACK_SERVICE
        val t = store.load()
        _state.value = t
        when {
            t == null -> Unit
            RestTimerMath.needsSchedule(t, now()) -> schedule(t)
            t.isStale(now()) || !t.alerted -> skip() // ended while the phone was off: nothing to ring for
        }
    }

    /** Called when the app comes to the front: re-check the permission and drop a stale timer. */
    fun refresh() {
        _mode.value = if (scheduler.canScheduleExact()) TimerMode.EXACT_ALARM else TimerMode.FALLBACK_SERVICE
        val t = store.load()
        _state.value = t
        if (t != null && t.isStale(now())) skip()
        // Permission granted while away: move a running timer from the fallback to an exact alarm.
        if (t != null && RestTimerMath.needsSchedule(t, now())) schedule(t)
    }

    private fun commit(t: RestTimer) {
        save(t)
        if (t.isOver(now())) {
            // −15 took it to zero: ring now.
            scheduler.cancel()
            onAlarm()
        } else {
            schedule(t)
        }
    }

    private fun schedule(t: RestTimer) {
        notifications.cancelAll()
        if (scheduler.scheduleExact(t.endAtMs)) {
            _mode.value = TimerMode.EXACT_ALARM
            stopFallbackService()
            showRunning(t)
        } else {
            _mode.value = TimerMode.FALLBACK_SERVICE
            scheduler.scheduleBackstop(t.endAtMs)
            startFallbackService()
        }
    }

    private fun showRunning(t: RestTimer) {
        if (_mode.value == TimerMode.FALLBACK_SERVICE) {
            startFallbackService() // refreshes its notification
        } else {
            notifications.showCountdown(t)
        }
    }

    private fun save(t: RestTimer?) {
        store.save(t)
        _state.value = t
    }

    private fun startAlertService(t: RestTimer) {
        val intent = Intent(context, RestAlertService::class.java).setAction(RestAlertService.ACTION_START)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: IllegalStateException) {
            // Not allowed to start a foreground service right now (ForegroundServiceStartNotAllowedException,
            // e.g. an inexact backstop alarm in the background). Let the notification channel ring instead.
            notifications.showRestOverWithChannelSound(t)
        }
    }

    private fun stopAlert() {
        if (RestAlertService.running) {
            context.startService(Intent(context, RestAlertService::class.java).setAction(RestAlertService.ACTION_STOP))
        }
        FallbackCountdownService.stopAlertIfPlaying()
    }

    private fun startFallbackService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, FallbackCountdownService::class.java))
        } catch (_: IllegalStateException) {
            // Can't start from the background; the backstop alarm still fires (late, at worst).
        }
    }

    private fun stopFallbackService() {
        if (FallbackCountdownService.running) {
            context.stopService(Intent(context, FallbackCountdownService::class.java))
        }
    }

    internal fun prefs(): TimerPrefs = prefs
}
