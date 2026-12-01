package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.Caps
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.StatusLine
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
    val c = Lift.colors
    Column(
        Modifier
            .fillMaxSize()
            // Outside the scroll: the viewport ends above the rest bar, so nothing (a focused
            // field, a Done button) can sit hidden behind it.
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        header()
        DayHead(vm, model)
        model.blocks.forEach { b ->
            LiftCard(Modifier.semantics { contentDescription = "Block ${b.index + 1}" }) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${b.index + 1}", style = BigNumber.copy(fontSize = 22.sp), modifier = Modifier.semantics { heading() })
                    Caps(b.header)
                }
                HorizontalDivider(color = c.line)
                b.lifts.forEachIndexed { i, l ->
                    if (i > 0) HorizontalDivider(color = c.line, modifier = Modifier.padding(horizontal = 14.dp))
                    LiftRow(vm, model, l)
                    if (vm.openLift == l.id) {
                        LiftPanel(
                            vm,
                            model,
                            b,
                            l,
                            onProgress =
                                onProgress?.let { f ->
                                    { f(l.id) }
                                },
                            onEdit = onEdit?.let { f -> { f(l.id) } },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DayHead(vm: WorkoutViewModel, model: DayModel) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        model.banner?.let { (head, body) ->
            Banner(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(head) }
                    append(" · $body")
                },
                c.accentSoft,
                c.ink,
            )
        }
        if (model.backwards.size >= 2) {
            Banner(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(
                            "${model.backwards.size} lifts went backwards this week: ${andList(model.backwards)}. " +
                                "If that keeps happening or your joints ache, deload early from All lifts.",
                        )
                    }
                },
                c.warnBg,
                c.warn,
            )
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = c.ink)) { append("${model.setsDone}") }
                append(" of ${model.setsTotal} sets done today")
            },
            color = c.muted,
            fontSize = 14.sp,
            modifier = Modifier.testTag("sets-done"),
        )
        // Progress segments, one per lift (decoration: the line above says it).
        Row(Modifier.fillMaxWidth().height(6.dp).semantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            model.lifts.forEach { l ->
                val frac = (minOf(l.logged, l.eff.sets).toFloat() / l.eff.sets).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).fillMaxHeight().background(c.line, RoundedCornerShape(3.dp))) {
                    if (frac > 0f) Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(c.accent, RoundedCornerShape(3.dp)))
                }
            }
        }
        val next = model.next
        if (next != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(c.surface, RoundedCornerShape(12.dp))
                    .border(1.dp, c.lineStrong, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = "Go to it") { vm.goTo(next) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("up-next"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Caps("Up next", Modifier.semantics { })
                Text(
                    "${next.name} · set ${next.setIndex + 1}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("→", fontWeight = FontWeight.Bold)
            }
        } else {
            Text("Every set for ${model.day.name} is logged. Nice work.", color = c.good, fontWeight = FontWeight.Bold)
        }
        if (model.setsDone == 0) {
            Text("Warm up first with 2–3 min on a bike or an incline walk.", color = c.muted, fontSize = 13.sp)
        }
    }
}

/** A lift's head row: label, name and prescription, last or today's weight, and the status line. */
@Composable
private fun LiftRow(vm: WorkoutViewModel, model: DayModel, l: LiftModel) {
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
    val meta = "${l.eff.sets} × ${l.eff.repMin}–${l.eff.repMax} · RIR ${l.eff.rir.display}$loadTag"
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Open to log") { vm.toggleLift(l.id) }
            .semantics { stateDescription = if (open) "Open" else "Closed" }
            .padding(14.dp)
            .testTag("lift-${l.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                l.label,
                fontFamily = DataFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (l.complete) c.onAccent else c.ink,
                modifier =
                    Modifier
                        .padding(top = 2.dp)
                        .background(if (l.complete) c.accent else c.sunken, RoundedCornerShape(6.dp))
                        .border(1.dp, if (l.complete) c.accent else c.line, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 5.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text(meta, color = c.muted, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    when {
                        s.today?.sets?.isNotEmpty() == true -> "TODAY"
                        shown != null -> "LAST"
                        else -> ""
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = c.muted,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(big, style = BigNumber)
                    if (unit.isNotEmpty()) {
                        Text(
                            unit,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.muted,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
                Text(shown?.let { Weights.repsText(it.reps) } ?: "no log yet", fontFamily = DataFamily, fontSize = 12.sp, color = c.muted)
            }
        }
        StatusLine(l.status)
    }
}

fun andList(a: List<String>): String = if (a.size > 1) a.dropLast(1).joinToString(", ") + " and " + a.last() else a.firstOrNull().orEmpty()
