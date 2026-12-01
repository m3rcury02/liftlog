package io.github.m3rcury02.liftlog

import android.content.Context
import io.github.m3rcury02.liftlog.data.BackupRepository
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.LogRepository
import io.github.m3rcury02.liftlog.data.PlanRepository
import io.github.m3rcury02.liftlog.data.SafetyCopies
import io.github.m3rcury02.liftlog.data.SettingsRepository
import io.github.m3rcury02.liftlog.permissions.PermissionState
import io.github.m3rcury02.liftlog.timer.AlarmScheduler
import io.github.m3rcury02.liftlog.timer.RestTimerController
import io.github.m3rcury02.liftlog.timer.TimerNotifications
import io.github.m3rcury02.liftlog.timer.TimerPrefs
import io.github.m3rcury02.liftlog.timer.TimerStore
import java.io.File

/** Hand-written dependency container (SPEC 2: keep DI simple). One per process. */
class AppContainer(context: Context, dbOverride: LiftLogDatabase? = null) {
    private val app = context.applicationContext
    val appContext: Context get() = app

    val prefs = TimerPrefs(app)
    val notifications = TimerNotifications(app)
    val scheduler = AlarmScheduler(app)
    val timer = RestTimerController(app, TimerStore(app), prefs, scheduler, notifications)
    val permissions = PermissionState(app, scheduler)

    val db: LiftLogDatabase by lazy { dbOverride ?: LiftLogDatabase.build(app) }
    val safety: SafetyCopies by lazy {
        SafetyCopies(File(app.filesDir, "safety")).also { s ->
            s.source = {
                if (db.plans().count() == 0 && db.log().setCount() == 0) null else backups.exportJson()
            }
        }
    }
    val plans: PlanRepository by lazy { PlanRepository(db, safety) }
    val log: LogRepository by lazy { LogRepository(db) }
    val settings: SettingsRepository by lazy { SettingsRepository(db) }
    val backups: BackupRepository by lazy { BackupRepository(db, safety) }
}
