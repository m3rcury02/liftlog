package io.github.m3rcury02.liftlog.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupReminder
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.Tone
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * "Export backup", from Settings or the reminder (DECISIONS P75): Android's file picker, then
 * the file is written and the time remembered, so the reminder knows. Returns the launcher.
 */
@Composable
fun rememberBackupExport(container: AppContainer, onResult: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            uri ?: return@rememberLauncherForActivityResult
            scope.launch {
                runCatching { container.backups.writeTo(context.contentResolver, uri) }
                    .onSuccess {
                        container.prefs.lastBackupAt = System.currentTimeMillis()
                        container.prefs.backupReminderSnoozedUntil = null
                        onResult("Backup saved.")
                    }.onFailure { onResult("Couldn’t save the backup: ${it.message}") }
            }
        }
    return { launcher.launch("restbell-backup-${WorkoutViewModel.systemToday()}.json") }
}

/**
 * After restoring [backup]: onto a phone that had no log of its own, the file now holds
 * everything, so the reminder starts from the file's export time (DECISIONS P75).
 */
fun noteRestoredBackup(container: AppContainer, backup: Backup, phoneHadLog: Boolean) {
    val exported = backup.exportedAt?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
    container.prefs.lastBackupAt = BackupReminder.afterRestore(container.prefs.lastBackupAt, phoneHadLog, exported)
}

/** The day of the last backup file, or null if there's never been one. */
fun lastBackupDate(container: AppContainer): LocalDate? =
    container.prefs.lastBackupAt.takeIf { it > 0 }?.let {
        val d = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
        LocalDate(d.year, d.monthValue, d.dayOfMonth)
    }

/** "Last backup: 3 Dec", for Settings. */
fun lastBackupText(container: AppContainer, today: LocalDate): String =
    lastBackupDate(container)?.let { "Last backup: ${Dates.day(it, today)}." } ?: "No backup yet."

fun backupReminderDue(container: AppContainer, history: List<SessionLog>, today: LocalDate): Boolean =
    BackupReminder.due(
        history,
        lastBackupDate(container),
        container.prefs.backupReminderSnoozedUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        today,
    )

/**
 * The reminder on a finished day (DECISIONS P75): the log lives only on this phone, so after a
 * few workouts without a backup, offer one. "Not now" waits a week.
 */
@Composable
fun BackupReminderCard(
    container: AppContainer,
    history: List<SessionLog>,
    today: LocalDate,
    onResult: (String) -> Unit,
    onHide: () -> Unit,
) {
    val export =
        rememberBackupExport(container) {
            onHide()
            onResult(it)
        }
    val n = BackupReminder.workoutsSince(history, lastBackupDate(container))
    TitledCard("Back up your log", Modifier.testTag("backup-reminder"), icon = R.drawable.ms_shield, tone = Tone.BRAND) {
        Body(
            "Your last $n workouts are only on this phone. If it’s lost or reset, they’re gone. " +
                "Save a backup file to Google Drive, or send it to yourself.",
        )
        BrandButton("Back up now", export, Modifier.fillMaxWidth().testTag("backup-now"), icon = R.drawable.ms_file_upload)
        OutlineButton(
            "Not now",
            {
                container.prefs.backupReminderSnoozedUntil = today.plus(BackupReminder.SNOOZE_DAYS, DateTimeUnit.DAY).toString()
                onHide()
            },
            Modifier.fillMaxWidth().testTag("backup-later"),
        )
    }
}
