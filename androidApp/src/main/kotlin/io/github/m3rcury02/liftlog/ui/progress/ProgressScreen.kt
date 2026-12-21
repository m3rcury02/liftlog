package io.github.m3rcury02.liftlog.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Charts
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** Progress for one lift (SPEC 8 screen 4): the chart, then the history with edit and delete. */
@Composable
fun ProgressScreen(vm: WorkoutViewModel, exerciseId: String, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val d = data ?: return
    val ex = d.exerciseDef(exerciseId) ?: return
    val c = Lift.colors
    SubScreen("Progress", onBack) {
        val n = d.history.count { it.exerciseId == ex.id }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(48.dp).background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                Sym(R.drawable.ms_monitoring, null, tint = c.onAccent, size = 24.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(ex.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Muted("$n ${if (n == 1) "session" else "sessions"} logged")
            }
        }
        LiftProgress(vm, d, ex, cards = true)
    }
}

/**
 * Chart and history for one lift, shared by the Progress screen ([cards]: each in its own card)
 * and All lifts (inside the lift's open row, so no cards).
 */
@Composable
fun LiftProgress(vm: WorkoutViewModel, d: WorkoutData, ex: ExerciseDef, cards: Boolean = false) {
    val sessions = d.history.filter { it.exerciseId == ex.id }
    val program = d.program
    val placed = program?.liftFor(ex.id, null)
    val repMin = placed?.second?.repMin ?: sessions.flatMap { it.reps }.minOrNull() ?: 0
    val repMax = placed?.second?.repMax ?: sessions.flatMap { it.reps }.maxOrNull() ?: 0
    val history =
        @Composable {
            HistoryList(
                ex = ex,
                sessions = sessions,
                placeOf = d::placeOf,
                today = d.today,
                onEdit = { e, sets -> vm.editEntry(e, sets) },
                onDelete = { vm.deleteEntry(it) },
            )
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (cards) 16.dp else 12.dp)) {
        Charts.lift(ex, repMin, repMax, sessions)?.let { chart ->
            if (cards) {
                LiftCard { LiftChartView(chart, ex, d.today, Modifier.padding(16.dp)) }
            } else {
                LiftChartView(chart, ex, d.today)
            }
        }
        if (cards) {
            TitledCard("History", icon = R.drawable.ms_history) { history() }
        } else {
            Text("History", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            history()
        }
    }
}
