package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Plates
import io.github.m3rcury02.liftlog.engine.Suggestion
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TonalButton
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

    Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = RoundedCornerShape(20.dp), color = c.sunken) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                // Weight
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Weight", style = MaterialTheme.typography.labelLarge, color = c.muted)
                        Spacer(Modifier.weight(1f))
                        Text(Weights.unitLabel(ex.load), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StepButton(R.drawable.ms_remove, "Lower by ${Format.num(ex.incrementKg)} kg") { vm.stepWeight(dayId, l, -1) }
                        NumberBox(
                            value = d.weight,
                            onValueChange = { vm.editWeight(dayId, l, it) },
                            label = "Weight, ${Weights.unitLabel(ex.load)}",
                            modifier = Modifier.weight(1f).testTag("weight-${l.id}"),
                            height = 56.dp,
                            textStyle = BigNumber.copy(fontSize = 34.sp, lineHeight = 34.sp),
                            decimal = true,
                            imeAction = ImeAction.Next,
                            onIme = { repFocus.getOrNull(l.logged)?.let { runCatching { it.requestFocus() } } },
                            focusRequester = weightFocus,
                            shape = RoundedCornerShape(18.dp),
                        )
                        StepButton(R.drawable.ms_add, "Raise by ${Format.num(ex.incrementKg)} kg") { vm.stepWeight(dayId, l, 1) }
                    }
                    Plates.forWeight(ex, weight)?.let { PlateDiagram(it) }
                }

                // Sets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Side by side when they fit; the hint drops below the label at 320 dp.
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Reps per set", style = MaterialTheme.typography.labelLarge, color = c.muted)
                        Text(
                            if (l.suggestion is Suggestion.FirstTime) "RIR is optional" else "faint numbers are today’s aim",
                            style = MaterialTheme.typography.bodySmall,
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Sym(R.drawable.ms_warning, null, tint = c.warn, size = 20.dp)
                            Text(
                                it,
                                color = c.warn,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                            )
                        }
                    }
                }
            }
        }

        // Notes (SPEC 6.5)
        val notes =
            Notes.forLift(l.eff, l.suggestion, l.stalled, block.block, weight, day.program) { id ->
                day.program.plan.exercise(id)?.name ?: id
            }
        Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            notes.forEach { n ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Sym(
                        noteIcon(n.label),
                        null,
                        tint = if (n.warn) c.warn else c.accentText,
                        size = 20.dp,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(n.label, style = MaterialTheme.typography.labelMedium, color = if (n.warn) c.warn else c.muted)
                        Text(
                            n.text,
                            style = MaterialTheme.typography.bodyMedium,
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
                    TonalButton(
                        "Progress" + if (l.sessions > 0) " · ${l.sessions}" else "",
                        onProgress,
                        Modifier.weight(1f),
                        icon = R.drawable.ms_monitoring,
                    )
                }
                if (onEdit != null) TonalButton("Edit lift", onEdit, Modifier.weight(1f), icon = R.drawable.ms_edit)
            }
        }
    }
}

private fun noteIcon(label: String): Int =
    when (label) {
        "Stalled" -> R.drawable.ms_warning
        "Warm-up" -> R.drawable.ms_local_fire_department
        "Effort" -> R.drawable.ms_speed
        "Cue" -> R.drawable.ms_lightbulb
        "Rest" -> R.drawable.ms_timer
        "Swaps" -> R.drawable.ms_swap_horiz
        "Arms" -> R.drawable.ms_back_hand
        "Drop set", "Myo-reps", "Partials" -> R.drawable.ms_bolt
        else -> R.drawable.ms_info
    }

@Composable
private fun StepButton(icon: Int, label: String, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.size(56.dp),
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) { Sym(icon, label, size = 28.dp) }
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
    val saved = l.suggestion.today?.sets?.getOrNull(i)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Set ${i + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = if (isNext) c.accentText else c.muted,
        )
        if (logged) {
            // Saved: shown, not edited here. Tap the check to correct it (DECISIONS D1).
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(c.goodBg, MaterialTheme.shapes.medium)
                    .semantics(mergeDescendants = true) { contentDescription = "Set ${i + 1}: ${saved?.reps} reps, saved" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    saved?.reps?.toString() ?: reps,
                    style = TextStyle(fontFamily = DataFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    color = c.onGoodBg,
                )
            }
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
                borderColor = if (isNext) c.accentText.copy(alpha = 0.5f) else Color.Transparent,
                modifier = Modifier.testTag("reps-${l.id}-$i"),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("RIR", style = MaterialTheme.typography.labelSmall, color = c.muted)
            if (logged) {
                Text(
                    saved?.rir?.toString() ?: "–",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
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
                    shape = MaterialTheme.shapes.small,
                )
            }
        }
        // A saved set done at another weight than the stepper shows (D1).
        if (logged && savedWeight != null && stepperWeight != null && savedWeight != stepperWeight) {
            Text("@ ${Format.num(savedWeight)} kg", style = MaterialTheme.typography.labelSmall, color = c.muted)
        }
        val doneLabel = if (logged) "Set ${i + 1} saved. Tap to change it." else "Save set ${i + 1} and start $rest rest"
        val m =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = doneLabel }
                .testTag("done-${l.id}-$i")
        val pad = PaddingValues(horizontal = 2.dp)
        when {
            logged ->
                FilledTonalButton(
                    onClick = { vm.startCorrection(dayId, l, i) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = m,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.goodBg, contentColor = c.onGoodBg),
                    contentPadding = pad,
                ) { Sym(R.drawable.ms_check, null) }
            isNext ->
                Button(
                    onClick = { vm.setDone(day, l, i) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = m,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    contentPadding = pad,
                ) { Text("Done", style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            else ->
                OutlinedButton(
                    onClick = { vm.setDone(day, l, i) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = m,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    contentPadding = pad,
                ) { Text("Done", style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}
