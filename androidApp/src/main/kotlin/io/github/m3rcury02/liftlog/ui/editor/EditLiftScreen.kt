package io.github.m3rcury02.liftlog.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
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
        TitledCard("Exercise", icon = R.drawable.ms_fitness_center) {
            Field("Name", f.name, "edit-name") { vm.form = f.copy(name = it) }
            Muted("On $dayName. Renaming keeps this lift’s history.")
            Choice("Weight means", LOAD_OPTIONS, f.load) { vm.form = f.copy(load = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Weight jump (kg)", f.step, "edit-step", Modifier.weight(1f), decimal = true) { vm.form = f.copy(step = it) }
                Field("Bar weight (kg)", f.bar, "edit-bar", Modifier.weight(1f), decimal = true) { vm.form = f.copy(bar = it) }
            }
            Muted("Set the weight jump to the smallest step your gym has. Bar weight shows which plates to load; 0 turns it off.")
        }
        TitledCard("On $dayName", icon = R.drawable.ms_checklist) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Sets", f.sets, "edit-sets", Modifier.weight(1f), number = true) { vm.form = f.copy(sets = it) }
                Field("Rest timer (sec)", f.rest, "edit-rest", Modifier.weight(1f), number = true) { vm.form = f.copy(rest = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Reps from", f.repMin, "edit-repmin", Modifier.weight(1f), number = true) { vm.form = f.copy(repMin = it) }
                Field("Reps to", f.repMax, "edit-repmax", Modifier.weight(1f), number = true) { vm.form = f.copy(repMax = it) }
            }
            Field("Reps spare (RIR)", f.rir, "edit-rir") { vm.form = f.copy(rir = it) }
            Muted("Sets for a normal week. Restbell does fewer in easy weeks and after a long break.")
        }
        TitledCard("Extras", icon = R.drawable.ms_bolt) {
            Choice("Warm-up", WARMUPS, f.warmup) { vm.form = f.copy(warmup = it) }
            Choice("Last-set technique", TECHNIQUES, f.technique) { vm.form = f.copy(technique = it) }
            Field("Cue (optional)", f.cue, "edit-cue") { vm.form = f.copy(cue = it) }
        }
        vm.error?.let {
            Banner(it, Tone.WARN, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, icon = R.drawable.ms_warning)
        }
        BrandButton("Save changes", {
            vm.saveForm(dayId, exerciseId, onBack)
        }, Modifier.fillMaxWidth().testTag("save-lift"), icon = R.drawable.ms_check)
        Muted("Saving makes a new plan version, and a later import will ask before replacing what you changed here.")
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
    TitledCard("Place on ${day.name}", icon = R.drawable.ms_swap_horiz) {
        if (block.lifts.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalButton("Earlier in block", { vm.moveLift(dayId, exerciseId, -1) }, Modifier.weight(1f), enabled = li > 0)
                TonalButton(
                    "Later in block",
                    { vm.moveLift(dayId, exerciseId, 1) },
                    Modifier.weight(1f),
                    enabled =
                        li < block.lifts.size - 1,
                )
            }
            OutlineButton(
                "Take out of the ${if (block.lifts.size == 2) "superset" else "block"}",
                { vm.split(dayId, exerciseId) },
                Modifier.fillMaxWidth(),
                icon = R.drawable.ms_call_split,
            )
        } else if (bi > 0) {
            OutlineButton("Pair with the block above", { vm.joinAbove(dayId, bi) }, Modifier.fillMaxWidth(), icon = R.drawable.ms_merge)
        }
        OutlineButton(
            if (confirm) "Tap again to remove it" else "Remove from ${day.name}",
            { if (confirm) vm.remove(dayId, exerciseId, onRemoved) else confirm = true },
            Modifier.fillMaxWidth().testTag("remove-lift"),
            icon = R.drawable.ms_delete,
            contentColor = Lift.colors.warn,
        )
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
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Lift.colors.lineStrong,
                unfocusedLabelColor = Lift.colors.muted,
            ),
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
    val c = Lift.colors
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, text) ->
                val on = v == selected
                FilterChip(
                    selected = on,
                    onClick = { onSelect(v) },
                    label = { Text(text, style = MaterialTheme.typography.labelLarge) },
                    leadingIcon = if (on) ({ Sym(R.drawable.ms_check, null, size = 18.dp) }) else null,
                    shape = MaterialTheme.shapes.small,
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.inverseOnSurface,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.inverseOnSurface,
                            labelColor = c.ink,
                        ),
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = on, borderColor = c.lineStrong),
                    modifier = Modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                )
            }
        }
    }
}
