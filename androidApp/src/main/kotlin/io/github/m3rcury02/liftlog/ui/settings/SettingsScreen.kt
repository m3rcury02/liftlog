package io.github.m3rcury02.liftlog.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.BuildConfig
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupMergePlan
import io.github.m3rcury02.liftlog.data.ImportPreview
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.permissions.BatteryGuideDialog
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.timer.TimerMode
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch

/** Settings (SPEC 8 screen 8). */
@Composable
fun SettingsScreen(container: AppContainer, onReviewBackupPlan: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val perms by container.permissions.state.collectAsStateWithLifecycle()
    val mode by container.timer.mode.collectAsStateWithLifecycle()
    var guide by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }

    fun say(t: String) {
        scope.launch { snackbar.showSnackbar(t) }
    }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            uri ?: return@rememberLauncherForActivityResult
            scope.launch {
                runCatching { container.backups.writeTo(context.contentResolver, uri) }
                    .onSuccess { say("Backup saved.") }
                    .onFailure { say("Couldn’t save the backup: ${it.message}") }
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri ?: return@rememberLauncherForActivityResult
            scope.launch {
                runCatching { container.backups.preview(container.backups.readFrom(context.contentResolver, uri)) }
                    .onSuccess { preview = it }
                    .onFailure { say("Couldn’t read that file: ${it.message}") }
            }
        }

    SubScreen("Settings", onBack, snackbar) {
        TitledCard("Rest timer") {
            ToggleRow("Timer sound", "The beep when a rest ends.", container.prefs.soundOn) { container.prefs.soundOn = it }
            ToggleRow("Ring in silent mode", "Plays at alarm volume, which silent mode doesn’t mute.", container.prefs.ringInSilent) {
                container.prefs.ringInSilent = it
            }
            ToggleRow("Vibration", "Vibrates when a rest ends.", container.prefs.vibrateOn) { container.prefs.vibrateOn = it }
            StatusRow("Alarms & reminders", if (perms.exactAlarms) "Allowed" else "Off", !perms.exactAlarms) {
                context.startActivity(container.permissions.exactAlarmSettingsIntent())
            }
            StatusRow("Notifications", if (perms.notifications) "Allowed" else "Off", !perms.notifications) {
                context.startActivity(container.permissions.notificationSettingsIntent())
            }
            Muted(
                if (mode == TimerMode.EXACT_ALARM) {
                    "The timer uses an exact alarm, the most reliable way to ring on time."
                } else {
                    "The timer uses its backup mode, which some phones delay. Turn on Alarms & reminders to fix that."
                },
            )
            OutlinedButton(onClick = { guide = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Battery settings for this phone", fontWeight = FontWeight.Bold)
            }
        }

        TitledCard("Backup") {
            Body("A backup file holds your plan, every logged set and your block dates. Keep one somewhere safe, like Google Drive.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("restbell-backup-${WorkoutViewModel.systemToday()}.json") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export-backup"),
                ) { Text("Export backup", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import-backup"),
                ) { Text("Import backup", fontWeight = FontWeight.Bold) }
            }
            Muted(
                "Importing only adds: nothing on this phone is changed or deleted. Restbell also keeps its own copy before every import or plan change (the last 5).",
            )
        }

        TitledCard("About") {
            Body("Restbell ${BuildConfig.VERSION_NAME}", weight = FontWeight.SemiBold)
            Body("No account and no internet permission: your data stays on this phone unless you export a backup.")
            Muted("Fonts: Atkinson Hyperlegible Next and Mono (Braille Institute), Big Shoulders Display. SIL Open Font License 1.1.")
        }
    }

    if (guide) {
        BatteryGuideDialog {
            container.prefs.batteryGuideShown = true
            guide = false
        }
    }
    preview?.let { p ->
        ImportDialog(
            p,
            onCancel = { preview = null },
            onImport = { b, m ->
                preview = null
                scope.launch {
                    container.backups.apply(b, m, System.currentTimeMillis())
                    say("Imported ${m.addEntries.size} entries (${m.setsToAdd} sets).")
                }
            },
            onReviewPlan = { b ->
                preview = null
                b.plan?.let { onReviewBackupPlan(PlanValidator.encode(it)) }
            },
        )
    }
}

@Composable
private fun ImportDialog(
    p: ImportPreview,
    onCancel: () -> Unit,
    onImport: (Backup, BackupMergePlan) -> Unit,
    onReviewPlan: (Backup) -> Unit,
) {
    val b = p.check.backup
    val m = p.merge
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (b == null) "Can’t import this file" else "Import backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (b == null || m == null) {
                    p.check.errors.take(8).forEach { Text("• $it", color = Lift.colors.warn) }
                    if (p.check.errors.size > 8) Muted("…and ${p.check.errors.size - 8} more.")
                } else {
                    b.exportedAt?.let { Muted("Exported $it") }
                    Body("Adds ${m.addEntries.size} entries (${m.setsToAdd} sets) and ${m.newExercises.size} exercises.")
                    if (m.adoptPlan) Body("Its plan becomes your plan (you have none yet).")
                    if (m.duplicates > 0) Muted("Skips ${m.duplicates} entries you already have.")
                    if (m.clashes.isNotEmpty()) {
                        Body("Keeps your version where both have the same lift on the same date:", weight = FontWeight.SemiBold)
                        m.clashes.take(10).forEach { c ->
                            val d = runCatching { kotlinx.datetime.LocalDate.parse(c.date) }.getOrNull()
                            Muted(
                                "${c.exerciseName}, ${d?.let {
                                    Dates.short(it, WorkoutViewModel.systemToday())
                                } ?: c.date}: kept the phone’s version",
                            )
                        }
                    }
                    if (m.nothingToAdd) Body("Nothing new: everything in it is already on this phone.")
                    if (m.offersPlan) Muted("It also has a plan. You can review it like any import.")
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (b != null && m != null && !m.nothingToAdd) {
                    TextButton(onClick = {
                        onImport(b, m)
                    }, modifier = Modifier.testTag("confirm-import")) { Text("Import", fontWeight = FontWeight.Bold) }
                }
                if (b != null && m != null && m.offersPlan) TextButton(onClick = { onReviewPlan(b) }) { Text("Review its plan") }
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(if (b == null || m?.nothingToAdd == true) "Close" else "Cancel") } },
    )
}

@Composable
private fun ToggleRow(title: String, detail: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = on, role = Role.Switch) {
                on = it
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Muted(detail)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun StatusRow(title: String, value: String, warn: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, color = if (warn) Lift.colors.warn else Lift.colors.good, fontWeight = FontWeight.Bold)
        TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open") }
    }
}
