package io.github.m3rcury02.liftlog.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.engine.Charts
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.day.WorkoutData

/** Progress for one lift (SPEC 8 screen 4): the chart, then the history with edit and delete. */
@Composable
fun ProgressScreen(vm: WorkoutViewModel, exerciseId: String, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val d = data ?: return
    val ex = d.exerciseDef(exerciseId) ?: return
    SubScreen("Progress", onBack) {
        Text(ex.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LiftProgress(vm, d, ex)
    }
}

/** Chart and history for one lift, shared by the Progress screen and All lifts. */
@Composable
fun LiftProgress(vm: WorkoutViewModel, d: WorkoutData, ex: io.github.m3rcury02.liftlog.plan.ExerciseDef) {
    val sessions = d.history.filter { it.exerciseId == ex.id }
    val program = d.program
    val placed = program?.liftFor(ex.id, null)
    val repMin = placed?.second?.repMin ?: sessions.flatMap { it.reps }.minOrNull() ?: 0
    val repMax = placed?.second?.repMax ?: sessions.flatMap { it.reps }.maxOrNull() ?: 0
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Charts.lift(ex, repMin, repMax, sessions)?.let { LiftChartView(it, ex, d.today) }
        TitledCard("History") {
            HistoryList(
                ex = ex,
                sessions = sessions,
                plan = d.plan?.plan,
                today = d.today,
                onEdit = { e, sets -> vm.editEntry(e, sets) },
                onDelete = { vm.deleteEntry(it) },
            )
        }
    }
}
