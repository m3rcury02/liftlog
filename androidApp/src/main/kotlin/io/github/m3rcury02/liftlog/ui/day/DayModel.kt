package io.github.m3rcury02.liftlog.ui.day

import io.github.m3rcury02.liftlog.data.CurrentPlan
import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.data.Mappers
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
    val plan: CurrentPlan?,
    val history: List<SessionLog>,
    val settings: ProgramSettings,
    val today: LocalDate,
    /** Every exercise ever seen, current and past. */
    val exercises: List<ExerciseEntity> = emptyList(),
    /** Lifts skipped today, as "dayId|exerciseId" (DECISIONS P73). */
    val skipped: Set<String> = emptySet(),
) {
    /** The exercise ids skipped today on [dayId]. */
    fun skippedOn(dayId: String): Set<String> = Skips.on(skipped, dayId)

    val program: Program? by lazy { plan?.let { Program(it.plan, settings) } }

    /** An exercise's definition: from the current plan, else from the exercise table (past lifts). */
    fun exerciseDef(id: String): ExerciseDef? = plan?.plan?.exercise(id) ?: exercises.firstOrNull { it.id == id }?.let { Mappers.def(it) }
}

/** Keys for lifts skipped today (DECISIONS P73): "dayId|exerciseId". */
object Skips {
    fun key(dayId: String, exerciseId: String) = "$dayId|$exerciseId"

    /** Exercise ids never hold "|"; a day id might, so split at the last one. */
    fun on(keys: Set<String>, dayId: String): Set<String> =
        keys.filter { it.substringBeforeLast('|') == dayId }.map { it.substringAfterLast('|') }.toSet()
}

data class LiftModel(
    val eff: EffectiveLift,
    val label: String,
    val suggestion: Suggestion,
    val stalled: Boolean,
    val status: Status,
    /** Sessions logged for this exercise, ever. */
    val sessions: Int,
    /** Skipped today (DECISIONS P73): finished with whatever was logged. */
    val skipped: Boolean = false,
) {
    val id: String get() = eff.id

    /** Sets logged today (any day tab). */
    val logged: Int get() = suggestion.today?.sets?.size ?: 0

    val complete: Boolean get() = logged >= eff.sets

    /** Nothing more to do today: every set logged, or skipped. */
    val finished: Boolean get() = complete || skipped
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
            val skipped = data.skippedOn(dayId)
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
                                    history.count { it.exerciseId == l.exercise },
                                    skipped = l.exercise in skipped,
                                )
                            },
                    )
                }
            val (done, total) = Order.setsDone(day, program, today, history, skipped)
            val phase = program.phaseAt(today)
            return DayModel(
                day = day,
                program = program,
                today = today,
                blocks = blocks,
                setsDone = done,
                setsTotal = total,
                next = Order.nextStep(day, program, today, history, skipped),
                banner = Notes.phaseBanner(phase, program),
                backwards = if (phase?.isDeload == true) emptyList() else Checks.regressedThisWeek(program, history, today),
            )
        }
    }
}
