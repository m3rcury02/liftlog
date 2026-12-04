package io.github.m3rcury02.liftlog.ui.editor

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.segmentShape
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
        val c = Lift.colors
        Banner("Every change saves a new plan version. History is never changed or deleted.", Tone.NEUTRAL, icon = R.drawable.ms_history)
        vm.error?.let { Banner(it, Tone.WARN, icon = R.drawable.ms_warning) }
        p.days.forEach { d ->
            TitledCard(d.name, icon = R.drawable.ms_calendar_month) {
                d.blocks.forEachIndexed { bi, b ->
                    Row(Modifier.padding(top = if (bi > 0) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Notes.blockHeader(d, bi),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.muted,
                            modifier = Modifier.weight(1f),
                        )
                        MoveButton(R.drawable.ms_arrow_upward, "Move block ${bi + 1} up", enabled = bi > 0) { vm.moveBlock(d.id, bi, -1) }
                        MoveButton(R.drawable.ms_arrow_downward, "Move block ${bi + 1} down", enabled = bi < d.blocks.size - 1) {
                            vm.moveBlock(d.id, bi, 1)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        b.lifts.forEachIndexed { li, l ->
                            val ex = p.exercise(l.exercise)!!
                            Surface(
                                onClick = { onEditLift(d.id, ex.id) },
                                shape = segmentShape(li, b.lifts.size, outer = 16.dp, inner = 4.dp),
                                color = c.sunken,
                                modifier = Modifier.fillMaxWidth().testTag("edit-${d.id}-${ex.id}"),
                            ) {
                                Row(
                                    Modifier.heightIn(min = 56.dp).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        Modifier.size(
                                            34.dp,
                                        ).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            PlanDiff.blockLabel(bi, li, b.lifts.size),
                                            fontFamily = DataFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            ex.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Muted(
                                            "${l.sets} × ${l.repMin}–${l.repMax} · ${l.rirRange.display}\u00A0spare · ${l.restAfterSec}\u00A0s",
                                        )
                                    }
                                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                        Sym(R.drawable.ms_edit, "Edit ${ex.name}", tint = c.muted, size = 22.dp)
                                    }
                                }
                            }
                        }
                    }
                }
                TonalButton("Add a lift to ${d.name}", {
                    adding = d.id
                }, Modifier.fillMaxWidth().padding(top = 4.dp).testTag("add-${d.id}"), icon = R.drawable.ms_add)
            }
        }
    }
    adding?.let { dayId -> AddLiftDialog(vm, dayId) { adding = null } }
}

@Composable
private fun MoveButton(
    @DrawableRes icon: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
        Sym(icon, label, size = 22.dp)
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
        icon = { Sym(R.drawable.ms_add, null) },
        title = { Text("Add a lift to ${day?.name.orEmpty()}", style = MaterialTheme.typography.titleLarge) },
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
                Field("Reps spare (RIR)", rir, "add-rir") { rir = it }
                Muted("It's added as its own block at the end of the day. Use Edit to pair it with another lift.")
                vm.error?.let { Banner(it, Tone.WARN, icon = R.drawable.ms_warning) }
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.add(dayId, existing, name, load, step, sets, lo, hi, rir, rest, onDone)
            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.testTag("add-confirm")) {
                Text("Add", style = MaterialTheme.typography.labelLarge)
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
