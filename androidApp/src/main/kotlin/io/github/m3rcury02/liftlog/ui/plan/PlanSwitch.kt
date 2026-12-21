package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.data.SavedPlan
import io.github.m3rcury02.liftlog.engine.CycleStart
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.Sym
import kotlinx.datetime.LocalDate

/** Putting another plan in use (DECISIONS P72, P75). */
object PlanSwitch {
    /** What the app says after a switch. */
    fun message(p: SavedPlan, startCycle: LocalDate?): String =
        "Now using “${p.plan.name}”." + if (startCycle != null) " Its training cycle starts this week." else ""

    /** "4 days · last used Tue 3 Nov" for the lists of plans. */
    fun line(p: SavedPlan, lastUsed: LocalDate?, today: LocalDate): String {
        val n = p.plan.days.size
        val used =
            lastUsed?.let {
                "last used " +
                    Dates.day(it, today).let { d -> if (d == "Today" || d == "Yesterday") d.lowercase() else d }
            }
        return "$n ${if (n == 1) "day" else "days"} · ${used ?: "not used yet"}"
    }
}

/**
 * Returns what to call when a plan is picked. A plan that has been away for a while and has a
 * training cycle asks first whether the cycle starts again; [onUse] gets the Monday it starts on,
 * or null to keep its dates.
 */
@Composable
fun rememberPlanSwitcher(
    today: LocalDate,
    lastUsed: (planId: Long) -> LocalDate?,
    onUse: (SavedPlan, startCycle: LocalDate?) -> Unit,
): (SavedPlan) -> Unit {
    var asking by remember { mutableStateOf<SavedPlan?>(null) }
    asking?.let { p ->
        fun answer(startCycle: LocalDate?) {
            asking = null
            onUse(p, startCycle)
        }
        AlertDialog(
            onDismissRequest = { asking = null },
            icon = { Sym(R.drawable.ms_calendar_month, null) },
            title = { Text("Start its training cycle again?") },
            text = {
                val since =
                    lastUsed(p.id)?.let { "You last used “${p.plan.name}” on ${Dates.day(it, today)}." }
                        ?: "You haven’t used “${p.plan.name}” yet."
                Body("$since Start again at week 1, or carry on as if you never stopped? Your weights and history stay either way.")
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { answer(Dates.mondayOf(today)) }, modifier = Modifier.testTag("cycle-again")) {
                        Text("Start at week 1", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { answer(null) }, modifier = Modifier.testTag("cycle-keep")) { Text("Carry on") }
                    TextButton(onClick = { asking = null }) { Text("Cancel") }
                }
            },
        )
    }
    return { p ->
        when (CycleStart.of(p.plan, p.settings, lastUsed(p.id), today)) {
            CycleStart.KEEP -> onUse(p, null)
            CycleStart.START -> onUse(p, Dates.mondayOf(today))
            CycleStart.ASK -> asking = p
        }
    }
}
