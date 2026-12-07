package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Plates
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.HelpButton
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

/**
 * The inline logger (SPEC 8 screen 2, DECISIONS P64): weight stepper and plates, then the sets.
 * Saved sets are rows (tap to correct); the next set is a card with a reps stepper that starts
 * at today's aim, so a set done as planned is one tap on Done. Done saves, starts the timer and
 * moves on, which may be to another lift. Then the notes and the lift's buttons.
 */
@Composable
fun LiftPanel(vm: WorkoutViewModel, day: DayModel, block: BlockModel, l: LiftModel, onProgress: (() -> Unit)?, onEdit: (() -> Unit)?) {
    val c = Lift.colors
    val dayId = day.day.id
    val d = vm.draft(dayId, l)
    val ex = l.eff.exercise
    val weight = Format.parseWeight(d.weight)
    val weightFocus = remember { FocusRequester() }
    val activeSet = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val effort = vm.trackEffort()

    // Where the app sends you after a set: the weight if it's still empty (it needs typing),
    // else the next set's card, scrolled into view with the keyboard closed (one tap to log).
    val target = vm.focus
    LaunchedEffect(target, l.id) {
        if (target != null && target.exerciseId == l.id) {
            vm.focus = null
            if (target.setIndex < 0 || d.weight.isBlank()) {
                runCatching { weightFocus.requestFocus() }
            } else {
                focusManager.clearFocus()
                delay(250) // let the panel finish opening
                runCatching { activeSet.bringIntoView() }
            }
        }
    }

    Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (l.skipped) {
            Banner(
                "Skipped today: it won’t come up next. Log a set if you do it after all.",
                Tone.NEUTRAL,
                icon = R.drawable.ms_skip_next,
                action = {
                    TextButton(onClick = { vm.unskipLift(dayId, l) }, modifier = Modifier.heightIn(min = 48.dp).testTag("unskip-${l.id}")) {
                        Text("Undo")
                    }
                },
            )
        }
        Surface(shape = RoundedCornerShape(20.dp), color = c.sunken) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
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
                            placeholder = "?",
                            modifier = Modifier.weight(1f).testTag("weight-${l.id}"),
                            height = 56.dp,
                            textStyle = BigNumber.copy(fontSize = 34.sp, lineHeight = 34.sp),
                            decimal = true,
                            imeAction = ImeAction.Done,
                            onIme = { focusManager.clearFocus() },
                            focusRequester = weightFocus,
                            shape = RoundedCornerShape(18.dp),
                        )
                        StepButton(R.drawable.ms_add, "Raise by ${Format.num(ex.incrementKg)} kg") { vm.stepWeight(dayId, l, 1) }
                    }
                    if (d.weight.isBlank()) {
                        Text(
                            "Type the weight you’re using. Not sure? Start light: you can change it for the next set.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Plates.forWeight(ex, weight)?.let { PlateDiagram(it) }
                }

                // Sets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Sets", style = MaterialTheme.typography.labelLarge, color = c.muted, modifier = Modifier.weight(1f))
                        Text(
                            "${minOf(l.logged, d.reps.size)} of ${d.reps.size} done",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        HelpButton(Term.SETS)
                    }
                    val todaySets = l.suggestion.today?.sets.orEmpty()
                    d.reps.indices.forEach { i ->
                        when {
                            i < l.logged -> todaySets.getOrNull(i)?.let { s -> SavedSetRow(vm, dayId, l, i, s, effort) }
                            i == l.logged ->
                                NextSetCard(
                                    vm = vm,
                                    day = day,
                                    l = l,
                                    i = i,
                                    reps = d.reps[i],
                                    rir = d.rir.getOrElse(i) { "" },
                                    effort = effort,
                                    onDone = {
                                        focusManager.clearFocus()
                                        vm.setDone(day, l, i)
                                    },
                                    modifier = Modifier.bringIntoViewRequester(activeSet),
                                )
                            else -> LaterSetRow(i, d.reps[i])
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

        // Notes (SPEC 6.5), each with its "?" where a gym word needs explaining.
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
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(n.label, style = MaterialTheme.typography.labelMedium, color = if (n.warn) c.warn else c.muted)
                        Text(
                            n.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (n.warn) c.warn else c.ink,
                            fontWeight = if (n.warn) FontWeight.SemiBold else null,
                        )
                    }
                    noteTerm(n.label)?.let { HelpButton(it, Modifier.padding(top = 0.dp)) }
                }
            }
        }
        TonalButton(
            "Watch how to do it",
            {
                if (!Links.open(context, Links.howToUri(ex.name))) vm.message("No app on this phone can open videos.")
            },
            Modifier.fillMaxWidth().testTag("how-to-${l.id}"),
            icon = R.drawable.ms_play_circle,
        )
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
        // Machine taken, it hurts, or out of time (DECISIONS P73). Undo is on the banner above.
        if (!l.finished) {
            OutlineButton(
                "Skip it today",
                { vm.skipLift(day, l) },
                Modifier.fillMaxWidth().testTag("skip-${l.id}"),
                icon = R.drawable.ms_skip_next,
            )
        }
    }
}

private fun noteIcon(label: String): Int =
    when (label) {
        "Stuck" -> R.drawable.ms_warning
        "Warm-up" -> R.drawable.ms_local_fire_department
        "Effort" -> R.drawable.ms_speed
        "Tip" -> R.drawable.ms_lightbulb
        "Rest" -> R.drawable.ms_timer
        "Can’t do it? Swap for" -> R.drawable.ms_swap_horiz
        "One side at a time" -> R.drawable.ms_back_hand
        "Drop set", "Myo-reps", "Partials" -> R.drawable.ms_bolt
        else -> R.drawable.ms_info
    }

/** The gym word a note uses, if it has an explanation. */
private fun noteTerm(label: String): Term? =
    when (label) {
        "Stuck" -> Term.STUCK
        "Warm-up" -> Term.WARMUP
        "Effort" -> Term.REPS_SPARE
        "Drop set", "Myo-reps", "Partials" -> Term.TECHNIQUES
        else -> null
    }

@Composable
private fun StepButton(icon: Int, label: String, size: Dp = 56.dp, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.size(size),
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) { Sym(icon, label, size = if (size >= 56.dp) 28.dp else 24.dp) }
}

/** A saved set: what was done, in green. Tap to correct it (DECISIONS D1, P44). */
@Composable
private fun SavedSetRow(vm: WorkoutViewModel, dayId: String, l: LiftModel, i: Int, s: LoggedSet, effort: Boolean) {
    val c = Lift.colors
    val load = l.eff.exercise.load
    val what =
        buildString {
            append("${s.reps} ${if (s.reps == 1) "rep" else "reps"} · ${Weights.label(load, s.weightKg)}")
            if (effort && s.rir != null) append(" · ${s.rir} spare")
        }
    Surface(
        onClick = { vm.startCorrection(dayId, l, i) },
        shape = MaterialTheme.shapes.medium,
        color = c.goodBg,
        contentColor = c.onGoodBg,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Set ${i + 1}: $what, saved. Tap to change it." }
                .testTag("done-${l.id}-$i"),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Sym(R.drawable.ms_check_circle_fill1, null, size = 22.dp)
            Text("Set ${i + 1}", style = MaterialTheme.typography.labelLarge)
            Text(
                what,
                style = TextStyle(fontFamily = DataFamily, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
            Sym(R.drawable.ms_edit, null, size = 18.dp)
        }
    }
}

/** A set after the next one: just its number and aim, faint. */
@Composable
private fun LaterSetRow(i: Int, reps: String) {
    val c = Lift.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Set ${i + 1}", style = MaterialTheme.typography.labelLarge, color = c.muted, modifier = Modifier.weight(1f))
        Text("aim $reps reps", style = MaterialTheme.typography.bodyMedium, color = c.muted)
    }
}

/**
 * The set to do now: a reps stepper that starts at today's aim, reps spare when "Track effort"
 * is on, and one big Done that saves it and starts the rest.
 */
@Composable
private fun NextSetCard(
    vm: WorkoutViewModel,
    day: DayModel,
    l: LiftModel,
    i: Int,
    reps: String,
    rir: String,
    effort: Boolean,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    val c = Lift.colors
    val dayId = day.day.id
    val rest = Format.clock(l.eff.restSec)
    val aim = l.suggestion.aims.getOrNull(i)
    val lastOfDay = day.setsTotal - day.setsDone <= 1
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(2.dp, c.accent),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Set ${i + 1} of ${maxOf(l.eff.sets, i + 1)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.accentText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (aim != null) "aim $aim" else "${l.eff.repMin}–${l.eff.repMax} reps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                )
            }
            Text("Reps you did", style = MaterialTheme.typography.labelLarge, color = c.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StepButton(R.drawable.ms_remove, "One rep less") { vm.stepReps(dayId, l, i, -1) }
                NumberBox(
                    value = reps,
                    onValueChange = { vm.editReps(dayId, l, i, it) },
                    label = "Set ${i + 1} reps" + if (aim != null) ", aim $aim" else "",
                    textStyle = BigNumber.copy(fontSize = 34.sp, lineHeight = 34.sp),
                    height = 56.dp,
                    imeAction = ImeAction.Done,
                    onIme = onDone,
                    container = c.sunken,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f).testTag("reps-${l.id}-$i"),
                )
                StepButton(R.drawable.ms_add, "One rep more") { vm.stepReps(dayId, l, i, 1) }
            }
            if (effort) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Reps spare", style = MaterialTheme.typography.labelLarge, color = c.muted)
                        Text("optional · aim ${l.eff.rir.display}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    StepButton(R.drawable.ms_remove, "One less rep spare", size = 48.dp) { vm.stepRir(dayId, l, i, -1) }
                    NumberBox(
                        value = rir,
                        onValueChange = { vm.editRir(dayId, l, i, it) },
                        label = "Set ${i + 1} reps spare, optional",
                        placeholder = "–",
                        textStyle = TextStyle(fontFamily = DataFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        onIme = onDone,
                        container = c.sunken,
                        modifier = Modifier.width(56.dp).testTag("rir-${l.id}-$i"),
                    )
                    StepButton(R.drawable.ms_add, "One more rep spare", size = 48.dp) { vm.stepRir(dayId, l, i, 1) }
                }
            }
            Button(
                onClick = onDone,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription =
                                if (lastOfDay) "Save set ${i + 1}, the last of the workout" else "Save set ${i + 1} and start $rest rest"
                        }.testTag("done-${l.id}-$i"),
            ) {
                Sym(R.drawable.ms_check, null)
                Text(
                    if (lastOfDay) "  Done · finish workout" else "  Done · rest $rest",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
            }
        }
    }
}
