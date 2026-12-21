package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.engine.Format.num
import io.github.m3rcury02.liftlog.engine.Format.roundHalfUp
import io.github.m3rcury02.liftlog.plan.Load
import kotlinx.datetime.LocalDate
import kotlin.math.max
import kotlin.math.min

/** What to do today (prototype `plan()`, SPEC 6.2). */
sealed interface Suggestion {
    /** Today's session for this lift, if any sets are logged. */
    val today: SessionLog?

    /** The session progression read from (not necessarily the latest; see SPEC 6.2). */
    val last: SessionLog?

    /** "Had reps to spare": a set logged with RIR ≥ target top + 2. */
    val hadRepsToSpare: Boolean

    data class FirstTime(override val today: SessionLog?, override val last: SessionLog?) : Suggestion {
        override val hadRepsToSpare = false
    }

    /** A deload week: same weight, fewer sets, further from failure. */
    data class Deload(
        override val today: SessionLog?,
        override val last: SessionLog,
        val weightKg: Double,
    ) : Suggestion {
        override val hadRepsToSpare = false
    }

    data class AddWeight(
        override val today: SessionLog?,
        override val last: SessionLog,
        val weightKg: Double,
        val aim: List<Int>,
        override val hadRepsToSpare: Boolean,
    ) : Suggestion

    data class SameWeight(
        override val today: SessionLog?,
        override val last: SessionLog,
        val weightKg: Double,
        val aim: List<Int>,
        override val hadRepsToSpare: Boolean,
    ) : Suggestion

    data class TooHeavy(
        override val today: SessionLog?,
        override val last: SessionLog,
        val weightKg: Double,
        val aim: List<Int>,
        override val hadRepsToSpare: Boolean,
    ) : Suggestion

    /** The weight to show in the stepper before anything is logged today. */
    val suggestedWeight: Double?
        get() =
            when (this) {
                is FirstTime -> null
                is Deload -> weightKg
                is AddWeight -> weightKg
                is SameWeight -> weightKg
                is TooHeavy -> weightKg
            }

    /** Today's aim per set, for the reps placeholders. */
    val aims: List<Int>
        get() =
            when (this) {
                is AddWeight -> aim
                is SameWeight -> aim
                is TooHeavy -> aim
                else -> emptyList()
            }
}

object Progression {
    private fun r2(x: Double) = (x * 100).roundHalfUp() / 100

    /**
     * Double progression for one lift today (SPEC 6.2, DECISIONS D1, D2). [history] is this
     * exercise's sessions (any order). [dayId] is the day being trained.
     */
    fun suggest(
        lift: EffectiveLift,
        history: List<SessionLog>,
        today: LocalDate,
        dayId: String,
        program: Program,
    ): Suggestion {
        val mine = history.filter { it.exerciseId == lift.id }.sortedWith(History.order)
        val todays = mine.lastOrNull { it.date == today }
        val earlier = mine.filter { it.date < today }
        val last = pickLast(earlier, program, lift.id, dayId) ?: return Suggestion.FirstTime(todays, null)

        if (lift.holdLoad) return Suggestion.Deload(todays, last, last.workingWeight)

        val ex = lift.exercise
        val w = last.workingWeight
        // A logged weight of 0 on a loaded lift means the weight wasn't entered: start fresh.
        if (ex.load.isLoaded && w == 0.0) return Suggestion.FirstTime(todays, last)

        val assisted = ex.load == Load.ASSISTED
        val inc = ex.incrementKg
        val r = last.reps
        val q = last.rir
        val hi = lift.rir.hi
        // "Top of the range on all sets at the target RIR": where more reps were left in reserve
        // than the target, count the reps that would have been reached at the target.
        val eff =
            r.mapIndexed { i, n ->
                val x = q[i]
                if (x != null && x > hi) n + (x - hi) else n
            }
        val easy = q.any { it != null && it >= hi + 2 }
        val sets = lift.sets

        if (eff.isNotEmpty() && lift.repMin - eff[0] >= 3) {
            // Well under the range: the load is wrong. A rep or two under is not; stay and add reps.
            val weight = if (assisted) r2(w + inc) else max(0.0, min(Format.roundTo(w * 0.9, inc), r2(w - inc)))
            return Suggestion.TooHeavy(todays, last, weight, List(sets) { lift.repMin }, easy)
        }
        val atWeight = last.sets.take(sets).all { if (assisted) it.weightKg <= w else it.weightKg >= w }
        if (eff.size >= sets && eff.take(sets).all { it >= lift.repMax } && atWeight) {
            val weight = if (assisted) max(0.0, r2(w - inc)) else r2(w + inc)
            return Suggestion.AddWeight(todays, last, weight, List(sets) { lift.repMin }, easy)
        }
        val aim = List(sets) { i -> if (i < r.size) min(lift.repMax, max(r[i] + 1, eff[i])) else lift.repMin }
        return Suggestion.SameWeight(todays, last, w, aim, easy)
    }

    /**
     * The session to progress from: the last one before today, skipping deload sessions
     * (SPEC 6.2). Same-day first only when D2 applies; then any non-deload that asked for the
     * same reps ([Program.comparable]); then any non-deload; then anything.
     */
    fun pickLast(earlier: List<SessionLog>, program: Program, exerciseId: String, dayId: String): SessionLog? {
        val full = earlier.filter { !program.isDeloadSession(it) }
        if (program.prefersSameDay(exerciseId, dayId)) {
            full.lastOrNull { it.dayId == dayId && program.isMine(it) }?.let { return it }
        }
        return program.comparable(exerciseId, full).lastOrNull() ?: full.lastOrNull() ?: earlier.lastOrNull()
    }
}

/** How a weight reads for each load type (prototype wLabel). */
object Weights {
    fun label(load: Load, w: Double): String =
        when (load) {
            Load.BODYWEIGHT_PLUS -> if (w > 0) "BW + ${num(w)} kg" else "Bodyweight"
            Load.ASSISTED -> if (w > 0) "BW − ${num(w)} kg" else "Bodyweight"
            else -> "${num(w)} kg"
        }

    /** Big number and its unit for the lift row (prototype wBig). */
    fun big(load: Load, w: Double): Pair<String, String> =
        when (load) {
            Load.BODYWEIGHT_PLUS -> if (w > 0) "+${num(w)}" to "kg" else "BW" to ""
            Load.ASSISTED -> if (w > 0) "−${num(w)}" to "kg" else "BW" to ""
            else -> num(w) to "kg"
        }

    /** The label under "Weight" in the logger (prototype LOAD_LABEL). */
    fun unitLabel(load: Load): String =
        when (load) {
            Load.TOTAL -> "kg"
            Load.PER_DUMBBELL -> "kg per dumbbell"
            Load.BODYWEIGHT_PLUS -> "kg added to bodyweight"
            Load.ASSISTED -> "kg of assistance"
        }

    fun repsText(reps: List<Int>): String = if (reps.isEmpty()) "—" else reps.joinToString(" · ")

    /** "Reps spare 1 · – · 0" when any set has RIR (prototype rirTxt). */
    fun rirText(rir: List<Int?>): String =
        if (rir.any { it != null }) "Reps spare " + rir.joinToString(" · ") { it?.toString() ?: "–" } else ""

    /** "50 kg × 10 · 10 · 9", with a set at another weight shown in brackets (D1). */
    fun sessionText(load: Load, s: SessionLog): String {
        val w = s.workingWeight
        val reps =
            s.sets.joinToString(" · ") { set ->
                val atWorking = set.weightKg == w
                if (atWorking) "${set.reps}" else "${set.reps} (${num(set.weightKg)})"
            }
        return "${label(load, w)} × ${if (s.sets.isEmpty()) "—" else reps}"
    }
}
