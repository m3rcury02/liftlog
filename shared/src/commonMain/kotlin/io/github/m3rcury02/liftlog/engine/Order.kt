package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.PlanDay
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.plan.PlanLift
import kotlinx.datetime.LocalDate

/** The set to do next: [setIndex] is 0-based. */
data class Step(val exerciseId: String, val name: String, val setIndex: Int)

/** Order and labels (SPEC 6.1). */
object Order {
    /** "1", "2a", "2b"… for the exercise on this day. */
    fun labelOf(day: PlanDay, exerciseId: String): String {
        day.blocks.forEachIndexed { bi, b ->
            val li = b.lifts.indexOfFirst { it.exercise == exerciseId }
            if (li >= 0) return PlanDiff.blockLabel(bi, li, b.lifts.size)
        }
        return ""
    }

    /** The most recent session of anything (prototype lastEntry). */
    fun lastSession(history: List<SessionLog>): SessionLog? = history.maxWithOrNull(History.order)

    /**
     * Next day (`nextDay`): if something was logged today, today's day. Otherwise the day after
     * the last logged one, wrapping around. With no logs, or a last day no longer in the plan,
     * the first day (DECISIONS P22).
     */
    fun nextDay(days: List<PlanDay>, history: List<SessionLog>, today: LocalDate): PlanDay {
        val last = lastSession(history) ?: return days.first()
        val i = days.indexOfFirst { it.id == last.dayId }
        if (i < 0) return days.first()
        return if (last.date == today) days[i] else days[(i + 1) % days.size]
    }

    /**
     * Next set (`nextStep`): finish a block before starting the next. Within a block, the lift
     * with the fewest sets logged today goes next; on a tie it isn't the lift just done. So a
     * superset runs 2a, 2b, 2a, 2b… Returns null when every set of the day is logged.
     * Lifts in [skipped] (skipped today, DECISIONS P73) count as finished with what was logged.
     */
    fun nextStep(
        day: PlanDay,
        program: Program,
        today: LocalDate,
        history: List<SessionLog>,
        skipped: Set<String> = emptySet(),
    ): Step? {
        val todays = history.filter { it.date == today }

        fun logged(id: String) = todays.filter { it.exerciseId == id }.maxByOrNull { it.t }?.sets?.size ?: 0
        val blocks: List<List<Pair<PlanLift, Int>>> =
            day.blocks.map { b ->
                b.lifts.map { it to program.effective(it, day.id, today).sets }
            }

        fun open(b: List<Pair<PlanLift, Int>>) = b.filter { (l, sets) -> l.exercise !in skipped && logged(l.exercise) < sets }

        var recent: Pair<Int, SessionLog>? = null
        blocks.forEachIndexed { bi, b ->
            for ((l, _) in b) {
                val e =
                    todays.filter {
                        it.exerciseId == l.exercise && it.dayId == day.id && it.sets.isNotEmpty()
                    }.maxByOrNull { it.t }
                if (e != null && (recent == null || e.t > recent!!.second.t)) recent = bi to e
            }
        }
        val r = recent
        val recentBlockOpen = r != null && open(blocks[r.first]).isNotEmpty()
        val block = if (recentBlockOpen) blocks[r!!.first] else blocks.firstOrNull { open(it).isNotEmpty() }
        block ?: return null
        val cands = open(block)
        val fewest = cands.minOf { logged(it.first.exercise) }
        var pool = cands.filter { logged(it.first.exercise) == fewest }
        if (pool.size > 1 && r != null) {
            val others = pool.filter { it.first.exercise != r.second.exerciseId }
            if (others.isNotEmpty()) pool = others
        }
        val id = pool.first().first.exercise
        return Step(id, program.plan.exercise(id)?.name ?: id, fewest)
    }

    /** "N of M sets done today" for the day header. A skipped lift counts only the sets it got. */
    fun setsDone(
        day: PlanDay,
        program: Program,
        today: LocalDate,
        history: List<SessionLog>,
        skipped: Set<String> = emptySet(),
    ): Pair<Int, Int> {
        var done = 0
        var total = 0
        for (l in day.lifts) {
            val sets = program.effective(l, day.id, today).sets
            val n =
                history.filter { it.date == today && it.exerciseId == l.exercise }.maxByOrNull { it.t }?.sets?.size ?: 0
            total += if (l.exercise in skipped) minOf(n, sets) else sets
            done += minOf(n, sets)
        }
        return done to total
    }
}
