package io.github.m3rcury02.liftlog.ui.all

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Program
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import java.time.Instant
import java.time.ZoneOffset

/**
 * The program block card (SPEC 6.4, 8.5): this week's phase, the next milestones, the block start
 * date, "Deload this week" with a confirming second tap, and undo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramBlockCard(vm: WorkoutViewModel, d: WorkoutData, program: Program) {
    val c = Lift.colors
    val s = d.settings
    val today = d.today
    val ph = program.phaseAt(today)
    var picking by remember { mutableStateOf(false) }
    var confirmDeload by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(confirmDeload) {
        if (confirmDeload) {
            delay(4000)
            confirmDeload = false
        }
    }
    TitledCard("Training cycle", icon = R.drawable.ms_calendar_month, help = Term.CYCLE) {
        if (program.plan.blockSchedule == null) {
            Body("This plan has no cycle of easier and harder weeks, so every week is the same.")
            return@TitledCard
        }
        val banner = Notes.phaseBanner(ph, program)
        if (banner != null) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(banner.first) }
                    append(" · ${banner.second}")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Body("Pick the week you started this plan, so Restbell shows the right sets and effort for each week.")
        }
        Notes.scheduleLine(program, today) { Dates.short(it, today) }?.let { Muted(it) }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Cycle 1 started the week of", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            OutlineButton(
                s.blockStart?.let { Dates.short(it, today) } ?: "Pick a date",
                { picking = true },
                Modifier.testTag("block-start"),
                icon = R.drawable.ms_edit,
            )
        }
        error?.let { Text(it, color = c.warn, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium) }

        val thisMonday = Dates.mondayOf(today)
        when {
            ph != null && ph.isDeload && s.earlyDeloadWeek == thisMonday ->
                TonalButton(
                    "Undo the easy week",
                    { vm.saveProgramSettings(s.copy(earlyDeloadWeek = null), "Easy week undone") },
                    Modifier.fillMaxWidth(),
                    icon = R.drawable.ms_undo,
                )
            ph != null && !ph.isDeload && program.deloadPhase != null ->
                OutlineButton(
                    if (confirmDeload) "Tap again to start it" else "Start an easy week now",
                    {
                        if (confirmDeload) {
                            confirmDeload = false
                            vm.saveProgramSettings(s.copy(earlyDeloadWeek = thisMonday), "This week is now an easy week")
                        } else {
                            confirmDeload = true
                        }
                    },
                    Modifier.fillMaxWidth().testTag("deload-now"),
                    icon = R.drawable.ms_restart_alt,
                    contentColor = if (confirmDeload) c.warn else c.ink,
                )
        }
        Muted(
            "Take your easy week (deload) early if 2 or more lifts go backwards in the same week, or your joints ache. " +
                "A new cycle starts the week after.",
        )
    }

    if (picking) {
        val todayUtc = today.toEpochDays().toLong() * 86_400_000L
        val state =
            rememberDatePickerState(
                initialSelectedDateMillis = (s.blockStart ?: today).toEpochDays().toLong() * 86_400_000L,
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
                    },
            )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    val ms = state.selectedDateMillis ?: return@TextButton
                    val j = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    val picked = LocalDate(j.year, j.monthValue, j.dayOfMonth)
                    if (picked > today) {
                        error = "The start can’t be in the future."
                        return@TextButton
                    }
                    error = null
                    val mon = Dates.mondayOf(picked)
                    val deload = s.earlyDeloadWeek?.takeIf { it >= mon }
                    vm.saveProgramSettings(s.copy(blockStart = mon, earlyDeloadWeek = deload), "Start week saved")
                }) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = state, title = {
                Text("Pick the date of your first workout on this plan", modifier = Modifier.fillMaxWidth())
            })
        }
    }
}
