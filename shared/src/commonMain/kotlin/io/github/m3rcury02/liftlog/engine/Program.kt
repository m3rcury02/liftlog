package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Phase
import io.github.m3rcury02.liftlog.plan.PlanLift
import io.github.m3rcury02.liftlog.plan.Rir
import io.github.m3rcury02.liftlog.plan.Technique
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Where a date falls in the block schedule. [week] is the week within the block, 1-based; 0 for an early deload. */
data class PhaseInfo(val block: Int, val week: Int, val phase: Phase, val earlyDeload: Boolean = false) {
    val isDeload: Boolean get() = phase.holdLoad
}

/** A lift as prescribed for a given week: the plan's lift with the phase applied (SPEC 6.4, `applyPhase`). */
data class EffectiveLift(
    val exercise: ExerciseDef,
    val lift: PlanLift,
    val dayId: String,
    val sets: Int,
    val rir: Rir,
    /** The lift's last-set technique is switched on this week. */
    val techniqueOn: Boolean,
    /** Deload: no progression, keep last weights. */
    val holdLoad: Boolean,
    val phase: PhaseInfo?,
) {
    val id: String get() = exercise.id
    val baseSets: Int get() = lift.sets
    val repMin: Int get() = lift.repMin
    val repMax: Int get() = lift.repMax
    val restSec: Int get() = lift.restAfterSec
    val technique: Technique get() = lift.technique
}

/**
 * The plan plus the block settings: answers "what does this week look like" (SPEC 6.4).
 * The prototype hard-coded a 9-week cycle; here the phases come from `block_schedule`
 * (DECISIONS P15–P17). [others] are the lifter's other saved plans by id: history is shared
 * between plans, so a session is read by the plan it was done under (DECISIONS P73).
 */
class Program(
    val plan: LiftPlan,
    val settings: ProgramSettings,
    val planId: Long? = null,
    private val others: Map<Long, Program> = emptyMap(),
) {
    private val schedule = plan.blockSchedule
    private val firstWeeks = schedule?.firstBlock?.sumOf { it.weeks } ?: 0
    private val laterWeeks = schedule?.laterBlocks?.sumOf { it.weeks } ?: 0

    /** The phase used for "Deload this week" (P16): first hold_load phase in later_blocks, else first_block. */
    val deloadPhase: Phase? =
        schedule?.laterBlocks?.firstOrNull { it.holdLoad } ?: schedule?.firstBlock?.firstOrNull { it.holdLoad }

    /** The phase on [date], or null for a "full" week (no schedule, no start, or before the start). */
    fun phaseAt(date: LocalDate): PhaseInfo? {
        if (schedule == null || laterWeeks == 0) return null
        val start = settings.blockStart ?: return null
        val deload = settings.earlyDeloadWeek
        if (deload != null && deloadPhase != null && deload >= Dates.mondayOf(start) && date >= deload) {
            val k = Dates.weeksBetween(deload, date)
            val at = fromStart(start, deload)
            val block = at?.block ?: 1
            if (k == 0) {
                val inRealDeload = at?.isDeload == true
                return PhaseInfo(block, if (inRealDeload) at.week else 0, deloadPhase, earlyDeload = !inRealDeload)
            }
            return laterCycle(k - 1, block + 1)
        }
        return fromStart(start, date)
    }

    private fun fromStart(start: LocalDate, date: LocalDate): PhaseInfo? {
        val w = Dates.weeksBetween(start, date) + 1
        if (w < 1) return null
        if (w <= firstWeeks) return PhaseInfo(1, w, phaseOfWeek(schedule!!.firstBlock, w))
        return laterCycle(w - firstWeeks - 1, if (firstWeeks > 0) 2 else 1)
    }

    /** Week [k] (0-based) of the repeating later blocks, starting at block number [block]. */
    private fun laterCycle(k: Int, block: Int): PhaseInfo {
        val pos = k % laterWeeks
        return PhaseInfo(block + k / laterWeeks, pos + 1, phaseOfWeek(schedule!!.laterBlocks, pos + 1))
    }

    private fun phaseOfWeek(phases: List<Phase>, week: Int): Phase {
        var w = week
        for (p in phases) {
            if (w <= p.weeks) return p
            w -= p.weeks
        }
        return phases.last()
    }

    /** The phases of the block [info] falls in, in order. */
    private fun phasesOfBlock(info: PhaseInfo): List<Phase> =
        if (info.block == 1 && firstWeeks > 0) schedule!!.firstBlock else schedule!!.laterBlocks

    /** The first later week of this block with techniques on (for "Starts in week N of the block"). */
    fun firstTechniqueWeekInBlock(info: PhaseInfo): Int? {
        if (info.week == 0 || schedule == null) return null
        var start = 1
        for (p in phasesOfBlock(info)) {
            val end = start + p.weeks - 1
            if (p.techniques && end > info.week) return maxOf(start, info.week + 1)
            start = end + 1
        }
        return null
    }

    /** Weeks until the deload, when the phase after this one is a deload ("Deload in 3 weeks"). */
    fun weeksToNextDeload(info: PhaseInfo): Int? {
        if (info.week == 0 || info.isDeload || schedule == null) return null
        val phases = phasesOfBlock(info)
        var start = 1
        for ((i, p) in phases.withIndex()) {
            val end = start + p.weeks - 1
            if (info.week in start..end) {
                val next = phases.getOrNull(i + 1) ?: return null
                return if (next.holdLoad) end - info.week + 1 else null
            }
            start = end + 1
        }
        return null
    }

    /** SPEC 6.4: the phase changes the sets, the RIR target and whether techniques are on. */
    fun effective(lift: PlanLift, dayId: String, date: LocalDate): EffectiveLift {
        val ex = plan.exercise(lift.exercise) ?: error("lift references unknown exercise ${lift.exercise}")
        val info = phaseAt(date)
        val ph = info?.phase
        return EffectiveLift(
            exercise = ex,
            lift = lift,
            dayId = dayId,
            sets = ph?.sets?.apply(lift.sets) ?: lift.sets,
            rir = ph?.rirRange ?: lift.rirRange,
            techniqueOn = ph?.techniques ?: true,
            holdLoad = ph?.holdLoad ?: false,
            phase = info,
        )
    }

    /** The lift for [exerciseId] on [dayId], else its first place in the plan. */
    fun liftFor(exerciseId: String, dayId: String?): Pair<String, PlanLift>? {
        plan.days.firstOrNull { it.id == dayId }?.lifts?.firstOrNull { it.exercise == exerciseId }?.let {
            return dayId!! to
                it
        }
        for (d in plan.days) d.lifts.firstOrNull { it.exercise == exerciseId }?.let { return d.id to it }
        return null
    }

    /**
     * A deload session (SPEC 6.4): in a deload week, with no more sets than the deload gives the
     * lift. A full session logged in a deload week still counts for progression. The cycle that
     * counts is the one of the plan the session was done under.
     */
    fun isDeloadSession(s: SessionLog): Boolean {
        val under = programOf(s)
        if (under !== this) return under.isDeloadSession(s)
        val info = phaseAt(s.date) ?: return false
        if (!info.isDeload) return false
        val base = liftFor(s.exerciseId, s.dayId)?.second?.sets ?: return true
        return s.sets.size <= info.phase.sets.apply(base)
    }

    private fun programOf(s: SessionLog): Program = if (isMine(s)) this else others[s.planId] ?: this

    /** Done under this plan (or before plans were told apart). */
    fun isMine(s: SessionLog): Boolean = s.planId == null || s.planId == planId

    /**
     * The sessions of [exerciseId] that progress on this plan can be judged by: all of them,
     * except those done under another plan that asks for a different rep range. 60 kg × 15 on a
     * travel plan says little about 6–8 reps here. This is D2's rule, between plans (P73).
     */
    fun comparable(exerciseId: String, history: List<SessionLog>): List<SessionLog> {
        val mine = history.filter { it.exerciseId == exerciseId }
        if (others.isEmpty()) return mine
        val ranges = plan.days.flatMap { d -> d.lifts.filter { it.exercise == exerciseId }.map { it.reps } }.toSet()
        return mine.filter { s ->
            val under = programOf(s)
            under === this || under.liftFor(exerciseId, s.dayId)?.second?.let { it.reps in ranges } ?: true
        }
    }

    /** The first week after this one whose phase matches, within the next 60 weeks. */
    fun nextWeekWhere(today: LocalDate, test: (PhaseInfo?) -> Boolean): LocalDate? {
        val mon = Dates.mondayOf(today)
        for (i in 1..60) {
            val k = mon.plus(7 * i, DateTimeUnit.DAY)
            if (test(phaseAt(k))) return k
        }
        return null
    }

    /** Exercises in program order: each day's lifts in order, first appearance wins (prototype programOrder). */
    fun programOrder(): List<ExerciseDef> =
        plan.days.flatMap { d -> d.lifts.map { it.exercise } }.distinct().mapNotNull { plan.exercise(it) }

    /**
     * DECISIONS D2: prefer same-day history only when this exercise is on another day with a
     * different rep range.
     */
    fun prefersSameDay(exerciseId: String, dayId: String): Boolean {
        val here = plan.day(dayId)?.lifts?.firstOrNull { it.exercise == exerciseId } ?: return false
        return plan.days.any { d -> d.id != dayId && d.lifts.any { it.exercise == exerciseId && it.reps != here.reps } }
    }
}
