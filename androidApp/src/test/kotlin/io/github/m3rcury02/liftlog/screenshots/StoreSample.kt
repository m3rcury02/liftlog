package io.github.m3rcury02.liftlog.screenshots

import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupExercise
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupSet
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.plan.BlockSchedule
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.Phase
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.PlanDay
import io.github.m3rcury02.liftlog.plan.PlanLift
import io.github.m3rcury02.liftlog.plan.SetsRule
import io.github.m3rcury02.liftlog.plan.Warmup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * A made-up lifter for the Play store pictures: nine weeks of an ordinary plan. The owner's own
 * training (examples/) stays out of the store (DECISIONS P85).
 */
object StoreSample {
    private val start = LocalDate(2026, 9, 14)
    private const val WEEKS = 9

    /** The Monday after the last logged week: "Upper" is next. */
    val today = start.plus(WEEKS, DateTimeUnit.WEEK)

    /** [weight] in the first week; it goes up one step every [every] weeks, the last time for today when [ready]. */
    private class Sample(
        val def: ExerciseDef,
        val sets: Int,
        val reps: IntRange,
        val rest: Int,
        val weight: Double,
        val every: Int = 2,
        val ready: Boolean = false,
        val warmup: Warmup = Warmup.NONE,
        val cue: String? = null,
    ) {
        fun lift() = PlanLift(def.id, sets, listOf(reps.first, reps.last), "1-2", rest, warmup = warmup, cue = cue)

        fun week(k: Int): List<BackupSet> {
            val n = k + if (ready) (every - WEEKS % every) % every else (every + every - 1 - WEEKS % every) % every
            val top = reps.first + (reps.last - reps.first) * (n % every) / (every - 1)
            val kg = weight + def.incrementKg * (n / every)
            return List(sets) { i -> BackupSet(kg, if (top == reps.last) top else maxOf(reps.first, top + 2 - i)) }
        }
    }

    private fun lift(id: String, name: String, load: Load = Load.TOTAL, step: Double = 2.5, bar: Double? = null) =
        ExerciseDef(id, name, load, step, bar)

    private val days =
        listOf(
            Triple(
                "A",
                "Upper",
                listOf(
                    listOf(
                        Sample(
                            lift("bench-press", "Bench press", bar = 20.0),
                            3,
                            6..10,
                            75,
                            55.0,
                            every = 3,
                            ready = true,
                            warmup = Warmup.RAMP,
                            cue = "Shoulder blades back, feet flat",
                        ),
                        Sample(lift("chest-supported-row", "Chest-supported row"), 3, 8..12, 90, 40.0, every = 3, ready = true),
                    ),
                    listOf(
                        Sample(lift("db-shoulder-press", "DB shoulder press", Load.PER_DUMBBELL, 2.0), 3, 8..12, 75, 14.0, every = 4),
                        Sample(
                            lift("lat-pulldown", "Lat pulldown"),
                            3,
                            8..12,
                            90,
                            45.0,
                            every = 3,
                            ready = true,
                            cue = "Full stretch at the top",
                        ),
                    ),
                    listOf(
                        Sample(lift("db-curl", "DB curl", Load.PER_DUMBBELL, 2.0), 2, 10..15, 60, 10.0, every = 4),
                        Sample(lift("triceps-pushdown", "Triceps pushdown"), 2, 10..15, 60, 20.0, every = 3),
                    ),
                ),
            ),
            Triple(
                "B",
                "Lower",
                listOf(
                    listOf(Sample(lift("squat", "Squat", bar = 20.0), 3, 5..8, 150, 70.0, warmup = Warmup.RAMP)),
                    listOf(Sample(lift("romanian-deadlift", "Romanian deadlift", bar = 20.0), 3, 6..10, 150, 60.0, ready = true)),
                    listOf(
                        Sample(lift("leg-curl", "Leg curl"), 3, 10..15, 60, 30.0, every = 3),
                        Sample(lift("calf-raise", "Calf raise", step = 5.0), 3, 10..15, 60, 40.0, every = 3),
                    ),
                ),
            ),
            Triple(
                "C",
                "Full body",
                listOf(
                    listOf(Sample(lift("leg-press", "Leg press", step = 5.0), 3, 8..12, 120, 100.0)),
                    listOf(
                        Sample(lift("incline-db-press", "Incline DB press", Load.PER_DUMBBELL, 2.0), 3, 8..12, 75, 16.0, every = 3),
                        Sample(lift("cable-row", "Cable row"), 3, 8..12, 90, 45.0, every = 3),
                    ),
                    listOf(Sample(lift("lateral-raise", "Lateral raise", Load.PER_DUMBBELL, 1.0), 3, 12..20, 60, 6.0, every = 4)),
                ),
            ),
        )

    private val samples = days.flatMap { it.third.flatten() }

    private val plan =
        LiftPlan(
            name = "Upper, lower, full body",
            exercises = samples.map { it.def },
            days = days.map { (id, name, blocks) -> PlanDay(id, name, blocks.map { b -> PlanBlock(b.map { it.lift() }) }) },
            blockSchedule =
                BlockSchedule(
                    listOf(
                        Phase("Build", 4, SetsRule.BASE, "2", techniques = false),
                        Phase("Full targets", 7, SetsRule.BASE, techniques = true),
                        Phase("Deload", 1, SetsRule.HALF, "3-4", techniques = false, holdLoad = true),
                    ),
                    listOf(
                        Phase("Full targets", 7, SetsRule.BASE, techniques = true),
                        Phase("Deload", 1, SetsRule.HALF, "3-4", techniques = false, holdLoad = true),
                    ),
                ),
        )

    val backup =
        Backup(
            settings = BackupSettings(blockStart = start.toString()),
            exercises = samples.map { it.def }.map { BackupExercise(it.id, it.name, it.load, it.incrementKg, it.barKg) },
            plan = plan,
            log =
                (0 until WEEKS).flatMap { w ->
                    days.flatMapIndexed { d, (id, _, blocks) ->
                        val date = start.plus(w * 7 + d * 2, DateTimeUnit.DAY)
                        blocks.flatten().mapIndexed { i, s ->
                            BackupLogEntry(s.def.id, "$date", id, s.week(w), t = (date.toEpochDays() * 86_400L + 61_200 + i * 300) * 1000)
                        }
                    }
                },
        )

    /** Two more plans, for the picture of the plan list. */
    val others =
        listOf(
            "Home, dumbbells only" to listOf("Day 1", "Day 2", "Day 3"),
            "Travel" to listOf("Hotel gym", "No equipment"),
        ).map { (name, names) ->
            plan.copy(name = name, days = plan.days.take(names.size).mapIndexed { i, day -> day.copy(name = names[i]) })
        }
}
