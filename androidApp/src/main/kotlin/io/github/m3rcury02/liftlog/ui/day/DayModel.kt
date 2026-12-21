package io.github.m3rcury02.liftlog.ui.day

import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.data.Mappers
import io.github.m3rcury02.liftlog.data.SavedPlan
import io.github.m3rcury02.liftlog.engine.Checks
import io.github.m3rcury02.liftlog.engine.EffectiveLift
import io.github.m3rcury02.liftlog.engine.Notes
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.engine.Program
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import io.github.m3rcury02.liftlog.engine.Progression
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Status
import io.github.m3rcury02.liftlog.engine.Step
import io.github.m3rcury02.liftlog.engine.Suggestion
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.PlanDay
import kotlinx.datetime.LocalDate

/** Everything the app knows right now. */
data class WorkoutData(
    /** Every saved plan, oldest first, removed ones too (DECISIONS P72). */
    val allPlans: List<SavedPlan>,
    /** Every session, whichever plan it was done under. */
    val history: List<SessionLog>,
    val today: LocalDate,
    /** Every exercise ever seen, current and past. */
    val exercises: List<ExerciseEntity> = emptyList(),
) {
    /** The plan in use. */
    val plan: SavedPlan? = allPlans.firstOrNull { it.active }

    /** The plans on the lifter's list, the one in use included. */
    val plans: List<SavedPlan> = allPlans.filterNot { it.removed }

    /** The training cycle's dates, of the plan in use. */
    val settings: ProgramSettings get() = plan?.settings ?: ProgramSettings()

    val program: Program? by lazy {
        val others = allPlans.filter { it != plan }.associate { it.id to Program(it.plan, it.settings, it.id) }
        plan?.let { Program(it.plan, it.settings, it.id, others) }
    }

    /** The sessions done under the plan in use: what "next day" goes by. */
    val planHistory: List<SessionLog> by lazy { program?.let { p -> history.filter(p::isMine) } ?: history }

    /** The date of a plan's last session. */
    fun lastUsed(planId: Long): LocalDate? = history.filter { it.planId == planId }.maxOfOrNull { it.date }

    /** An exercise's definition: from the plan in use, else another plan, else the exercise table (past lifts). */
    fun exerciseDef(id: String): ExerciseDef? =
        plan?.plan?.exercise(id)
            ?: plans.firstNotNullOfOrNull { it.plan.exercise(id) }
            ?: exercises.firstOrNull { it.id == id }?.let { Mappers.def(it) }

    /** Where a session was done: "Day A", or "Day A, Travel plan" when that's another plan. */
    fun placeOf(s: SessionLog): String {
        val under = allPlans.firstOrNull { it.id == s.planId }
        val day = (under ?: plan)?.plan?.day(s.dayId)?.name ?: "Day ${s.dayId}"
        return if (under == null || under == plan) day else "$day, ${under.plan.name}"
    }
}

data class LiftModel(
    val eff: EffectiveLift,
    val label: String,
    val suggestion: Suggestion,
    val stalled: Boolean,
    val status: Status,
    /** Sessions logged for this exercise, ever. */
    val sessions: Int,
) {
    val id: String get() = eff.id

    /** Sets logged today (any day tab). */
    val logged: Int get() = suggestion.today?.sets?.size ?: 0

    val complete: Boolean get() = logged >= eff.sets
}

data class BlockModel(val index: Int, val header: String, val block: PlanBlock, val lifts: List<LiftModel>)

/** One day tab, as SPEC 8.1 shows it. */
data class DayModel(
    val day: PlanDay,
    val program: Program,
    val today: LocalDate,
    val blocks: List<BlockModel>,
    val setsDone: Int,
    val setsTotal: Int,
    val next: Step?,
    val banner: Pair<String, String>?,
    /** Lifts that went backwards this week (shown when 2+ and not a deload week). */
    val backwards: List<String>,
) {
    val lifts: List<LiftModel> get() = blocks.flatMap { it.lifts }

    fun lift(id: String): LiftModel? = lifts.firstOrNull { it.id == id }

    fun blockOf(id: String): BlockModel? = blocks.firstOrNull { b -> b.lifts.any { it.id == id } }

    companion object {
        fun build(data: WorkoutData, dayId: String): DayModel? {
            val program = data.program ?: return null
            val day = program.plan.day(dayId) ?: return null
            val today = data.today
            val history = data.history
            val blocks =
                day.blocks.mapIndexed { bi, b ->
                    BlockModel(
                        index = bi,
                        header = Notes.blockHeader(day, bi),
                        block = b,
                        lifts =
                            b.lifts.map { l ->
                                val eff = program.effective(l, day.id, today)
                                val s = Progression.suggest(eff, history, today, day.id, program)
                                val stalled = Checks.stalled(eff, history, program)
                                LiftModel(
                                    eff,
                                    Order.labelOf(day, l.exercise),
                                    s,
                                    stalled,
                                    Notes.status(eff, s, stalled),
                                    history.count {
                                        it.exerciseId ==
                                            l.exercise
                                    },
                                )
                            },
                    )
                }
            val (done, total) = Order.setsDone(day, program, today, history)
            val phase = program.phaseAt(today)
            return DayModel(
                day = day,
                program = program,
                today = today,
                blocks = blocks,
                setsDone = done,
                setsTotal = total,
                next = Order.nextStep(day, program, today, history),
                banner = Notes.phaseBanner(phase, program),
                backwards = if (phase?.isDeload == true) emptyList() else Checks.regressedThisWeek(program, history, today),
            )
        }
    }
}
