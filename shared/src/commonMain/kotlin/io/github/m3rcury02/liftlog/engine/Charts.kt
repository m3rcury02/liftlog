package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.ExerciseDef
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** The numbers behind the two charts (SPEC 8.4), ported from the prototype's liftChartHTML and weeklyHTML. */
object Charts {
    private val STEPS = listOf(0.5, 1.0, 2.5, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0, 200.0, 250.0, 500.0, 1000.0)

    /** Round axis values between [lo] and [hi], at most [maxN] of them (prototype niceTicks). */
    fun niceTicks(lo: Double, hi: Double, maxN: Int): List<Double> {
        fun count(s: Double) = floor(hi / s + 1e-9) - ceil(lo / s - 1e-9) + 1
        val step = STEPS.firstOrNull { count(it) <= maxN } ?: 1000.0
        val out = mutableListOf<Double>()
        var v = ceil(lo / step - 1e-9) * step
        while (v <= hi + 1e-9) {
            out += (v * 100).roundToLong() / 100.0
            v += step
        }
        return out
    }

    /** One session on the lift chart. [x] is 0..1 along the time axis. */
    data class Point(
        val session: SessionLog,
        val x: Float,
        val weight: Double,
        val repsMin: Int,
        val repsMax: Int,
        val repsAvg: Double,
    )

    data class LiftChart(
        val points: List<Point>,
        val weightLo: Double,
        val weightHi: Double,
        val weightTicks: List<Double>,
        val repsLo: Double,
        val repsHi: Double,
        val repMin: Int,
        val repMax: Int,
        /** Date ticks: x (0..1) and date. */
        val dateTicks: List<Pair<Float, LocalDate>>,
    )

    /** A lift's chart: working weight as a step line on top, reps per set underneath (one shared time axis). */
    fun lift(ex: ExerciseDef, repMin: Int, repMax: Int, sessions: List<SessionLog>, wide: Boolean = false): LiftChart? {
        val es = sessions.filter { it.sets.isNotEmpty() }.sortedWith(History.order)
        if (es.isEmpty()) return null
        val d0 = es.first().date
        val span = d0.daysUntil(es.last().date)

        fun x(d: LocalDate): Float = if (span == 0) 0.5f else d0.daysUntil(d).toFloat() / span

        val ws = es.map { it.workingWeight }
        var lo = ws.min()
        var hi = ws.max()
        val pad = if (hi > lo) (hi - lo) * 0.2 else max(ex.incrementKg, max(hi * 0.05, 1.0))
        lo = max(0.0, lo - pad)
        hi += pad

        val points =
            es.map { e ->
                Point(e, x(e.date), e.workingWeight, e.reps.min(), e.reps.max(), e.reps.average())
            }
        val rlo = min(repMin, points.minOf { it.repsMin }) - 1.0
        val rhi = max(repMax, points.maxOf { it.repsMax }) + 1.0

        val ticks: List<LocalDate> =
            when {
                span <= 0 -> listOf(d0)
                span < 14 -> listOf(d0, es.last().date)
                else -> {
                    val most = if (wide) 5 else 4
                    val stride = listOf(7, 14, 28, 56, 84, 182, 364).firstOrNull { span.toDouble() / it <= most - 1 } ?: 364
                    generateSequence(0) { it + stride }.takeWhile { it <= span }.map { d0.plus(it, DateTimeUnit.DAY) }.toList()
                }
            }
        return LiftChart(points, lo, hi, niceTicks(lo, hi, 3), rlo, rhi, repMin, repMax, ticks.map { x(it) to it })
    }

    /** One week on the weekly sets chart. */
    data class Week(val monday: LocalDate, val sets: Int, val sessions: Int, val plan: Int, val isNow: Boolean)

    const val WEEK_SLOTS = 8

    /**
     * Sets logged per week against the plan (SPEC 8.4). Eight slots: from the first logged week,
     * or the latest eight once there are more. The plan line follows each week's phase
     * (DECISIONS P31).
     */
    fun weekly(history: List<SessionLog>, program: Program, today: LocalDate): List<Week> {
        val by = history.filter { it.sets.isNotEmpty() }.groupBy { Dates.mondayOf(it.date) }
        val cur = Dates.mondayOf(today)
        val logged = by.keys.sorted()
        val first = logged.firstOrNull()?.takeIf { it < cur } ?: cur
        val elapsed = first.daysUntil(cur) / 7 + 1
        val start = if (elapsed > WEEK_SLOTS) cur.plus(-7 * (WEEK_SLOTS - 1), DateTimeUnit.DAY) else first
        return (0 until WEEK_SLOTS).map { start.plus(7 * it, DateTimeUnit.DAY) }.filter { it <= cur }.map { w ->
            val es = by[w].orEmpty()
            Week(w, es.sumOf { it.sets.size }, es.map { it.date }.toSet().size, planFor(program, w), w == cur)
        }
    }

    /** The plan's sets for the week starting [monday], with that week's phase applied. */
    fun planFor(program: Program, monday: LocalDate): Int =
        program.plan.days.sumOf { d -> d.lifts.sumOf { program.effective(it, d.id, monday).sets } }
}
