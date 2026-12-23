package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Step
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.HelpButton
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.StatusLine
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.segmentShape
import io.github.m3rcury02.liftlog.ui.common.softTop
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataText
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * The Day screen (SPEC 8 screen 1): how far along the day is, then its lifts in order. Tapping a
 * lift opens the logger ([onLift]). [nextDay] is named once the day is finished.
 */
@Composable
fun DayScreen(model: DayModel, nextDay: String?, onLift: (String) -> Unit, notices: @Composable () -> Unit = {}) {
    val scroll = rememberScrollState()
    // The last set brings you back here: show that the day is finished, at the top.
    LaunchedEffect(model.next == null) { if (model.next == null) scroll.animateScrollTo(0) }
    Column(
        Modifier
            .fillMaxSize()
            .softTop(MaterialTheme.colorScheme.background)
            .verticalScroll(scroll)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        notices()
        DayHead(model, nextDay)
        model.blocks.forEach { b -> BlockSection(model, b, onLift) }
    }
}

/** A block: how to do it, then its lifts as one group. */
@Composable
private fun BlockSection(model: DayModel, b: BlockModel, onLift: (String) -> Unit) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.padding(start = 4.dp, top = if (b.lifts.size > 1) 0.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                b.header,
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                modifier =
                    Modifier.weight(1f).padding(vertical = 4.dp).clearAndSetSemantics {
                        heading()
                        contentDescription = "Group ${b.index + 1}: ${b.header}"
                    },
            )
            if (b.lifts.size > 1) HelpButton(Term.SUPERSET)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            b.lifts.forEachIndexed {
                i,
                l,
                ->
                LiftRow(l, next = model.next?.exerciseId == l.id, segmentShape(i, b.lifts.size)) { onLift(l.id) }
            }
        }
    }
}

/** The day's progress, this week in the plan, and the finish. */
@Composable
private fun DayHead(model: DayModel, nextDay: String?) {
    val c = Lift.colors
    if (model.backwards.size >= 2) {
        Banner(
            "${model.backwards.size} lifts went backwards this week: ${andList(model.backwards)}. " +
                "If that keeps happening or your joints ache, take your easy week early: Progress → Start an easy week now.",
            Tone.WARN,
            icon = R.drawable.ms_trending_down,
        )
    }
    val finished = model.next == null
    LiftCard(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(top = 16.dp, bottom = if (model.banner == null) 16.dp else 4.dp)) {
            Row(
                Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(model.day.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                    Text(
                        "${model.setsDone} of ${model.setsTotal} sets done today",
                        color = c.muted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("sets-done"),
                    )
                    if (finished) {
                        Text(
                            "Every set for ${model.day.name} is logged. Nice work." + (nextDay?.let { " Next time: $it." } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 6.dp).testTag("day-finished"),
                        )
                    } else if (model.setsDone == 0) {
                        Text(
                            "Warm up first with 2–3 min on a bike or an incline walk.",
                            color = c.muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                DayRing(model, finished)
            }
            model.banner?.let { WeekLine(it, model) }
        }
    }
}

/** The share of today's sets that's done; a yellow badge with a tick once they all are. */
@Composable
private fun DayRing(model: DayModel, finished: Boolean) {
    val c = Lift.colors
    Box(Modifier.size(64.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (finished) {
            Box(Modifier.fillMaxSize().background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                Sym(R.drawable.ms_check, null, tint = c.onAccent, size = 34.dp)
            }
        } else {
            CircularProgressIndicator(
                progress = { fraction(model) },
                modifier = Modifier.fillMaxSize(),
                color = c.accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeWidth = 7.dp,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
            )
            Text("${model.setsDone}", style = BigNumber.copy(fontSize = 26.sp, lineHeight = 26.sp))
        }
    }
}

/** "Week 9 · Deload" in one line; tap for what the week asks for. */
@Composable
private fun WeekLine(banner: Pair<String, String>, model: DayModel) {
    val c = Lift.colors
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .padding(top = 6.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide what it means" else "Show what it means") { open = !open }
                .semantics { stateDescription = if (open) "Open" else "Closed" }
                .heightIn(min = 48.dp)
                .padding(horizontal = 10.dp)
                .testTag("week-line"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Sym(R.drawable.ms_calendar_month, null, tint = c.muted, size = 20.dp)
            Text(banner.first, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Sym(if (open) R.drawable.ms_expand_less else R.drawable.ms_expand_more, null, tint = c.muted)
        }
        if (open) {
            Row(Modifier.padding(start = 18.dp, end = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(banner.second, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                HelpButton(if (model.program.phaseAt(model.today)?.isDeload == true) Term.EASY_WEEK else Term.CYCLE)
            }
        }
    }
}

/** A lift: its label, name and prescription, last or today's weight, and today's advice. */
@Composable
private fun LiftRow(l: LiftModel, next: Boolean, shape: Shape, onOpen: () -> Unit) {
    val c = Lift.colors
    val s = l.suggestion
    val today = s.today?.takeIf { it.sets.isNotEmpty() }
    val shown = today ?: s.last
    val ex = l.eff.exercise
    Surface(onClick = onOpen, shape = shape, color = c.surface, modifier = Modifier.testTag("lift-${l.id}")) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Yellow once every set is in; outlined while it's the next one to do.
            val badge = if (l.complete) ExpressiveShapes.cookie else MaterialTheme.shapes.small
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        if (l.complete) {
                            c.accent
                        } else if (next) {
                            c.accentSoft
                        } else {
                            c.sunken
                        },
                        badge,
                    )
                    .let { if (next && !l.complete) it.border(2.dp, c.accent, badge) else it },
                contentAlignment = Alignment.Center,
            ) {
                Text(l.label, style = DataText.copy(fontSize = 14.sp), color = if (l.complete) c.onAccent else c.ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium)
                        Text(prescription(l), color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    if (shown != null) {
                        val (big, unit) = Weights.big(ex.load, shown.workingWeight)
                        Column(horizontalAlignment = Alignment.End) {
                            WeightText(big, unit)
                            Text(
                                (if (today != null) "today" else "last") + " · " + shown.reps.joinToString(" "),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = c.muted,
                            )
                        }
                    }
                }
                StatusLine(l.status)
            }
        }
    }
}

/** "80 kg", the number big. */
@Composable
fun WeightText(big: String, unit: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(big, style = BigNumber.copy(fontSize = 24.sp, lineHeight = 26.sp))
        if (unit.isNotEmpty()) {
            Text(
                unit,
                style = MaterialTheme.typography.labelMedium,
                color = Lift.colors.muted,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
            )
        }
    }
}

/** The way into the next set, always at the bottom of the day (DECISIONS P84). */
@Composable
fun NextSetButton(model: DayModel, onGo: (Step) -> Unit) {
    val c = Lift.colors
    val next = model.next ?: return
    Button(
        onClick = { onGo(next) },
        shapes = ButtonDefaults.shapes(MaterialTheme.shapes.large, MaterialTheme.shapes.medium),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).heightIn(min = 64.dp).testTag("up-next"),
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (model.setsDone == 0) "Start workout" else "Up next", style = MaterialTheme.typography.labelMedium)
            Text(
                "${next.name} · set\u00A0${next.setIndex + 1}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Sym(R.drawable.ms_chevron_right, null)
    }
}

fun andList(a: List<String>): String = if (a.size > 1) a.dropLast(1).joinToString(", ") + " and " + a.last() else a.firstOrNull().orEmpty()
