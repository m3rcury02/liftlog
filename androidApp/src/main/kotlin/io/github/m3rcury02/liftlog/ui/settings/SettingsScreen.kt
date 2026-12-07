package io.github.m3rcury02.liftlog.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.BuildConfig
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupMergePlan
import io.github.m3rcury02.liftlog.data.ImportPreview
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.permissions.BatteryGuideDialog
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.timer.TimerMode
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Support
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch

/** Settings (SPEC 8 screen 8). */
@Composable
fun SettingsScreen(
    container: AppContainer,
    onReviewBackupPlan: (String) -> Unit,
    onBack: () -> Unit,
    trackEffort: Boolean = container.prefs.trackEffort ?: false,
    onHelp: () -> Unit = {},
) {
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

    var lastBackup by remember { mutableStateOf(lastBackupText(container, WorkoutViewModel.systemToday())) }
    val export =
        rememberBackupExport(container) {
            lastBackup = lastBackupText(container, WorkoutViewModel.systemToday())
            say(it)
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
        GroupLabel("Workout")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ToggleItem(
                0,
                2,
                R.drawable.ms_speed,
                "Track effort",
                "Also log how many more reps you could have done (reps spare). Optional, for experienced lifters.",
                trackEffort,
                Modifier.testTag("track-effort"),
            ) { container.prefs.trackEffort = it }
            ActionItem(
                1,
                2,
                R.drawable.ms_help,
                "Help and gym words",
                "How a workout works, and what words like “superset” mean.",
                Modifier.testTag("open-help"),
                onHelp,
            )
        }

        GroupLabel("Rest timer")
        val timerItems = 6
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ToggleItem(0, timerItems, R.drawable.ms_volume_up, "Timer sound", "The beep when a rest ends.", container.prefs.soundOn) {
                container.prefs.soundOn = it
            }
            ToggleItem(
                1,
                timerItems,
                R.drawable.ms_notifications_active_fill1,
                "Ring in silent mode",
                "Plays at alarm volume, which silent mode doesn’t mute.",
                container.prefs.ringInSilent,
            ) { container.prefs.ringInSilent = it }
            ToggleItem(2, timerItems, R.drawable.ms_vibration, "Vibration", "Vibrates when a rest ends.", container.prefs.vibrateOn) {
                container.prefs.vibrateOn = it
            }
            StatusItem(
                3,
                timerItems,
                R.drawable.ms_alarm,
                "Alarms & reminders",
                if (perms.exactAlarms) "Rings on time with the screen off." else "Off: the timer may ring late.",
                perms.exactAlarms,
            ) { context.startActivity(container.permissions.exactAlarmSettingsIntent()) }
            StatusItem(
                4,
                timerItems,
                R.drawable.ms_notifications,
                "Notifications",
                if (perms.notifications) "The countdown shows on your lock screen." else "Off: no countdown on the lock screen.",
                perms.notifications,
            ) { context.startActivity(container.permissions.notificationSettingsIntent()) }
            ActionItem(
                5,
                timerItems,
                R.drawable.ms_battery_saver,
                "Battery settings for this phone",
                "Stop the battery saver from stopping the timer.",
            ) {
                guide = true
            }
        }
        Muted(
            if (mode == TimerMode.EXACT_ALARM) {
                "The timer uses an exact alarm, the most reliable way to ring on time."
            } else {
                "The timer uses its backup mode, which some phones delay. Turn on Alarms & reminders to fix that."
            },
            Modifier.padding(horizontal = 4.dp),
        )

        GroupLabel("Backup")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ActionItem(
                0,
                2,
                R.drawable.ms_file_upload,
                "Export backup",
                "Saves a file with your plan and every set you logged. $lastBackup",
                Modifier.testTag("export-backup"),
            ) { export() }
            ActionItem(
                1,
                2,
                R.drawable.ms_file_download,
                "Import backup",
                "Brings in a backup file. Only adds: nothing on this phone is changed or deleted.",
                Modifier.testTag("import-backup"),
            ) { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
        Muted(
            "Your log is only on this phone. Keep a backup somewhere else, like Google Drive: Restbell reminds you after a few " +
                "workouts. It also keeps its own copy before every import or plan change (the last 5), but that copy is lost with the phone.",
            Modifier.padding(horizontal = 4.dp),
        )

        GroupLabel("Updates and problems")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ActionItem(
                0,
                2,
                R.drawable.ms_file_download,
                "Check for updates",
                "Opens the page with the newest Restbell. You’re on version ${BuildConfig.VERSION_NAME}.",
                Modifier.testTag("check-updates"),
            ) { Support.checkForUpdates(context)?.let(::say) }
            ActionItem(
                1,
                2,
                R.drawable.ms_open_in_new,
                "Report a problem",
                "Opens GitHub in your browser with your phone’s details filled in. You add what happened; nothing is sent until you submit it.",
                Modifier.testTag("report-problem"),
            ) { Support.report(context, container)?.let(::say) }
        }

        GroupLabel("About")
        LiftCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(52.dp).background(Lift.colors.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                        Sym(R.drawable.ms_notifications_active_fill1, null, tint = Lift.colors.onAccent, size = 28.dp)
                    }
                    Column {
                        Text("Restbell", style = MaterialTheme.typography.headlineSmall)
                        Muted("Version ${BuildConfig.VERSION_NAME}")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Sym(R.drawable.ms_shield, null, tint = Lift.colors.good, size = 20.dp)
                    Body("No account and no internet permission: your data stays on this phone unless you export a backup.")
                }
                Muted(
                    "Fonts: Atkinson Hyperlegible Next and Mono (Braille Institute), Big Shoulders Display; SIL Open Font License 1.1. " +
                        "Icons: Material Symbols (Google), Apache License 2.0.",
                )
            }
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
                    val phoneHadLog = container.log.historyNow().isNotEmpty()
                    container.backups.apply(b, m, System.currentTimeMillis())
                    noteRestoredBackup(container, b, phoneHadLog)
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
        icon = { Sym(if (b == null) R.drawable.ms_warning else R.drawable.ms_file_download, null) },
        title = { Text(if (b == null) "Can’t import this file" else "Import backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (b == null || m == null) {
                    p.check.errors.take(8).forEach { Text("• $it", color = Lift.colors.warn, style = MaterialTheme.typography.bodyMedium) }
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
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = Lift.colors.accentText,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun ToggleItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    initial: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    var on by remember { mutableStateOf(initial) }
    SegmentedListItem(
        checked = on,
        onCheckedChange = {
            on = it
            onChange(it)
        },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        leadingContent = { IconBadge(icon, size = 40.dp, iconSize = 22.dp) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
        supportingContent = { Text(detail) },
        colors = itemColors(),
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun StatusItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    ok: Boolean,
    onOpen: () -> Unit,
) {
    SegmentedListItem(
        onClick = onOpen,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = { IconBadge(icon, tone = if (ok) Tone.SECONDARY else Tone.WARN, size = 40.dp, iconSize = 22.dp) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Tag(if (ok) "Allowed" else "Off", if (ok) Tone.GOOD else Tone.WARN)
                Sym(R.drawable.ms_chevron_right, null, tint = Lift.colors.muted)
            }
        },
        supportingContent = { Text(detail) },
        colors = itemColors(),
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun ActionItem(
    index: Int,
    count: Int,
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        leadingContent = { IconBadge(icon, size = 40.dp, iconSize = 22.dp) },
        trailingContent = { Sym(R.drawable.ms_chevron_right, null, tint = Lift.colors.muted) },
        supportingContent = { Text(detail) },
        colors = itemColors(),
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun itemColors() =
    ListItemDefaults.segmentedColors(
        containerColor = Lift.colors.surface,
        contentColor = Lift.colors.ink,
        supportingContentColor = Lift.colors.muted,
    )
