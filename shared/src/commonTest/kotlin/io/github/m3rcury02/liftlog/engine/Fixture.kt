package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.PlanDay
import io.github.m3rcury02.liftlog.plan.PlanLift
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import io.github.m3rcury02.liftlog.readRepoFile
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

object Fixture {
    fun realPlan(): LiftPlan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!

    fun exercise(id: String, load: Load, inc: Double, bar: Double? = null, swaps: List<String> = emptyList(), uni: Boolean = false) =
        ExerciseDef(id, id.replace('-', ' ').replaceFirstChar { it.uppercase() }, load, inc, bar, uni, swaps)

    data class Lift(val exercise: ExerciseDef, val lift: PlanLift)

    fun lift(
        ex: ExerciseDef,
        sets: Int,
        reps: IntRange,
        rir: String,
        rest: Int = 90,
        warmup: Warmup = Warmup.NONE,
        technique: Technique = Technique.NONE,
        cue: String? = null,
    ) = Lift(ex, PlanLift(ex.id, sets, listOf(reps.first, reps.last), rir, rest, null, warmup, technique, cue))

    /** A one-day plan holding just this lift on day "A". */
    fun planOf(vararg lifts: Lift, schedule: io.github.m3rcury02.liftlog.plan.BlockSchedule? = null) =
        LiftPlan(
            name = "Test",
            exercises = lifts.map { it.exercise },
            days = listOf(PlanDay("A", "Day A", lifts.map { PlanBlock(listOf(it.lift)) })),
            blockSchedule = schedule,
        )

    fun effectiveOf(l: Lift, date: LocalDate = LocalDate(2026, 11, 18)): EffectiveLift =
        Program(planOf(l), ProgramSettings()).effective(l.lift, "A", date)

    fun suggest(l: Lift, history: List<SessionLog>, today: LocalDate, settings: ProgramSettings = ProgramSettings()): Suggestion {
        val program = Program(planOf(l), settings)
        return Progression.suggest(program.effective(l.lift, "A", today), history, today, "A", program)
    }

    fun session(
        id: String,
        date: LocalDate,
        day: String,
        weight: Double,
        vararg reps: Int,
        rir: List<Int?> = reps.map { null },
        t: Long = date.toEpochDays().toLong() * 86_400_000L + 12 * 3_600_000L,
    ) = SessionLog(id, date, day, reps.mapIndexed { i, r -> LoggedSet(weight, r, rir[i]) }, t)
}

/** Log one more set of [id] today (helper for order tests). */
fun MutableList<SessionLog>.logSet(
    id: String,
    date: LocalDate,
    day: String,
    t: Long,
    weight: Double = 20.0,
    reps: Int = 10,
) {
    val i = indexOfFirst { it.exerciseId == id && it.date == date && it.dayId == day }
    if (i < 0) {
        add(SessionLog(id, date, day, listOf(LoggedSet(weight, reps, null)), t))
    } else {
        this[i] = this[i].copy(sets = this[i].sets + LoggedSet(weight, reps, null), t = t)
    }
}

fun LocalDate.minusDays(n: Int): LocalDate = minus(n, DateTimeUnit.DAY)

fun LocalDate.plusDays(n: Int): LocalDate = plus(n, DateTimeUnit.DAY)
