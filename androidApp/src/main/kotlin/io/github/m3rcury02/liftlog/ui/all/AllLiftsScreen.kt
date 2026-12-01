package io.github.m3rcury02.liftlog.ui.all

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Charts
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.History
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.progress.LiftProgress
import io.github.m3rcury02.liftlog.ui.progress.WeeklyChartView
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** All lifts (SPEC 8 screen 5). */
@Composable
fun AllLiftsScreen(vm: WorkoutViewModel, d: WorkoutData, padding: PaddingValues, onLogIt: (dayId: String, exerciseId: String) -> Unit) {
    val c = Lift.colors
    val program = d.program ?: return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val dates = d.history.map { it.date }.toSet()
    val first = dates.minOrNull()
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)) { append("${dates.size} ") }
                append(if (dates.size == 1) "session" else "sessions")
                append(" logged")
                if (first != null) append(" since ${Dates.short(first, d.today)}")
            },
        )
        ProgramBlockCard(vm, d, program)
        TitledCard("Sets per week") { WeeklyChartView(Charts.weekly(d.history, program, d.today), d.today) }
        Muted("Your latest weight and reps for every lift. Tap one for its graph and history.")

        LiftCard {
            program.programOrder().forEachIndexed { i, ex ->
                if (i > 0) HorizontalDivider(color = c.line)
                val days = program.plan.days.filter { day -> day.lifts.any { it.exercise == ex.id } }
                val lift = program.liftFor(ex.id, null)
                val eff = lift?.let { (dayId, l) -> program.effective(l, dayId, d.today) }
                val dayTxt =
                    if (days.size >
                        1
                    ) {
                        days.dropLast(1).joinToString(", ") { it.name } + " & " + days.last().name
                    } else {
                        days.firstOrNull()?.name.orEmpty()
                    }
                val meta = "$dayTxt · " + (eff?.let { "${it.sets} × ${it.repMin}–${it.repMax}" } ?: "")
                LiftRecord(ex, meta, d, open == ex.id, onToggle = { open = if (open == ex.id) null else ex.id }) {
                    LiftProgress(vm, d, ex)
                    if (days.isNotEmpty()) {
                        val next = Order.nextDay(program.plan.days, d.history, d.today)
                        val day = if (days.any { it.id == next.id }) next else days.first()
                        OutlinedButton(onClick = { onLogIt(day.id, ex.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Log it on ${day.name}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Lifts that left the program keep their history here.
        val current = program.programOrder().map { it.id }.toSet()
        val past = d.exercises.filter { it.id !in current && d.history.any { s -> s.exerciseId == it.id } }.sortedBy { it.name }
        if (past.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("PAST LIFTS", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                Muted("No longer in your program. Their history stays here.")
            }
            LiftCard {
                past.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    val ex = d.exerciseDef(e.id) ?: return@forEachIndexed
                    val last = d.history.filter { it.exerciseId == e.id }.maxWithOrNull(History.order)
                    LiftRecord(
                        ex,
                        "Last logged ${last?.let {
                            Dates.short(it.date, d.today)
                        }.orEmpty()}",
                        d,
                        open == e.id,
                        past = true,
                        onToggle = {
                            open = if (open == e.id) null else e.id
                        },
                    ) { LiftProgress(vm, d, ex) }
                }
            }
        }
    }
}

@Composable
private fun LiftRecord(
    ex: ExerciseDef,
    meta: String,
    d: WorkoutData,
    expanded: Boolean,
    past: Boolean = false,
    onToggle: () -> Unit,
    body: @Composable () -> Unit,
) {
    val c = Lift.colors
    val sessions: List<SessionLog> = d.history.filter { it.exerciseId == ex.id }
    val latest = sessions.maxWithOrNull(History.order)
    val (big, unit) = latest?.let { Weights.big(ex.load, it.workingWeight) } ?: ("—" to "")
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Close" else "Show graph and history", onClick = onToggle)
            .semantics { stateDescription = if (expanded) "Open" else "Closed" }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("record-${ex.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(meta, color = c.muted, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(big, style = BigNumber)
                    if (unit.isNotEmpty()) Text(unit, fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(start = 2.dp))
                }
                latest?.let { Text(Weights.repsText(it.reps), fontFamily = DataFamily, fontSize = 12.sp, color = c.muted) }
            }
        }
        if (!past) {
            val (text, dir) = Notes.changeSince(ex.load, sessions) { Dates.short(it, d.today) }
            Text(
                text,
                fontSize = 13.sp,
                color =
                    when (dir) {
                        1 -> c.good
                        -1 -> c.warn
                        else -> c.muted
                    },
                fontWeight = if (dir == 1) FontWeight.SemiBold else null,
            )
        }
    }
    if (expanded) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            body()
        }
    }
}
