package io.github.m3rcury02.liftlog.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Charts
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.datetime.LocalDate

/**
 * One lift over time (SPEC 8.4): working weight as a step line on top, reps per set underneath
 * (average line, lowest-to-highest bar per session, the target band), on one time axis. Tap or
 * drag to read a session; TalkBack gets "previous/next session" actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiftChartView(chart: Charts.LiftChart, ex: ExerciseDef, today: LocalDate, modifier: Modifier = Modifier) {
    val c = Lift.colors
    val n = chart.points.size
    var selected by remember(chart) { mutableStateOf<Int?>(null) }
    val idx = (selected ?: (n - 1)).coerceIn(0, n - 1)
    val p = chart.points[idx]
    val measurer = rememberTextMeasurer()
    val tick = TextStyle(color = c.muted, fontSize = 11.sp)
    val head = TextStyle(color = c.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
    val weightTitle =
        when (ex.load) {
            Load.PER_DUMBBELL -> "WEIGHT · KG PER DUMBBELL"
            Load.BODYWEIGHT_PLUS -> "ADDED WEIGHT · KG"
            Load.ASSISTED -> "ASSISTANCE · KG"
            Load.TOTAL -> "WEIGHT · KG"
        }
    var xs by remember(chart) { mutableStateOf(listOf<Float>()) }

    fun nearest(x: Float): Int = xs.indices.minByOrNull { kotlin.math.abs(xs[it] - x) } ?: (n - 1)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The read-out: the latest session, or the one under your finger.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(Dates.day(p.session.date, today), color = c.muted, fontSize = 13.sp)
            Text(Weights.label(ex.load, p.weight), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("×", color = c.muted, fontSize = 13.sp)
            Text(Weights.repsText(p.session.reps), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Weights.rirText(p.session.rir).takeIf { it.isNotEmpty() }?.let { Text(it, color = c.muted, fontSize = 13.sp) }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(230.dp)
                .testTag("lift-chart")
                .pointerInput(chart) { detectTapGestures(onPress = { selected = nearest(it.x) }) }
                .pointerInput(chart) { detectHorizontalDragGestures { change, _ -> selected = nearest(change.position.x) } }
                .semantics {
                    contentDescription = "${ex.name} graph: weight and reps over $n ${if (n == 1) "session" else "sessions"}."
                    customActions =
                        listOf(
                            CustomAccessibilityAction("Previous session") {
                                selected = (idx - 1).coerceAtLeast(0)
                                true
                            },
                            CustomAccessibilityAction("Next session") {
                                selected = (idx + 1).coerceAtMost(n - 1)
                                true
                            },
                        )
                },
        ) {
            val dp = density
            val l = 30 * dp
            val r = 10 * dp
            val pw = size.width - l - r
            val t1 = 24 * dp
            val h1 = 72 * dp
            val t2 = t1 + h1 + 38 * dp
            val h2 = 72 * dp

            fun x(f: Float) = if (n == 1 && chart.points[0].x == 0.5f) l + pw / 2 else l + 8 * dp + f * (pw - 16 * dp)
            val px = chart.points.map { x(it.x) }
            xs = px

            fun yW(v: Double) = (t1 + h1 - ((v - chart.weightLo) / (chart.weightHi - chart.weightLo)) * h1).toFloat()

            fun yR(v: Double) = (t2 + h2 - ((v - chart.repsLo) / (chart.repsHi - chart.repsLo)) * h2).toFloat()
            val sparse = px.zipWithNext().all { (a, b) -> b - a >= 12 * dp }

            // Weight panel
            drawText(measurer, weightTitle, Offset(0f, t1 - 20 * dp), head)
            for (t in chart.weightTicks) {
                val y = yW(t)
                drawLine(c.line, Offset(l, y), Offset(size.width - r, y), strokeWidth = dp)
                rightAligned(measurer, Format.num(t), l - 6 * dp, y, tick)
            }
            if (n > 1) {
                val path =
                    Path().apply {
                        moveTo(px[0], yW(chart.points[0].weight))
                        for (i in 1 until n) {
                            lineTo(px[i], yW(chart.points[i - 1].weight))
                            lineTo(px[i], yW(chart.points[i].weight))
                        }
                    }
                drawPath(path, c.series, style = Stroke(width = 2 * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            chart.points.forEachIndexed { i, pt -> if (sparse || i == n - 1) dot(px[i], yW(pt.weight), dp, c.surface, c.series) }

            // Reps panel
            drawText(measurer, "REPS PER SET · TARGET ${chart.repMin}–${chart.repMax}", Offset(0f, t2 - 20 * dp), head)
            val yTop = yR(chart.repMax.toDouble())
            val yBot = yR(chart.repMin.toDouble())
            drawRect(c.ink.copy(alpha = 0.07f), Offset(l, yTop), Size(pw, yBot - yTop))
            drawLine(c.line, Offset(l, yTop), Offset(size.width - r, yTop), strokeWidth = dp)
            drawLine(c.line, Offset(l, yBot), Offset(size.width - r, yBot), strokeWidth = dp)
            rightAligned(measurer, "${chart.repMax}", l - 6 * dp, yTop, tick)
            if (yBot - yTop >= 12 * dp) rightAligned(measurer, "${chart.repMin}", l - 6 * dp, yBot, tick)
            drawLine(c.lineStrong, Offset(l, t2 + h2), Offset(size.width - r, t2 + h2), strokeWidth = dp)
            chart.points.forEachIndexed { i, pt ->
                if (pt.repsMax > pt.repsMin) {
                    drawRoundRect(
                        c.series.copy(alpha = 0.3f),
                        Offset(px[i] - 2 * dp, yR(pt.repsMax.toDouble())),
                        Size(4 * dp, yR(pt.repsMin.toDouble()) - yR(pt.repsMax.toDouble())),
                        CornerRadius(2 * dp),
                    )
                }
            }
            if (n > 1) {
                val path =
                    Path().apply {
                        chart.points.forEachIndexed { i, pt ->
                            if (i ==
                                0
                            ) {
                                moveTo(px[i], yR(pt.repsAvg))
                            } else {
                                lineTo(px[i], yR(pt.repsAvg))
                            }
                        }
                    }
                drawPath(path, c.series, style = Stroke(width = 2 * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            chart.points.forEachIndexed { i, pt -> if (sparse || i == n - 1) dot(px[i], yR(pt.repsAvg), dp, c.surface, c.series) }

            // Date ticks
            for ((f, d) in chart.dateTicks) {
                val tx = x(f)
                val label = Dates.short(d, today)
                val w = measurer.measure(label, tick).size.width
                val left =
                    when {
                        n == 1 -> tx - w / 2
                        tx < l + 24 * dp -> l
                        tx > size.width - r - 24 * dp -> size.width - r - w
                        else -> tx - w / 2
                    }
                drawText(measurer, label, Offset(left, t2 + h2 + 6 * dp), tick)
            }

            // The session being read
            selected?.let { i ->
                val sx = px[i]
                drawLine(c.muted, Offset(sx, t1), Offset(sx, t1 + h1), strokeWidth = dp)
                drawLine(c.muted, Offset(sx, t2), Offset(sx, t2 + h2), strokeWidth = dp)
                dot(sx, yW(chart.points[i].weight), dp, c.surface, c.series, 5.5f)
                dot(sx, yR(chart.points[i].repsAvg), dp, c.surface, c.series, 5.5f)
            }
        }
        Muted(
            if (n == 1) {
                "One session so far. The trend shows from your second."
            } else {
                "Reps: the line follows your average set, and each bar runs from your lowest set to your highest." +
                    if (ex.load == Load.ASSISTED) " Less assistance is harder, so a falling top line is progress." else ""
            },
        )
    }
}

/** A data point: the series colour with a ring of the surface colour around it. */
private fun DrawScope.dot(x: Float, y: Float, dp: Float, ring: Color, fill: Color, r: Float = 4f) {
    drawCircle(ring, radius = (r + 2) * dp, center = Offset(x, y))
    drawCircle(fill, radius = r * dp, center = Offset(x, y))
}

private fun DrawScope.rightAligned(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    right: Float,
    centerY: Float,
    style: TextStyle,
) {
    val m = measurer.measure(text, style)
    drawText(m, topLeft = Offset(right - m.size.width, centerY - m.size.height / 2f))
}
