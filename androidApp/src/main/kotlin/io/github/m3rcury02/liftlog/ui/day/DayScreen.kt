package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.HelpButton
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.StatusLine
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.segmentShape
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** The Day screen (SPEC 8 screen 1): header, then blocks of lifts; a lift opens in place to log. */
@Composable
fun DayScreen(
    vm: WorkoutViewModel,
    model: DayModel,
    contentPadding: PaddingValues,
    header: @Composable () -> Unit = {},
    onProgress: ((String) -> Unit)? = null,
    onEdit: ((String) -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            // Outside the scroll: the viewport ends above the rest bar, so nothing (a focused
            // field, a Done button) can sit hidden behind it.
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        header()
        DayHead(vm, model)
        model.blocks.forEach { b -> BlockSection(vm, model, b, onProgress, onEdit) }
    }
}

/** A block: its number in a shaped badge and its header, then its lifts as one segmented group. */
@Composable
private fun BlockSection(
    vm: WorkoutViewModel,
    model: DayModel,
    b: BlockModel,
    onProgress: ((String) -> Unit)?,
    onEdit: ((String) -> Unit)?,
) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BlockTitle(b, Modifier.weight(1f))
            if (b.lifts.size > 1) HelpButton(Term.SUPERSET)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            b.lifts.forEachIndexed { i, l ->
                Surface(shape = segmentShape(i, b.lifts.size), color = c.surface) {
                    Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
                        LiftRow(vm, l)
                        if (vm.openLift == l.id) {
                            LiftPanel(
                                vm,
                                model,
                                b,
                                l,
                                onProgress = onProgress?.let { f -> { f(l.id) } },
                                onEdit = onEdit?.let { f -> { f(l.id) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The block's number in a shaped badge (yellow once every set is in) and how to do it. */
@Composable
private fun BlockTitle(b: BlockModel, modifier: Modifier) {
    val c = Lift.colors
    Row(
        modifier.clearAndSetSemantics {
            heading()
            contentDescription = "Group ${b.index + 1}: ${b.header}"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val done = b.lifts.all { it.finished }
        Box(
            Modifier
                .size(32.dp)
                .background(if (done) c.accent else MaterialTheme.colorScheme.secondaryContainer, ExpressiveShapes.cookie),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${b.index + 1}",
                style = BigNumber.copy(fontSize = 18.sp, lineHeight = 18.sp),
                color = if (done) c.onAccent else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Text(b.header, style = MaterialTheme.typography.labelLarge, color = c.muted)
    }
}

@Composable
private fun DayHead(vm: WorkoutViewModel, model: DayModel) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        model.banner?.let { (head, body) ->
            Banner(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(head) }
                    append(" · $body")
                },
                Tone.ACCENT,
                icon = R.drawable.ms_calendar_month,
                action = { HelpButton(if (model.program.phaseAt(model.today)?.isDeload == true) Term.EASY_WEEK else Term.CYCLE) },
            )
        }
        if (model.backwards.size >= 2) {
            Banner(
                "${model.backwards.size} lifts went backwards this week: ${andList(model.backwards)}. " +
                    "If that keeps happening or your joints ache, take your easy week early: All lifts → Start an easy week now.",
                Tone.WARN,
                icon = R.drawable.ms_trending_down,
            )
        }
        LiftCard(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val frac = if (model.setsTotal == 0) 0f else (model.setsDone.toFloat() / model.setsTotal).coerceIn(0f, 1f)
                    Box(Modifier.size(76.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxSize(),
                            color = c.accentText,
                            trackColor = c.sunken,
                            waveSpeed = 0.dp,
                        )
                        Text("${model.setsDone}", style = BigNumber.copy(fontSize = 28.sp, lineHeight = 28.sp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(model.day.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.ink)) { append("${model.setsDone}") }
                                append(" of ${model.setsTotal} sets done today")
                            },
                            color = c.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("sets-done"),
                        )
                    }
                }
                val next = model.next
                if (next != null) {
                    Button(
                        onClick = { vm.goTo(next) },
                        shapes = ButtonDefaults.shapes(MaterialTheme.shapes.large, MaterialTheme.shapes.medium),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("up-next"),
                    ) {
                        Box(
                            Modifier.size(40.dp).background(c.onAccent.copy(alpha = 0.10f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Sym(R.drawable.ms_skip_next, null, size = 22.dp) }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text("Up next", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "${next.name} · set\u00A0${next.setIndex + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Sym(R.drawable.ms_chevron_right, null)
                    }
                } else {
                    Banner("Every set for ${model.day.name} is logged. Nice work.", Tone.GOOD, icon = R.drawable.ms_check_circle_fill1)
                }
                if (model.setsDone == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Sym(R.drawable.ms_local_fire_department, null, tint = c.muted, size = 20.dp)
                        Text(
                            "Warm up first with 2–3 min on a bike or an incline walk.",
                            color = c.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** A lift's head row: label, name and prescription, last or today's weight, and the status line. */
@Composable
private fun LiftRow(vm: WorkoutViewModel, l: LiftModel) {
    val c = Lift.colors
    val open = vm.openLift == l.id
    val s = l.suggestion
    val shown = s.today?.takeIf { it.sets.isNotEmpty() } ?: s.last
    val ex = l.eff.exercise
    val (big, unit) = shown?.let { Weights.big(ex.load, it.workingWeight) } ?: ("—" to "")
    val loadTag =
        when (ex.load) {
            Load.PER_DUMBBELL -> " · per dumbbell"
            Load.BODYWEIGHT_PLUS -> " · bodyweight"
            Load.ASSISTED -> " · assisted"
            Load.TOTAL -> ""
        }
    val sets = if (l.eff.sets == 1) "1 set" else "${l.eff.sets} sets"
    val meta = "$sets × ${l.eff.repMin}–${l.eff.repMax} reps · ${Notes.effortShort(l.eff.rir)}$loadTag"
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open to log sets") { vm.toggleLift(l.id) }
            .semantics { stateDescription = if (open) "Open" else "Closed" }
            .padding(16.dp)
            .testTag("lift-${l.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The label badge turns into the yellow cookie once every set is in.
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        if (l.complete) c.accent else c.sunken,
                        if (l.complete) ExpressiveShapes.cookie else RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    l.label,
                    fontFamily = DataFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (l.complete) c.onAccent else c.ink,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text(meta, color = c.muted, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    when {
                        s.today?.sets?.isNotEmpty() == true -> "TODAY"
                        shown != null -> "LAST TIME"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (s.today?.sets?.isNotEmpty() == true) c.accentText else c.muted,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(big, style = BigNumber)
                    if (unit.isNotEmpty()) {
                        Text(
                            unit,
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                        )
                    }
                }
                Text(shown?.let { Weights.repsText(it.reps) } ?: "not done yet", fontFamily = DataFamily, fontSize = 12.sp, color = c.muted)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (l.skipped) {
                Row(Modifier.weight(1f)) { Tag("Skipped today", Tone.NEUTRAL, icon = R.drawable.ms_skip_next) }
            } else {
                StatusLine(l.status, Modifier.weight(1f))
            }
            Sym(if (open) R.drawable.ms_expand_less else R.drawable.ms_expand_more, null, tint = c.muted)
        }
    }
}

fun andList(a: List<String>): String = if (a.size > 1) a.dropLast(1).joinToString(", ") + " and " + a.last() else a.firstOrNull().orEmpty()
