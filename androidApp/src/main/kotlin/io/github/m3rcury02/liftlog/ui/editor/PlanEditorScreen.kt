package io.github.m3rcury02.liftlog.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** The plan editor (SPEC 8 screen 7): reorder lifts and blocks, add and remove lifts, edit any lift. */
@Composable
fun PlanEditorScreen(vm: EditorViewModel, onEditLift: (dayId: String, exerciseId: String) -> Unit, onBack: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    var adding by remember { mutableStateOf<String?>(null) }
    SubScreen("Edit plan", onBack, snackbar) {
        val p = current?.plan ?: return@SubScreen
        Muted("Every change saves a new plan version. History is never changed or deleted.")
        vm.error?.let { Text(it, color = Lift.colors.warn, fontWeight = FontWeight.SemiBold) }
        p.days.forEach { d ->
            TitledCard(d.name) {
                d.blocks.forEachIndexed { bi, b ->
                    if (bi > 0) HorizontalDivider(color = Lift.colors.line)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Notes.blockHeader(d, bi), fontSize = 12.sp, color = Lift.colors.muted, modifier = Modifier.weight(1f))
                        SmallButton("↑", "Move block ${bi + 1} up", enabled = bi > 0) { vm.moveBlock(d.id, bi, -1) }
                        SmallButton("↓", "Move block ${bi + 1} down", enabled = bi < d.blocks.size - 1) { vm.moveBlock(d.id, bi, 1) }
                    }
                    b.lifts.forEachIndexed { li, l ->
                        val ex = p.exercise(l.exercise)!!
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                PlanDiff.blockLabel(bi, li, b.lifts.size),
                                fontFamily = DataFamily,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(ex.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Muted("${l.sets} × ${l.repMin}–${l.repMax} · RIR ${l.rirRange.display} · ${l.restAfterSec} s")
                            }
                            TextButton(onClick = {
                                onEditLift(d.id, ex.id)
                            }, modifier = Modifier.heightIn(min = 48.dp).testTag("edit-${d.id}-${ex.id}")) {
                                Text("Edit")
                            }
                        }
                    }
                }
                OutlinedButton(onClick = {
                    adding = d.id
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add-${d.id}")) {
                    Text("Add a lift to ${d.name}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    adding?.let { dayId -> AddLiftDialog(vm, dayId) { adding = null } }
}

@Composable
private fun SmallButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** Add a lift: one done before (current or past) keeps its history; a new one gets a new id. */
@Composable
private fun AddLiftDialog(vm: EditorViewModel, dayId: String, onDone: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val all by vm.exercises.collectAsStateWithLifecycle()
    val day = current?.plan?.day(dayId)
    val onDay = day?.lifts?.map { it.exercise }?.toSet().orEmpty()
    val choices = all.filter { it.id !in onDay }.sortedBy { it.name }
    var existing by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var load by remember { mutableStateOf(Load.TOTAL) }
    var step by remember { mutableStateOf("2.5") }
    var sets by remember { mutableStateOf("3") }
    var lo by remember { mutableStateOf("8") }
    var hi by remember { mutableStateOf("12") }
    var rir by remember { mutableStateOf("1-2") }
    var rest by remember { mutableStateOf("90") }
    AlertDialog(
        onDismissRequest = {
            vm.error = null
            onDone()
        },
        title = { Text("Add a lift to ${day?.name.orEmpty()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (choices.isNotEmpty()) {
                    Choice(
                        "A lift you’ve done before",
                        listOf<Pair<String?, String>>(null to "A new lift") + choices.map { it.id to it.name },
                        existing,
                    ) {
                        existing = it
                    }
                }
                if (existing == null) {
                    Field("Name", name, "add-name") { name = it }
                    Choice("Weight means", LOAD_OPTIONS, load) { load = it }
                    Field("Weight jump (kg)", step, "add-step", decimal = true) { step = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Sets", sets, "add-sets", Modifier.weight(1f), number = true) { sets = it }
                    Field("Rest (sec)", rest, "add-rest", Modifier.weight(1f), number = true) { rest = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Reps from", lo, "add-lo", Modifier.weight(1f), number = true) { lo = it }
                    Field("Reps to", hi, "add-hi", Modifier.weight(1f), number = true) { hi = it }
                }
                Field("RIR target", rir, "add-rir") { rir = it }
                Muted("It's added as its own block at the end of the day. Use Edit to pair it with another lift.")
                vm.error?.let { Text(it, color = Lift.colors.warn, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.add(dayId, existing, name, load, step, sets, lo, hi, rir, rest, onDone)
            }, modifier = Modifier.testTag("add-confirm")) {
                Text("Add", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                vm.error = null
                onDone()
            }) { Text("Cancel") }
        },
    )
}
