package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.plan.LiftPlan
import kotlinx.datetime.LocalDate

/** What happens to a plan's training cycle when the plan is put in use (DECISIONS P75). */
enum class CycleStart {
    /** Leave its dates alone. */
    KEEP,

    /** It has never run: week 1 is this week. */
    START,

    /** It's been a while: ask whether to start again or carry on. */
    ASK,
    ;

    companion object {
        /** Weeks away after which carrying on with the old dates is no longer the obvious choice. */
        const val AWAY_WEEKS = 2

        /** [lastUsed]: the date of the plan's last logged session. */
        fun of(plan: LiftPlan, settings: ProgramSettings, lastUsed: LocalDate?, today: LocalDate): CycleStart {
            if (plan.blockSchedule == null) return KEEP
            val start = settings.blockStart ?: return START
            val active = maxOf(start, lastUsed ?: start)
            return if (Dates.weeksBetween(active, today) >= AWAY_WEEKS) ASK else KEEP
        }
    }
}
