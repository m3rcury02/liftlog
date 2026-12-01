package io.github.m3rcury02.liftlog.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import io.github.m3rcury02.liftlog.ui.common.Caps
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

val LOAD_OPTIONS =
    listOf(
        Load.TOTAL to "Total weight",
        Load.PER_DUMBBELL to "Weight of one dumbbell",
        Load.BODYWEIGHT_PLUS to "Weight added to bodyweight",
        Load.ASSISTED to "Assistance (machine or band)",
    )
private val WARMUPS = listOf(Warmup.NONE to "None", Warmup.RAMP to "Ramp (2 sets)", Warmup.LIGHT to "One light set")
private val TECHNIQUES =
    listOf(
        Technique.NONE to "None",
        Technique.DROP to "Drop set",
        Technique.MYO to "Myo-reps",
        Technique.PARTIALS to "Partials",
    )

/** Edit lift (SPEC 8 screen 7): the prescription on this day and the exercise's settings. */
@Composable
fun EditLiftScreen(vm: EditorViewModel, dayId: String, exerciseId: String, onBack: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    LaunchedEffect(current, dayId, exerciseId) { if (vm.form == null && current != null) vm.startEdit(dayId, exerciseId) }
    val f = vm.form
    val dayName = current?.plan?.day(dayId)?.name ?: "Day $dayId"
    SubScreen("Edit lift", onBack = {
        vm.form = null
        vm.error = null
        onBack()
    }) {
        if (f == null) return@SubScreen
        Field("Name", f.name, "edit-name") { vm.form = f.copy(name = it) }
        Muted("On $dayName. Renaming keeps this lift’s history.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Sets", f.sets, "edit-sets", Modifier.weight(1f), number = true) { vm.form = f.copy(sets = it) }
            Field("Rest timer (sec)", f.rest, "edit-rest", Modifier.weight(1f), number = true) { vm.form = f.copy(rest = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Reps from", f.repMin, "edit-repmin", Modifier.weight(1f), number = true) { vm.form = f.copy(repMin = it) }
            Field("Reps to", f.repMax, "edit-repmax", Modifier.weight(1f), number = true) { vm.form = f.copy(repMax = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("RIR target", f.rir, "edit-rir", Modifier.weight(1f)) { vm.form = f.copy(rir = it) }
            Field("Weight jump (kg)", f.step, "edit-step", Modifier.weight(1f), decimal = true) { vm.form = f.copy(step = it) }
        }
        Field("Bar weight (kg, 0 = none)", f.bar, "edit-bar", decimal = true) { vm.form = f.copy(bar = it) }
        Choice("Weight means", LOAD_OPTIONS, f.load) { vm.form = f.copy(load = it) }
        Choice("Warm-up", WARMUPS, f.warmup) { vm.form = f.copy(warmup = it) }
        Choice("Last-set technique", TECHNIQUES, f.technique) { vm.form = f.copy(technique = it) }
        Field("Cue (optional)", f.cue, "edit-cue") { vm.form = f.copy(cue = it) }
        vm.error?.let {
            Text(
                it,
                color = Lift.colors.warn,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier.semantics {
                        liveRegion =
                            LiveRegionMode.Assertive
                    },
            )
        }
        Button(onClick = {
            vm.saveForm(dayId, exerciseId, onBack)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save-lift")) {
            Text("Save changes", fontWeight = FontWeight.Bold)
        }
        Muted(
            "Sets are the full program; re-entry and deload weeks cut them for you. " +
                "Set the weight jump to the smallest step your gym has. " +
                "Bar weight shows which plates to load; 0 turns it off. " +
                "Saving makes a new plan version, and a later import will ask before replacing what you changed here.",
        )
        LiftArrangement(vm, dayId, exerciseId, onRemoved = onBack)
    }
}

/** Move, split or remove this lift on this day. */
@Composable
private fun LiftArrangement(vm: EditorViewModel, dayId: String, exerciseId: String, onRemoved: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val day = current?.plan?.day(dayId) ?: return
    val bi = day.blocks.indexOfFirst { b -> b.lifts.any { it.exercise == exerciseId } }
    if (bi < 0) return
    val block = day.blocks[bi]
    val li = block.lifts.indexOfFirst { it.exercise == exerciseId }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(4000)
            confirm = false
        }
    }
    TitledCard("Place on ${day.name}") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                vm.moveLift(dayId, exerciseId, -1)
            }, enabled = li > 0, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text("Earlier in block")
            }
            OutlinedButton(
                onClick = { vm.moveLift(dayId, exerciseId, 1) },
                enabled = li < block.lifts.size - 1,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text("Later in block") }
        }
        if (block.lifts.size > 1) {
            OutlinedButton(onClick = { vm.split(dayId, exerciseId) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Take out of the ${if (block.lifts.size == 2) "superset" else "block"}")
            }
        } else if (bi > 0) {
            OutlinedButton(onClick = { vm.joinAbove(dayId, bi) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Pair with the block above")
            }
        }
        OutlinedButton(
            onClick = {
                if (confirm) vm.remove(dayId, exerciseId, onRemoved) else confirm = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("remove-lift"),
        ) {
            Text(
                if (confirm) "Tap again to remove it" else "Remove from ${day.name}",
                color = if (confirm) Lift.colors.warn else Lift.colors.ink,
            )
        }
        Muted("Removing a lift never deletes its history. If it's on no other day, it moves to Past lifts.")
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    tag: String,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    decimal: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType =
                    when {
                        decimal -> KeyboardType.Decimal
                        number -> KeyboardType.Number
                        else -> KeyboardType.Text
                    },
            ),
        modifier = modifier.fillMaxWidth().testTag(tag),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caps(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, text) ->
                FilterChip(selected = v == selected, onClick = {
                    onSelect(v)
                }, label = { Text(text) }, modifier = Modifier.heightIn(min = 48.dp))
            }
        }
    }
}
