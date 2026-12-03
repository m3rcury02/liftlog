package io.github.m3rcury02.liftlog.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.segmentShape
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

/** A new set of values for an entry: weight, reps, RIR per set. */
typealias EditedSets = List<Triple<Double, Int, Int?>>

/**
 * Past sessions of one lift, newest first (SPEC 8.4), with Edit and Delete. Delete asks for a
 * second tap within 4 s, as the prototype does.
 */
@Composable
fun HistoryList(
    ex: ExerciseDef,
    sessions: List<SessionLog>,
    plan: LiftPlan?,
    today: LocalDate,
    onEdit: (SessionLog, EditedSets) -> Unit,
    onDelete: (SessionLog) -> Unit,
) {
    val c = Lift.colors
    val all = sessions.sortedByDescending { it.date.toEpochDays() * 100_000_000L + it.t / 1000 }
    if (all.isEmpty()) {
        Muted("No sets logged for this lift yet.")
        return
    }
    var showAll by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<SessionLog?>(null) }
    var editing by remember { mutableStateOf<SessionLog?>(null) }
    LaunchedEffect(confirm) {
        if (confirm != null) {
            delay(4000)
            confirm = null
        }
    }
    val list = if (showAll) all else all.take(HISTORY_CAP)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        list.forEachIndexed { i, e ->
            Surface(shape = segmentShape(i, list.size, outer = 16.dp, inner = 4.dp), color = c.sunken, contentColor = c.ink) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val day = plan?.day(e.dayId)?.name ?: "Day ${e.dayId}"
                        Text("${Dates.day(e.date, today)} · $day", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        Text(Weights.sessionText(ex.load, e), fontFamily = DataFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Weights.rirText(e.rir).takeIf {
                            it.isNotEmpty()
                        }?.let { Text(it, fontFamily = DataFamily, fontSize = 12.sp, color = c.muted) }
                    }
                    val confirming = confirm == e
                    if (!confirming) {
                        IconButton(onClick = { editing = e }, shapes = IconButtonDefaults.shapes()) {
                            Sym(R.drawable.ms_edit, "Edit ${Dates.day(e.date, today)}", tint = c.muted, size = 22.dp)
                        }
                    }
                    val delete = {
                        if (confirming) {
                            confirm = null
                            onDelete(e)
                        } else {
                            confirm = e
                        }
                    }
                    if (confirming) {
                        Button(
                            onClick = delete,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(containerColor = c.warn, contentColor = MaterialTheme.colorScheme.onError),
                            modifier = Modifier.heightIn(min = 48.dp).padding(end = 6.dp).testTag("delete-${e.date}"),
                        ) { Text("Tap again to delete", style = MaterialTheme.typography.labelLarge) }
                    } else {
                        IconButton(
                            onClick = delete,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.testTag("delete-${e.date}"),
                        ) {
                            Sym(R.drawable.ms_delete, "Delete ${Dates.day(e.date, today)}", tint = c.muted, size = 22.dp)
                        }
                    }
                }
            }
        }
        if (list.size < all.size) {
            OutlineButton("Show all ${all.size}", { showAll = true }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
    editing?.let { e ->
        EntryEditDialog(ex, e, today, onDismiss = { editing = null }) {
            onEdit(e, it)
            editing = null
        }
    }
}

const val HISTORY_CAP = 20

/** Change any set of a past entry. */
@Composable
private fun EntryEditDialog(ex: ExerciseDef, e: SessionLog, today: LocalDate, onDismiss: () -> Unit, onSave: (EditedSets) -> Unit) {
    val c = Lift.colors
    var rows by remember(e) { mutableStateOf(e.sets.map { Triple(Format.num(it.weightKg), "${it.reps}", it.rir?.toString() ?: "") }) }
    var error by remember(e) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Sym(R.drawable.ms_edit, null) },
        title = { Text("${ex.name} · ${Dates.day(e.date, today)}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Set", Modifier.weight(0.6f), fontSize = 12.sp, color = c.muted)
                    Text("kg", Modifier.weight(1.4f), fontSize = 12.sp, color = c.muted)
                    Text("Reps", Modifier.weight(1f), fontSize = 12.sp, color = c.muted)
                    Text("RIR", Modifier.weight(1f), fontSize = 12.sp, color = c.muted)
                }
                rows.forEachIndexed { i, (w, r, q) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", Modifier.weight(0.6f), fontWeight = FontWeight.Bold)
                        NumberBox(
                            w,
                            { v ->
                                rows =
                                    rows.toMutableList().also {
                                        it[i] =
                                            it[i].copy(first = v.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' })
                                    }
                            },
                            "Set ${i + 1} weight",
                            Modifier.weight(
                                1.4f,
                            ),
                            decimal = true,
                            height = 48.dp,
                            container = c.sunken,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        )
                        NumberBox(
                            r,
                            { v ->
                                rows =
                                    rows.toMutableList().also { it[i] = it[i].copy(second = v.filter(Char::isDigit).take(3)) }
                            },
                            "Set ${i + 1} reps",
                            Modifier.weight(
                                1f,
                            ),
                            height = 48.dp,
                            container = c.sunken,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        )
                        NumberBox(
                            q,
                            { v ->
                                rows = rows.toMutableList().also { it[i] = it[i].copy(third = v.filter(Char::isDigit).take(1)) }
                            },
                            "Set ${i + 1} reps in reserve",
                            Modifier.weight(
                                1f,
                            ),
                            height = 48.dp,
                            container = c.sunken,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        )
                    }
                }
                error?.let {
                    Text(
                        it,
                        color = c.warn,
                        fontWeight = FontWeight.SemiBold,
                        modifier =
                            Modifier.semantics {
                                liveRegion =
                                    LiveRegionMode.Polite
                            },
                    )
                }
            }
        },
        confirmButton = {
            Button(shapes = ButtonDefaults.shapes(), onClick = {
                val parsed =
                    rows.map { (w, r, q) ->
                        Triple(Format.parseWeight(w), r.toIntOrNull()?.takeIf { it > 0 }, q.toIntOrNull()?.coerceIn(0, 9))
                    }
                if (parsed.any { it.first == null || it.second == null }) {
                    error = "Every set needs a weight (0 is fine) and reps."
                } else {
                    onSave(parsed.map { Triple(it.first!!, it.second!!, it.third) })
                }
            }) { Text("Save", style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
