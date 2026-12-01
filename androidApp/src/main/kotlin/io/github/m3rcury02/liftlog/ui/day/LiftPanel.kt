package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Plates
import io.github.m3rcury02.liftlog.engine.Suggestion
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Caps
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * The inline logger (SPEC 8 screen 2): weight stepper and plates, one column per set (reps,
 * optional RIR, Done), then the notes. Done saves, starts the timer and moves the cursor on.
 */
@Composable
fun LiftPanel(vm: WorkoutViewModel, day: DayModel, block: BlockModel, l: LiftModel, onProgress: (() -> Unit)?, onEdit: (() -> Unit)?) {
    val c = Lift.colors
    val dayId = day.day.id
    val d = vm.draft(dayId, l)
    val ex = l.eff.exercise
    val weight = Format.parseWeight(d.weight)
    val weightFocus = remember { FocusRequester() }
    val repFocus = remember(d.reps.size) { List(d.reps.size) { FocusRequester() } }
    val todaySets = l.suggestion.today?.sets.orEmpty()

    // Move the cursor where it was asked to go: a set's reps, or the weight if that's still empty.
    val target = vm.focus
    LaunchedEffect(target, l.id) {
        if (target != null && target.exerciseId == l.id) {
            val req = if (target.setIndex < 0 || d.weight.isBlank()) weightFocus else repFocus.getOrNull(target.setIndex)
            runCatching { req?.requestFocus() }
            vm.focus = null
        }
    }

    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().background(c.sunken, RoundedCornerShape(12.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Weight
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Caps("Weight")
                    Spacer(Modifier.weight(1f))
                    Text(Weights.unitLabel(ex.load), fontSize = 12.sp, color = c.muted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", "Lower by ${Format.num(ex.incrementKg)} kg") { vm.stepWeight(dayId, l, -1) }
                    NumberBox(
                        value = d.weight,
                        onValueChange = { vm.editWeight(dayId, l, it) },
                        label = "Weight, ${Weights.unitLabel(ex.load)}",
                        modifier = Modifier.weight(1f).testTag("weight-${l.id}"),
                        height = 52.dp,
                        textStyle = BigNumber,
                        decimal = true,
                        imeAction = ImeAction.Next,
                        onIme = { repFocus.getOrNull(l.logged)?.let { runCatching { it.requestFocus() } } },
                        focusRequester = weightFocus,
                    )
                    StepButton("+", "Raise by ${Format.num(ex.incrementKg)} kg") { vm.stepWeight(dayId, l, 1) }
                }
                Plates.forWeight(ex, weight)?.let { PlateDiagram(it) }
            }

            // Sets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Caps("Reps per set")
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (l.suggestion is Suggestion.FirstTime) "RIR is optional" else "faint numbers are today’s aim; RIR is optional",
                        fontSize = 12.sp,
                        color = c.muted,
                    )
                }
                val aims = l.suggestion.aims
                d.reps.indices.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { i ->
                            SetColumn(
                                vm = vm,
                                day = day,
                                l = l,
                                i = i,
                                reps = d.reps[i],
                                rir = d.rir.getOrElse(i) { "" },
                                aim = aims.getOrNull(i)?.toString() ?: "",
                                savedWeight = todaySets.getOrNull(i)?.weightKg,
                                stepperWeight = weight,
                                focus = repFocus[i],
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                vm.errors["${day.today}|$dayId|${l.id}"]?.let {
                    Text(
                        it,
                        color = c.warn,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }

            // Notes (SPEC 6.5)
            val notes =
                Notes.forLift(l.eff, l.suggestion, l.stalled, block.block, weight, day.program) { id ->
                    day.program.plan.exercise(id)?.name ?: id
                }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.forEach { n ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Caps(n.label, color = if (n.warn) c.warn else c.muted)
                        Text(
                            n.text,
                            fontSize = 14.sp,
                            color = if (n.warn) c.warn else c.ink,
                            fontWeight = if (n.warn) FontWeight.SemiBold else null,
                        )
                    }
                }
            }
        }
        if (onProgress != null || onEdit != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onProgress != null) {
                    OutlinedButton(onClick = onProgress, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Progress" + if (l.sessions > 0) " · ${l.sessions}" else "", fontWeight = FontWeight.Bold)
                    }
                }
                if (onEdit != null) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Edit lift", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepButton(text: String, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.size(52.dp).semantics { contentDescription = label },
        shape = RoundedCornerShape(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) { Text(text, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SetColumn(
    vm: WorkoutViewModel,
    day: DayModel,
    l: LiftModel,
    i: Int,
    reps: String,
    rir: String,
    aim: String,
    savedWeight: Double?,
    stepperWeight: Double?,
    focus: FocusRequester,
    modifier: Modifier,
) {
    val c = Lift.colors
    val dayId = day.day.id
    val logged = i < l.logged
    val isNext = i == l.logged
    val rest = Format.clock(l.eff.restSec)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Set ${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.muted)
        if (logged) {
            // Saved: shown, not edited here. Tap "Saved" to correct it (DECISIONS D1).
            Text(
                l.suggestion.today?.sets?.getOrNull(i)?.reps?.toString() ?: reps,
                style = TextStyle(fontFamily = DataFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(c.surface, RoundedCornerShape(10.dp))
                        .border(1.dp, c.good, RoundedCornerShape(10.dp))
                        .padding(top = 10.dp)
                        .semantics { contentDescription = "Set ${i + 1}: ${l.suggestion.today?.sets?.getOrNull(i)?.reps} reps, saved" },
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        } else {
            NumberBox(
                value = reps,
                onValueChange = { vm.editReps(dayId, l, i, it) },
                label = "Set ${i + 1} reps" + if (aim.isNotEmpty()) ", aim $aim" else "",
                placeholder = aim,
                textStyle = TextStyle(fontFamily = DataFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                imeAction = ImeAction.Done,
                onIme = { vm.setDone(day, l, i) },
                focusRequester = focus,
                modifier = Modifier.testTag("reps-${l.id}-$i"),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("RIR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.muted)
            if (logged) {
                Text(
                    l.suggestion.today?.sets?.getOrNull(i)?.rir?.toString() ?: "–",
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else {
                NumberBox(
                    value = rir,
                    onValueChange = { vm.editRir(dayId, l, i, it) },
                    label = "Set ${i + 1} reps in reserve, optional",
                    placeholder = l.eff.rir.display,
                    height = 36.dp,
                    textStyle = TextStyle(fontSize = 16.sp),
                    onIme = { vm.setDone(day, l, i) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // A saved set done at another weight than the stepper shows (D1).
        if (logged && savedWeight != null && stepperWeight != null && savedWeight != stepperWeight) {
            Text("@ ${Format.num(savedWeight)} kg", fontSize = 11.sp, color = c.muted)
        }
        val doneLabel = if (logged) "Set ${i + 1} saved. Tap to change it." else "Save set ${i + 1} and start $rest rest"
        if (isNext) {
            Button(
                onClick = { vm.setDone(day, l, i) },
                modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                        contentDescription = doneLabel
                    }.testTag("done-${l.id}-$i"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
            ) { Text("Done", fontWeight = FontWeight.Bold) }
        } else if (logged) {
            Button(
                onClick = { vm.startCorrection(dayId, l, i) },
                modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                        contentDescription = doneLabel
                    }.testTag("done-${l.id}-$i"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.goodBg, contentColor = c.good),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
            ) { Text("✓ Saved", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        } else {
            OutlinedButton(
                onClick = { vm.setDone(day, l, i) },
                modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                        contentDescription = doneLabel
                    }.testTag("done-${l.id}-$i"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
            ) { Text("Done", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
}
