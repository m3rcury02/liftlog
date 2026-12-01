package io.github.m3rcury02.liftlog.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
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
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.datetime.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Sets logged each week against the plan (SPEC 8.4, prototype weeklyHTML). The dashed line follows each week's phase (P31). */
@Composable
fun WeeklyChartView(weeks: List<Charts.Week>, today: LocalDate, modifier: Modifier = Modifier) {
    val c = Lift.colors
    if (weeks.isEmpty()) return
    val nowAt = weeks.lastIndex
    var selected by remember(weeks) { mutableStateOf<Int?>(null) }
    val k = selected ?: nowAt
    val row = weeks[k]
    val measurer = rememberTextMeasurer()
    val tick = TextStyle(color = c.muted, fontSize = 11.sp)
    val nowTick = TextStyle(color = c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val value = TextStyle(color = c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val zero = TextStyle(color = c.muted, fontSize = 11.sp)
    val slots = Charts.WEEK_SLOTS
    var pitchPx by remember { mutableFloatStateOf(1f) }
    var leftPx by remember { mutableFloatStateOf(0f) }

    fun at(x: Float) = ((x - leftPx) / pitchPx).toInt().coerceIn(0, nowAt)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text("${row.sets}" + (if (row.plan > 0) " of ${row.plan}" else "") + " sets", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                (if (row.isNow) "this week" else "week of ${Dates.short(row.monday, today)}") + " · ${row.sessions} " +
                    if (row.sessions == 1) "session" else "sessions",
                color = c.muted,
                fontSize = 13.sp,
            )
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(130.dp)
                .pointerInput(weeks) { detectTapGestures(onPress = { selected = at(it.x) }) }
                .pointerInput(weeks) { detectHorizontalDragGestures { ch, _ -> selected = at(ch.position.x) } }
                .semantics {
                    contentDescription = "Sets logged per week: " +
                        weeks.joinToString("; ") { "week of ${Dates.short(it.monday, today)}, ${it.sets} of ${it.plan}" } + "."
                    customActions =
                        listOf(
                            CustomAccessibilityAction("Previous week") {
                                selected = (k - 1).coerceAtLeast(0)
                                true
                            },
                            CustomAccessibilityAction("Next week") {
                                selected = (k + 1).coerceAtMost(nowAt)
                                true
                            },
                        )
                },
        ) {
            val dp = density
            val l = 30 * dp
            val r = 6 * dp
            val t = 16 * dp
            val ph = 92 * dp
            val pw = size.width - l - r
            val pitch = pw / slots
            pitchPx = pitch
            leftPx = l
            val bw = min(24 * dp, max(8 * dp, pitch - 10 * dp))
            val top = max(max(weeks.maxOf { it.plan }, weeks.maxOf { it.sets }), 1) * 1.18f
            val base = t + ph

            fun y(v: Int) = base - (v / top) * ph

            fun cx(i: Int) = l + pitch * i + pitch / 2

            drawLine(c.lineStrong, Offset(l, base), Offset(size.width - r, base), strokeWidth = dp)
            rightText(measurer, "0", l - 6 * dp, base, tick)
            // The plan, week by week: a dashed segment over each slot.
            weeks.forEachIndexed { i, w ->
                if (w.plan > 0) {
                    val yy = y(w.plan)
                    drawLine(
                        c.muted,
                        Offset(l + pitch * i, yy),
                        Offset(l + pitch * (i + 1), yy),
                        strokeWidth = dp,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * dp, 3 * dp)),
                    )
                }
            }
            weeks.last().plan.takeIf { it > 0 }?.let { rightText(measurer, "$it", l - 6 * dp, y(it), tick) }
            weeks.forEachIndexed { i, w ->
                val x0 = cx(i) - bw / 2
                if (w.sets == 0) {
                    centerText(measurer, "0", cx(i), base - 12 * dp, zero)
                } else {
                    val yt = y(w.sets)
                    val rad = min(4 * dp, min(bw / 2, base - yt))
                    val path =
                        Path().apply {
                            moveTo(x0, base)
                            lineTo(x0, yt + rad)
                            quadraticTo(x0, yt, x0 + rad, yt)
                            lineTo(x0 + bw - rad, yt)
                            quadraticTo(x0 + bw, yt, x0 + bw, yt + rad)
                            lineTo(x0 + bw, base)
                            close()
                        }
                    drawPath(path, c.series.copy(alpha = if (selected != null && i != k) 0.35f else 1f))
                    centerText(measurer, "${w.sets}", cx(i), yt - 12 * dp, value)
                }
            }
            val every = if (pitch >= 44 * dp) 1 else 2
            weeks.forEachIndexed { i, w ->
                if ((nowAt - i) % every ==
                    0
                ) {
                    centerText(measurer, Dates.short(w.monday, today), cx(i), base + 10 * dp, if (i == nowAt) nowTick else tick)
                }
            }
        }
        Muted((if (row.plan > 0) "The dashed line is your plan, week by week. " else "") + "Weeks start on Monday.")
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.rightText(
    m: androidx.compose.ui.text.TextMeasurer,
    text: String,
    right: Float,
    cy: Float,
    style: TextStyle,
) {
    val r = m.measure(text, style)
    drawText(r, topLeft = Offset(right - r.size.width, cy - r.size.height / 2f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.centerText(
    m: androidx.compose.ui.text.TextMeasurer,
    text: String,
    cx: Float,
    cy: Float,
    style: TextStyle,
) {
    val r = m.measure(text, style)
    drawText(r, topLeft = Offset(cx - r.size.width / 2f, cy - r.size.height / 2f))
}
