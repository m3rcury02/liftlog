package io.github.m3rcury02.liftlog

import android.content.Context
import io.github.m3rcury02.liftlog.data.BackupRepository
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.LogRepository
import io.github.m3rcury02.liftlog.data.PlanRepository
import io.github.m3rcury02.liftlog.data.SafetyCopies
import io.github.m3rcury02.liftlog.data.SettingsRepository
import io.github.m3rcury02.liftlog.data.SyncRepository
import io.github.m3rcury02.liftlog.permissions.PermissionState
import io.github.m3rcury02.liftlog.sync.DriveFolder
import io.github.m3rcury02.liftlog.sync.GoogleAccess
import io.github.m3rcury02.liftlog.sync.GoogleDriveFolder
import io.github.m3rcury02.liftlog.sync.PlayServicesAccess
import io.github.m3rcury02.liftlog.sync.SyncManager
import io.github.m3rcury02.liftlog.timer.AlarmScheduler
import io.github.m3rcury02.liftlog.timer.RestTimerController
import io.github.m3rcury02.liftlog.timer.TimerNotifications
import io.github.m3rcury02.liftlog.timer.TimerPrefs
import io.github.m3rcury02.liftlog.timer.TimerStore
import java.io.File

/** Hand-written dependency container (SPEC 2: keep DI simple). One per process. */
class AppContainer(
    context: Context,
    dbOverride: LiftLogDatabase? = null,
    google: GoogleAccess? = null,
    drive: DriveFolder = GoogleDriveFolder(),
) {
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

    /** Backup and sync through the user's own Google Drive, once they sign in (DECISIONS P87). */
    val sync =
        SyncManager(
            app,
            repository = {
                // Its own place, so that many syncs can't push out the copies made before an import or a plan change.
                val copies = SafetyCopies(File(app.filesDir, "safety-sync")).also { it.source = safety.source }
                SyncRepository(db, copies, File(app.filesDir, "sync/last.json"))
            },
            google = google ?: PlayServicesAccess(app),
            drive = drive,
        )
}
