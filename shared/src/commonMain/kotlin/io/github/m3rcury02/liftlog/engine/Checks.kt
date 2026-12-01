package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.Load
import kotlinx.datetime.LocalDate

/** Stall and regression (SPEC 6.3). */
object Checks {
    /**
     * Stalled (`stalled()`): 4+ complete non-deload sessions, and none of the last 3 added
     * weight (assisted: less assistance) or, at the same weight, added total reps.
     */
    fun stalled(lift: EffectiveLift, history: List<SessionLog>, program: Program): Boolean {
        val sets = lift.sets
        val full =
            history.filter { it.exerciseId == lift.id }.sortedWith(History.order)
                .filter { it.sets.size >= sets && !program.isDeloadSession(it) }
        if (full.size < 4) return false

        fun reps(e: SessionLog) = e.reps.take(sets).sum()
        for (k in full.size - 1 downTo full.size - 3) {
            val cur = full[k]
            val prev = full[k - 1]
            val assisted = lift.exercise.load == Load.ASSISTED
            val harder = if (assisted) cur.workingWeight < prev.workingWeight else cur.workingWeight > prev.workingWeight
            if (harder || (cur.workingWeight == prev.workingWeight && reps(cur) > reps(prev))) return false
        }
        return true
    }

    /**
     * Lifts that went backwards this week (`regressedThisWeek()`): a complete session this week
     * at the same weight as the session before, with ≥ 2 fewer total reps. RIR counts when both
     * sessions logged it for every set, so stopping further from failure on purpose doesn't read
     * as a step back. Returns names in program order.
     */
    fun regressedThisWeek(program: Program, history: List<SessionLog>, today: LocalDate): List<String> {
        val wk = Dates.mondayOf(today)
        val out = mutableListOf<String>()
        for (ex in program.programOrder()) {
            val (dayId, lift) = program.liftFor(ex.id, null) ?: continue
            val eff = program.effective(lift, dayId, today)
            val es = history.filter { it.exerciseId == ex.id && !program.isDeloadSession(it) }.sortedWith(History.order)
            for (i in es.size - 1 downTo 1) {
                val cur = es[i]
                if (cur.date < wk) break
                val prev = es[i - 1]
                if (cur.workingWeight != prev.workingWeight || cur.sets.size < eff.sets) continue
                val n = minOf(cur.sets.size, prev.sets.size, lift.sets)
                val both = cur.rir.take(n).all { it != null } && prev.rir.take(n).all { it != null }

                fun score(e: SessionLog) = e.reps.take(n).sum() + if (both) e.rir.take(n).sumOf { it ?: 0 } else 0
                if (n > 0 && score(cur) <= score(prev) - 2) {
                    out += ex.name
                    break
                }
            }
        }
        return out
    }
}
