package io.github.m3rcury02.liftlog.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.m3rcury02.liftlog.LiftLogApp

private val Context.timer: RestTimerController
    get() = (applicationContext as LiftLogApp).container.timer

/** The exact alarm (or the fallback's backstop alarm) for the end of a rest. */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REST_OVER) context.timer.onAlarm()
    }

    companion object {
        const val ACTION_REST_OVER = "io.github.m3rcury02.liftlog.action.REST_OVER"
    }
}

/** −15 s, +15 s, Skip and Stop from the notifications (SPEC 7.1). */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = context.timer
        when (intent.action) {
            ACTION_MINUS -> timer.adjust(-15)
            ACTION_PLUS -> timer.adjust(15)
            ACTION_SKIP -> timer.skip()
            ACTION_DISMISS -> timer.dismissAlert()
        }
    }

    companion object {
        const val ACTION_MINUS = "io.github.m3rcury02.liftlog.action.REST_MINUS"
        const val ACTION_PLUS = "io.github.m3rcury02.liftlog.action.REST_PLUS"
        const val ACTION_SKIP = "io.github.m3rcury02.liftlog.action.REST_SKIP"
        const val ACTION_DISMISS = "io.github.m3rcury02.liftlog.action.REST_DISMISS"
    }
}

/**
 * Alarms don't survive a reboot, and a clock change or app update can drop them. Bring back a
 * running timer, but only if its end is still in the future (SPEC 7.2). Also moves a running
 * timer onto an exact alarm when the user grants the permission.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> context.timer.reschedule()
        }
    }
}
