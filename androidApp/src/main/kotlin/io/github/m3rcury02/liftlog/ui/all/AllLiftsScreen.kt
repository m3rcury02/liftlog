package io.github.m3rcury02.liftlog.ui.all

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.engine.Charts
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.History
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.SectionHeading
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.segmentShape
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
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LiftCard(shape = MaterialTheme.shapes.extraLarge) {
            Row(
                Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(72.dp).background(c.accent, ExpressiveShapes.sunny), contentAlignment = Alignment.Center) {
                    Text("${dates.size}", style = BigNumber.copy(fontSize = 34.sp, lineHeight = 34.sp), color = c.onAccent)
                }
                Text(
                    (if (dates.size == 1) "session" else "sessions") + " logged" +
                        (first?.let { " since ${Dates.short(it, d.today).replace(' ', '\u00A0')}" } ?: ""),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ProgramBlockCard(vm, d, program)
        TitledCard("Sets per week", icon = R.drawable.ms_monitoring) {
            WeeklyChartView(Charts.weekly(d.history, program, d.today), d.today)
        }

        SectionHeading("Your lifts", supporting = "Your latest weight and reps for every lift. Tap one for its graph and history.")
        val order = program.programOrder()
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            order.forEachIndexed { i, ex ->
                val days = program.plan.days.filter { day -> day.lifts.any { it.exercise == ex.id } }
                val lift = program.liftFor(ex.id, null)
                val eff = lift?.let { (dayId, l) -> program.effective(l, dayId, d.today) }
                val dayTxt =
                    if (days.size > 1) {
                        days.dropLast(1).joinToString(", ") { it.name } + " & " + days.last().name
                    } else {
                        days.firstOrNull()?.name.orEmpty()
                    }
                val meta = "$dayTxt · " + (eff?.let { "${it.sets} × ${it.repMin}–${it.repMax}" } ?: "")
                LiftRecord(ex, meta, d, open == ex.id, segmentShape(i, order.size), onToggle = {
                    open =
                        if (open ==
                            ex.id
                        ) {
                            null
                        } else {
                            ex.id
                        }
                }) {
                    LiftProgress(vm, d, ex)
                    if (days.isNotEmpty()) {
                        val next = Order.nextDay(program.plan.days, d.planHistory, d.today)
                        val day = if (days.any { it.id == next.id }) next else days.first()
                        TonalButton("Log it on ${day.name}", {
                            onLogIt(day.id, ex.id)
                        }, Modifier.fillMaxWidth(), icon = R.drawable.ms_fitness_center)
                    }
                }
            }
        }

        // Lifts outside this plan keep their history here: first those of the lifter's other plans.
        val current = order.map { it.id }.toSet()
        val others = d.plans.filterNot { it.active }
        val (elsewhere, past) =
            d.exercises
                .filter { it.id !in current && d.history.any { s -> s.exerciseId == it.id } }
                .sortedBy { it.name }
                .partition { e -> others.any { it.plan.exercise(e.id) != null } }
        val toggle = { id: String -> open = if (open == id) null else id }
        OtherLifts(vm, d, "On your other plans", "Not in the plan you’re using now.", elsewhere, open, toggle) { id ->
            others.filter { it.plan.exercise(id) != null }.joinToString(", ") { it.plan.name }
        }
        OtherLifts(vm, d, "Past lifts", "No longer in your program. Their history stays here.", past, open, toggle)
    }
}

@Composable
private fun OtherLifts(
    vm: WorkoutViewModel,
    d: WorkoutData,
    title: String,
    supporting: String,
    lifts: List<ExerciseEntity>,
    open: String?,
    onToggle: (String) -> Unit,
    plansOf: (String) -> String? = { null },
) {
    if (lifts.isEmpty()) return
    SectionHeading(title, supporting = supporting)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lifts.forEachIndexed { i, e ->
            val ex = d.exerciseDef(e.id) ?: return@forEachIndexed
            val last = d.history.filter { it.exerciseId == e.id }.maxWithOrNull(History.order)
            val logged = "Last logged ${last?.let { Dates.short(it.date, d.today) }.orEmpty()}"
            LiftRecord(
                ex,
                listOfNotNull(plansOf(e.id), logged).joinToString(" · "),
                d,
                open == e.id,
                segmentShape(i, lifts.size),
                past = true,
                onToggle = { onToggle(e.id) },
            ) { LiftProgress(vm, d, ex) }
        }
    }
}

@Composable
private fun LiftRecord(
    ex: ExerciseDef,
    meta: String,
    d: WorkoutData,
    expanded: Boolean,
    shape: Shape,
    past: Boolean = false,
    onToggle: () -> Unit,
    body: @Composable () -> Unit,
) {
    val c = Lift.colors
    val sessions: List<SessionLog> = d.history.filter { it.exerciseId == ex.id }
    val latest = sessions.maxWithOrNull(History.order)
    val (big, unit) = latest?.let { Weights.big(ex.load, it.workingWeight) } ?: ("—" to "")
    Surface(shape = shape, color = c.surface) {
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Close" else "Show graph and history", onClick = onToggle)
                    .semantics { stateDescription = if (expanded) "Open" else "Closed" }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("record-${ex.id}"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium)
                        Text(meta, color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(big, style = BigNumber)
                            if (unit.isNotEmpty()) {
                                Text(
                                    unit,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.muted,
                                    modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                                )
                            }
                        }
                        latest?.let { Text(Weights.repsText(it.reps), fontFamily = DataFamily, fontSize = 12.sp, color = c.muted) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!past) {
                        val (text, dir) = Notes.changeSince(ex.load, sessions) { Dates.short(it, d.today) }
                        val color =
                            when (dir) {
                                1 -> c.good
                                -1 -> c.warn
                                else -> c.muted
                            }
                        Sym(
                            when (dir) {
                                1 -> R.drawable.ms_trending_up
                                -1 -> R.drawable.ms_trending_down
                                else -> R.drawable.ms_trending_flat
                            },
                            null,
                            tint = color,
                            size = 18.dp,
                        )
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            color = color,
                            fontWeight = if (dir == 1) FontWeight.SemiBold else null,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Sym(if (expanded) R.drawable.ms_expand_less else R.drawable.ms_expand_more, null, tint = c.muted)
                }
            }
            if (expanded) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    body()
                }
            }
        }
    }
}
