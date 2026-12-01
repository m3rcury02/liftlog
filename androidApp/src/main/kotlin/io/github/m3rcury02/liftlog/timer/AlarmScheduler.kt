package io.github.m3rcury02.liftlog.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.m3rcury02.liftlog.MainActivity

/**
 * Schedules the end of a rest with [AlarmManager.setAlarmClock], the API most robust against
 * Doze and phone makers' battery savers (SPEC 7.2). It needs the exact-alarm permission, which
 * Android 14+ leaves off by default.
 */
class AlarmScheduler(private val context: Context) {
    private val am: AlarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    /** Returns false if exact alarms aren't allowed (the caller then uses the fallback). */
    fun scheduleExact(endAtMs: Long): Boolean {
        if (!canScheduleExact()) return false
        return try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(endAtMs, showIntent()), alarmIntent())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Fallback backstop: an inexact alarm that may arrive late in Doze, used alongside the
     * fallback countdown service in case that service is killed.
     */
    fun scheduleBackstop(endAtMs: Long) {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMs, alarmIntent())
    }

    fun cancel() {
        am.cancel(alarmIntent())
    }

    private fun alarmIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQ_ALARM,
            Intent(context, RestAlarmReceiver::class.java).setAction(RestAlarmReceiver.ACTION_REST_OVER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** What the system opens when the user taps the alarm in the status bar or lock screen. */
    private fun showIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQ_SHOW,
            MainActivity.openNextSetIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val REQ_ALARM = 100
        const val REQ_SHOW = 101
    }
}
