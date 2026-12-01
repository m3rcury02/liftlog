package io.github.m3rcury02.liftlog.plan

/** What's shown before accepting an import (SPEC 3.3). */
data class PlanSummary(
    val days: List<DaySummary>,
    /** Every day done once: the week the plan's own totals usually describe. */
    val setsPerWeek: Int,
    /** Exercise id → sets per week, in plan order. */
    val weeklySetsPerExercise: List<Pair<ExerciseDef, Int>>,
    val decisions: List<String>,
    val warnings: List<String>,
) {
    data class DaySummary(val id: String, val name: String, val sets: Int, val estimatedMinutes: Int)

    companion object {
        fun of(plan: LiftPlan): PlanSummary {
            val days =
                plan.days.map {
                    DaySummary(
                        it.id,
                        it.name,
                        it.lifts.sumOf { l ->
                            l.sets
                        },
                        estimatedMinutes(it),
                    )
                }
            val perExercise =
                plan.exercises.map { e ->
                    e to plan.days.sumOf { d -> d.lifts.filter { it.exercise == e.id }.sumOf { it.sets } }
                }.filter { it.second > 0 }
            return PlanSummary(days, days.sumOf { it.sets }, perExercise, plan.decisions, plan.warnings)
        }

        /**
         * An estimate (SPEC 3.3): every rest timer, plus 45 s per set, plus 3 min per ramp
         * warm-up and 1 min per light one. Rounded to the nearest minute.
         */
        fun estimatedSeconds(day: PlanDay): Int =
            day.lifts.sumOf { l ->
                l.sets * (l.restAfterSec + 45) +
                    when (l.warmup) {
                        Warmup.RAMP -> 180
                        Warmup.LIGHT -> 60
                        Warmup.NONE -> 0
                    }
            }

        fun estimatedMinutes(day: PlanDay): Int = (estimatedSeconds(day) + 30) / 60
    }
}
