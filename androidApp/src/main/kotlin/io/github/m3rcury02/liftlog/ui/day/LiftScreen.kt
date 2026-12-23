package io.github.m3rcury02.liftlog.ui.day

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.Note
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Plates
import io.github.m3rcury02.liftlog.engine.Suggestion
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.timer.RestTimer
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Arrive
import io.github.m3rcury02.liftlog.ui.common.ChipView
import io.github.m3rcury02.liftlog.ui.common.HelpButton
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.common.StatusLine
import io.github.m3rcury02.liftlog.ui.common.StepButton
import io.github.m3rcury02.liftlog.ui.common.StepLabels
import io.github.m3rcury02.liftlog.ui.common.StepperField
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.isCompact
import io.github.m3rcury02.liftlog.ui.common.softTop
import io.github.m3rcury02.liftlog.ui.rest.RestDock
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataText
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** The running rest and what its buttons do. */
data class RestControls(
    val timer: RestTimer?,
    val onAdjust: (Int) -> Unit,
    val onSkip: () -> Unit,
    val soundOn: Boolean,
    val onSound: (Boolean) -> Unit,
)

/**
 * The logger (SPEC 8 screen 2, DECISIONS P84): one lift fills the screen. Weight and reps are two
 * big steppers that start at today's aim, and Done stays at the bottom with the running rest above
 * it, so a set done as planned is one tap without scrolling. Done saves, starts the rest and moves
 * on, which may be to another lift. Below the steppers: the notes and the lift's other screens.
 */
@Composable
fun LiftScreen(
    vm: WorkoutViewModel,
    day: DayModel,
    l: LiftModel,
    rest: RestControls,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onProgress: () -> Unit,
    onEdit: () -> Unit,
) {
    val block = day.blockOf(l.id) ?: return
    val dayId = day.day.id
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    BackHandler(onBack = onBack)

    val i = l.logged
    val active = i < vm.draft(dayId, l).reps.size
    val done = {
        focusManager.clearFocus()
        vm.setDone(day, l, i)
        // A refused set says why above the button; only a saved one gets the good buzz.
        haptics.performHapticFeedback(if (vm.error(dayId, l.id) == null) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding().testTag("lift-screen")) {
        TopRow(day, rest, onBack)
        Box(Modifier.weight(1f)) {
            Arrive(l.id, Modifier.fillMaxSize(), fromX = 32.dp) {
                LiftBody(vm, day, block, l, active, done, onProgress, onEdit)
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        RestDock(rest.timer, rest.onAdjust, rest.onSkip) { onYellow ->
            vm.error(dayId, l.id)?.let { ErrorLine(it, onDark = rest.timer != null) }
            if (active) {
                DoneButton(day, l, i, onYellow, done)
            } else {
                AfterButton(day, onYellow, onNext = { vm.goTo(it) }, onBack)
            }
        }
    }
}

/** Back, the day and how far along it is, and the timer's sound. */
@Composable
private fun TopRow(day: DayModel, rest: RestControls, onBack: () -> Unit) {
    val c = Lift.colors
    var sound by remember { mutableStateOf(rest.soundOn) }
    Column(Modifier.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("lift-back")) {
                Sym(R.drawable.ms_arrow_back, "Back to ${day.day.name}")
            }
            Text(
                day.day.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            Text(
                "${day.setsDone} of ${day.setsTotal} sets",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                modifier = Modifier.padding(end = 4.dp),
            )
            IconToggleButton(
                checked = sound,
                onCheckedChange = {
                    sound = it
                    rest.onSound(it)
                },
                shapes = IconButtonDefaults.toggleableShapes(),
                colors = IconButtonDefaults.iconToggleButtonColors(contentColor = c.muted, checkedContentColor = c.ink),
                modifier = Modifier.semantics { stateDescription = if (sound) "On" else "Off" },
            ) { Sym(if (sound) R.drawable.ms_volume_up else R.drawable.ms_volume_off, "Timer sound") }
        }
        LinearProgressIndicator(
            progress = { fraction(day) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clearAndSetSemantics { },
            color = c.accent,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

fun fraction(day: DayModel): Float = if (day.setsTotal == 0) 0f else (day.setsDone.toFloat() / day.setsTotal).coerceIn(0f, 1f)

@Composable
private fun LiftBody(
    vm: WorkoutViewModel,
    day: DayModel,
    block: BlockModel,
    l: LiftModel,
    active: Boolean,
    onDone: () -> Unit,
    onProgress: () -> Unit,
    onEdit: () -> Unit,
) {
    val c = Lift.colors
    val dayId = day.day.id
    val d = vm.draft(dayId, l)
    val weight = Format.parseWeight(d.weight)
    val weightFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val compact = isCompact()
    val i = l.logged

    // Where the app sends you after a set: the weight if it's still empty (it needs typing), else
    // the top, with the keyboard closed (one tap to log).
    val target = vm.focus
    LaunchedEffect(target, l.id) {
        if (target != null && target.exerciseId == l.id) {
            vm.focus = null
            if (target.setIndex < 0 || d.weight.isBlank()) {
                runCatching { weightFocus.requestFocus() }
            } else {
                focusManager.clearFocus()
                scroll.animateScrollTo(0)
            }
        }
    }

    val notes =
        Notes.forLift(l.eff, l.suggestion, l.stalled, block.block, weight, day.program) { id ->
            day.program.plan.exercise(id)?.name ?: id
        }
    // Warm-up sets come before set 1, so they're above the steppers until it's done.
    val warmup = notes.firstOrNull { it.label == "Warm-up" }?.takeIf { active && i == 0 }

    Column(
        Modifier
            .fillMaxSize()
            .softTop(MaterialTheme.colorScheme.background, 8.dp)
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
    ) {
        if (block.lifts.size > 1) BlockSwitch(block, l) { vm.openLift = it.id }
        LiftHead(l, compact)
        warmup?.let { WarmupLine(it) }
        SetPills(vm, dayId, l, d)
        if (active) {
            val ex = l.eff.exercise
            val unit = Weights.unitLabel(ex.load)
            StepperField(
                value = d.weight,
                onValueChange = { vm.editWeight(dayId, l, it) },
                label = "Weight, $unit",
                caption = unit,
                steps = StepLabels("Lower by ${Format.num(ex.incrementKg)} kg", "Raise by ${Format.num(ex.incrementKg)} kg"),
                onStep = { vm.stepWeight(dayId, l, it) },
                onIme = { focusManager.clearFocus() },
                fieldModifier = Modifier.testTag("weight-${l.id}"),
                placeholder = "?",
                decimal = true,
                focusRequester = weightFocus,
                compact = compact,
            )
            // On a first time the advice above already says how to pick one.
            if (d.weight.isBlank() && l.suggestion !is Suggestion.FirstTime) {
                Text(
                    "Type the weight you’re using. Not sure? Start light: you can change it for the next set.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            val aim = l.suggestion.aims.getOrNull(i)
            StepperField(
                value = d.reps[i],
                onValueChange = { vm.editReps(dayId, l, i, it) },
                label = "Set ${i + 1} reps" + if (aim != null) ", aim $aim" else "",
                caption = if (aim != null) "reps · aim $aim" else "reps · ${l.eff.repMin}–${l.eff.repMax}",
                steps = StepLabels("One rep less", "One rep more"),
                onStep = { vm.stepReps(dayId, l, i, it) },
                onIme = onDone,
                fieldModifier = Modifier.testTag("reps-${l.id}-$i"),
                compact = compact,
            )
            if (vm.trackEffort()) EffortRow(vm, dayId, l, i, d.rir.getOrElse(i) { "" }, onDone)
            // Under the steppers, so those stay in the same place for every lift.
            Plates.forWeight(ex, weight)?.let { Box(Modifier.padding(horizontal = 4.dp)) { PlateDiagram(it) } }
        }

        LiftCard(Modifier.padding(top = 6.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                notes.filter { it != warmup }.forEach { NoteRow(it) }
            }
        }
        TonalButton(
            "Watch how to do it",
            {
                if (!Links.open(context, Links.howToUri(l.eff.exercise.name))) vm.message("No app on this phone can open videos.")
            },
            Modifier.fillMaxWidth().testTag("how-to-${l.id}"),
            icon = R.drawable.ms_play_circle,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TonalButton(
                "Progress" + if (l.sessions > 0) " · ${l.sessions}" else "",
                onProgress,
                Modifier.weight(1f),
                icon = R.drawable.ms_monitoring,
            )
            TonalButton("Edit lift", onEdit, Modifier.weight(1f), icon = R.drawable.ms_edit)
        }
        Spacer(Modifier.padding(bottom = 8.dp))
    }
}

/** The lifts of a superset side by side, each with its sets done; tap one to log it. */
@Composable
private fun BlockSwitch(block: BlockModel, open: LiftModel, onOpen: (LiftModel) -> Unit) {
    val c = Lift.colors
    val s = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        block.lifts.forEach { l ->
            val on = l.id == open.id
            Surface(
                onClick = { if (!on) onOpen(l) },
                shape = MaterialTheme.shapes.medium,
                color = if (on) s.inverseSurface else s.surfaceContainerHighest,
                contentColor = if (on) s.inverseOnSurface else s.onSurface,
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics {
                            role = Role.Tab
                            selected = on
                            contentDescription = "${l.label}, ${l.eff.exercise.name}, ${l.logged} of ${l.eff.sets} sets done"
                        }.testTag("switch-${l.id}"),
            ) {
                Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp).clearAndSetSemantics { }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        if (l.complete) {
                            Sym(R.drawable.ms_check, null, size = 18.dp)
                        } else {
                            Text("${l.logged}/${l.eff.sets}", style = DataText.copy(fontSize = 13.sp))
                        }
                    }
                    Text(
                        l.eff.exercise.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                        color = if (on) s.inverseOnSurface else c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The lift's name, today's advice and last time's sets. The steppers below hold today's weight and reps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiftHead(l: LiftModel, compact: Boolean) {
    val ex = l.eff.exercise
    val s = l.status
    // "82.5 kg · aim for 6+ reps" is what the steppers already show: then the chip says enough.
    val inSteppers = s.before.isEmpty() && s.bold != null
    val type = MaterialTheme.typography
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(ex.name, style = if (compact) type.headlineSmall else type.headlineMedium, modifier = Modifier.semantics { heading() })
        if (l.logged == 0 && l.suggestion is Suggestion.FirstTime) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("First time: ") }
                    append(s.before.replaceFirstChar { it.lowercase() })
                },
                style = type.bodyMedium,
            )
        } else if (l.logged == 0 && !inSteppers) {
            StatusLine(s)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (l.logged == 0 && inSteppers) s.chips.forEach { ChipView(it) }
            l.suggestion.last?.let {
                Text("Last: ${Weights.sessionText(ex.load, it)}", style = type.bodyMedium, color = Lift.colors.muted)
            }
        }
    }
}

/** "3 sets × 8–12 reps · per dumbbell". The effort is in the logger's notes, and in the advice on easy weeks. */
fun prescription(l: LiftModel): String {
    val tag =
        when (l.eff.exercise.load) {
            Load.PER_DUMBBELL -> "per dumbbell"
            Load.BODYWEIGHT_PLUS -> "bodyweight"
            Load.ASSISTED -> "assisted"
            Load.TOTAL -> null
        }
    val sets = if (l.eff.sets == 1) "1 set" else "${l.eff.sets} sets"
    return listOfNotNull("$sets × ${l.eff.repMin}–${l.eff.repMax} reps", tag).joinToString(" · ")
}

/** Every set of the lift in a row: saved ones in green (tap to correct), the one to do now outlined, later ones faint. */
@Composable
private fun SetPills(vm: WorkoutViewModel, dayId: String, l: LiftModel, d: io.github.m3rcury02.liftlog.ui.Draft) {
    val sets = l.suggestion.today?.sets.orEmpty()
    val perRow = if (d.reps.size <= 4) d.reps.size else 4
    if (perRow == 0) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        d.reps.indices.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { i ->
                    val saved = if (i < l.logged) sets.getOrNull(i) else null
                    if (saved != null) {
                        SavedPill(vm, l, i, saved, vm.trackEffort(), Modifier.weight(1f))
                    } else {
                        OpenPill(i, d.reps[i], now = i == l.logged, Modifier.weight(1f))
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A saved set. Tap to correct it (DECISIONS D1, P44). */
@Composable
private fun SavedPill(vm: WorkoutViewModel, l: LiftModel, i: Int, s: LoggedSet, effort: Boolean, modifier: Modifier) {
    val c = Lift.colors
    val what =
        buildString {
            append("${s.reps} ${if (s.reps == 1) "rep" else "reps"} · ${Weights.label(l.eff.exercise.load, s.weightKg)}")
            if (effort && s.rir != null) append(" · ${s.rir} spare")
        }
    Surface(
        onClick = { vm.startCorrection(l, i) },
        shape = MaterialTheme.shapes.medium,
        color = c.goodBg,
        contentColor = c.onGoodBg,
        modifier =
            modifier
                .semantics { contentDescription = "Set ${i + 1}: $what, saved. Tap to change it." }
                .testTag("done-${l.id}-$i"),
    ) {
        PillText("Set ${i + 1}", "${Format.num(s.weightKg)} × ${s.reps}", c.onGoodBg, R.drawable.ms_check)
    }
}

@Composable
private fun OpenPill(i: Int, reps: String, now: Boolean, modifier: Modifier) {
    val c = Lift.colors
    val s = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (now) c.accentSoft else s.surfaceContainerHigh, label = "pill")
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = if (now) BorderStroke(2.dp, c.accent) else null,
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription = if (now) "Set ${i + 1}, the one to do now" else "Set ${i + 1}, later: $reps reps"
            },
    ) { PillText("Set ${i + 1}", if (now) "Now" else "$reps reps", if (now) c.ink else c.muted, null) }
}

@Composable
private fun PillText(top: String, value: String, color: Color, icon: Int?) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            icon?.let { Sym(it, null, tint = color, size = 14.dp) }
            Text(top, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = color, maxLines = 1)
        }
        Text(value, style = DataText, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Reps spare, only with "Track effort" on. */
@Composable
private fun EffortRow(vm: WorkoutViewModel, dayId: String, l: LiftModel, i: Int, rir: String, onDone: () -> Unit) {
    val c = Lift.colors
    LiftCard {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reps spare", style = MaterialTheme.typography.labelLarge)
                Text("optional · aim\u00A0${l.eff.rir.display}", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            StepButton(R.drawable.ms_remove, "One less rep spare", size = 48.dp) { vm.stepRir(dayId, l, i, -1) }
            NumberBox(
                value = rir,
                onValueChange = { vm.editRir(dayId, l, i, it) },
                label = "Set ${i + 1} reps spare, optional",
                placeholder = "–",
                textStyle = BigNumber.copy(fontSize = 26.sp, lineHeight = 28.sp),
                onIme = onDone,
                container = Color.Transparent,
                modifier = Modifier.width(48.dp).testTag("rir-${l.id}-$i"),
            )
            StepButton(R.drawable.ms_add, "One more rep spare", size = 48.dp) { vm.stepRir(dayId, l, i, 1) }
        }
    }
}

/** The warm-up before set 1, in one line or two. */
@Composable
private fun WarmupLine(n: Note) {
    val c = Lift.colors
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sym(noteIcon(n.label), null, tint = c.muted, size = 20.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${n.label}: ") }
                append(n.text)
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** A note (SPEC 6.5), with its "?" where a gym word needs explaining. */
@Composable
private fun NoteRow(n: Note) {
    val c = Lift.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Sym(noteIcon(n.label), null, tint = if (n.warn) c.warn else c.muted, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Text(n.label, style = MaterialTheme.typography.labelMedium, color = if (n.warn) c.warn else c.muted)
            Text(
                n.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (n.warn) c.warn else c.ink,
                fontWeight = if (n.warn) FontWeight.SemiBold else null,
            )
        }
        noteTerm(n.label)?.let { HelpButton(it) }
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
private fun ErrorLine(text: String, onDark: Boolean) {
    val c = Lift.colors
    Surface(shape = MaterialTheme.shapes.medium, color = c.warnBg, contentColor = c.onWarnBg) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Sym(R.drawable.ms_warning, null, size = 20.dp)
            Text(
                text,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
    }
}

/** The one big button. On the yellow "rest over" panel it turns dark, so it still stands out. */
@Composable
private fun DockButton(onYellow: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val c = Lift.colors
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(MaterialTheme.shapes.large, MaterialTheme.shapes.medium),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (onYellow) c.onAccent else c.accent,
                contentColor = if (onYellow) c.accent else c.onAccent,
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = if (isCompact()) 56.dp else 64.dp),
    ) { content() }
}

@Composable
private fun DoneButton(day: DayModel, l: LiftModel, i: Int, onYellow: Boolean, onDone: () -> Unit) {
    val rest = Format.clock(l.eff.restSec)
    val lastOfDay = day.setsTotal - day.setsDone <= 1
    DockButton(
        onYellow,
        onDone,
        Modifier
            .semantics {
                contentDescription =
                    if (lastOfDay) "Save set ${i + 1}, the last of the workout" else "Save set ${i + 1} and start $rest rest"
            }.testTag("done-${l.id}-$i"),
    ) {
        Sym(R.drawable.ms_check, null, size = 26.dp)
        Text(
            if (lastOfDay) "  Done · finish workout" else "  Done · rest $rest",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
            maxLines = 1,
        )
    }
}

/** Every set of this lift is in: on to what's next, or back to the day. */
@Composable
private fun AfterButton(day: DayModel, onYellow: Boolean, onNext: (io.github.m3rcury02.liftlog.engine.Step) -> Unit, onBack: () -> Unit) {
    val next = day.next
    DockButton(onYellow, { if (next != null) onNext(next) else onBack() }, Modifier.testTag("lift-next")) {
        Text(
            if (next != null) "Next: ${next.name} · set\u00A0${next.setIndex + 1}" else "Back to ${day.day.name}",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
