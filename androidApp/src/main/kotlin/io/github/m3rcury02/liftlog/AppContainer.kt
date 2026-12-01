package io.github.m3rcury02.liftlog

import android.content.Context
import io.github.m3rcury02.liftlog.permissions.PermissionState
import io.github.m3rcury02.liftlog.timer.AlarmScheduler
import io.github.m3rcury02.liftlog.timer.RestTimerController
import io.github.m3rcury02.liftlog.timer.TimerNotifications
import io.github.m3rcury02.liftlog.timer.TimerPrefs
import io.github.m3rcury02.liftlog.timer.TimerStore

/** Hand-written dependency container (SPEC 2: keep DI simple). One per process. */
class AppContainer(context: Context) {
    private val app = context.applicationContext

    val prefs = TimerPrefs(app)
    val notifications = TimerNotifications(app)
    val scheduler = AlarmScheduler(app)
    val timer = RestTimerController(app, TimerStore(app), prefs, scheduler, notifications)
    val permissions = PermissionState(app, scheduler)
}
