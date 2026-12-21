package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.engine.Fixture.exercise
import io.github.m3rcury02.liftlog.engine.Fixture.lift
import io.github.m3rcury02.liftlog.engine.Fixture.planOf
import io.github.m3rcury02.liftlog.engine.Fixture.session
import io.github.m3rcury02.liftlog.plan.BlockSchedule
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.Phase
import io.github.m3rcury02.liftlog.plan.SetsRule
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** One history, several plans (DECISIONS P73). */
class SeveralPlansTest {
    private val today = LocalDate(2026, 11, 18)
    private val squat = exercise("hack-squat", Load.TOTAL, 2.5)
    private val gym = 1L
    private val travel = 2L

    /** A deload every other week. */
    private val cycle =
        BlockSchedule(
            firstBlock = emptyList(),
            laterBlocks =
                listOf(
                    Phase("Full", 1, SetsRule.BASE, "1-2", techniques = true),
                    Phase("Deload", 1, SetsRule.HALF, "3-4", techniques = false, holdLoad = true),
                ),
        )

    private fun SessionLog.on(plan: Long?) = copy(planId = plan)

    private fun program(
        reps: IntRange = 6..10,
        otherReps: IntRange = 6..10,
        otherSchedule: BlockSchedule? = null,
        otherStart: LocalDate? = null,
    ): Program {
        val other =
            Program(planOf(lift(squat, 2, otherReps, "1-2"), schedule = otherSchedule), ProgramSettings(otherStart), travel)
        return Program(planOf(lift(squat, 3, reps, "1-2")), ProgramSettings(), gym, mapOf(travel to other))
    }

    private fun suggest(p: Program, vararg history: SessionLog) =
        Progression.suggest(p.effective(p.plan.days[0].lifts[0], "A", today), history.toList(), today, "A", p)

    @Test
    fun aLiftCarriesOnFromTheOtherPlan() {
        val s =
            suggest(
                program(),
                session("hack-squat", today.minusDays(9), "A", 50.0, 8, 8, 8).on(gym),
                session("hack-squat", today.minusDays(2), "A", 55.0, 10, 10, 10).on(travel),
            )
        assertEquals(57.5, assertIs<Suggestion.AddWeight>(s).weightKg)
    }

    @Test
    fun anotherRepRangeOnTheOtherPlanDoesNotCount() {
        val here = session("hack-squat", today.minusDays(9), "A", 50.0, 10, 10, 10).on(gym)
        val there = session("hack-squat", today.minusDays(2), "A", 30.0, 15, 15).on(travel)
        val p = program(otherReps = 12..20)
        assertEquals(52.5, assertIs<Suggestion.AddWeight>(suggest(p, here, there)).weightKg)
        // Nothing else to go by: it's still better than no weight at all.
        assertEquals(30.0, suggest(p, there).last?.workingWeight)
    }

    @Test
    fun easyWeeksAreReadFromThePlanTheyWereDoneOn() {
        // The travel plan was in its easy week two days ago; this plan has no cycle at all.
        val p = program(otherSchedule = cycle, otherStart = LocalDate(2026, 11, 9))
        val easy = session("hack-squat", today.minusDays(2), "A", 30.0, 10).on(travel)
        assertTrue(p.isDeloadSession(easy))
        assertFalse(p.isDeloadSession(easy.on(gym)))
        val full = session("hack-squat", today.minusDays(9), "A", 50.0, 10, 10, 10).on(gym)
        assertEquals(52.5, assertIs<Suggestion.AddWeight>(suggest(p, full, easy)).weightKg)
    }

    @Test
    fun aSessionFromBeforePlansWereToldApartIsThisPlans() {
        val p = program(otherReps = 12..20)
        val s = session("hack-squat", today.minusDays(2), "A", 50.0, 10, 10, 10)
        assertTrue(p.isMine(s))
        assertEquals(listOf(s), p.comparable("hack-squat", listOf(s)))
        // So is one from a plan that isn't known here.
        assertEquals(listOf(s.on(9)), p.comparable("hack-squat", listOf(s.on(9))))
    }

    @Test
    fun switchingRepRangesIsNeitherAStallNorAStepBack() {
        val p = program(otherReps = 12..20)
        val monday = Dates.mondayOf(today)
        val there = session("hack-squat", monday.minusDays(3), "A", 50.0, 16, 16, 16).on(travel)
        val here = session("hack-squat", monday, "A", 50.0, 9, 9, 9).on(gym)
        assertEquals(emptyList(), Checks.regressedThisWeek(p, listOf(there, here), today))
        // The same drop on comparable plans is one.
        assertEquals(listOf("Hack squat"), Checks.regressedThisWeek(program(), listOf(there, here), today))

        // Better every time on this plan; a travel session in between must not read as a stall.
        val lift = p.effective(p.plan.days[0].lifts[0], "A", today)
        val better = (0..3).map { session("hack-squat", today.minusDays(40 - it * 7), "A", 50.0 + it * 2.5, 8, 8, 8).on(gym) }
        assertFalse(Checks.stalled(lift, better + there, p))
    }

    @Test
    fun aDayWithTheSameLetterOnAnotherPlanIsNotTheSameDay() {
        // On this plan the squat is on two days with different reps, so the same day's session counts (D2).
        val two = planOf(lift(squat, 3, 6..10, "1-2"))
        val b = two.days[0].copy(id = "B", name = "Day B", blocks = planOf(lift(squat, 3, 12..15, "1-2")).days[0].blocks)
        val other = Program(planOf(lift(squat, 3, 6..10, "1-2")), ProgramSettings(), travel)
        val p = Program(two.copy(days = two.days + b), ProgramSettings(), gym, mapOf(travel to other))
        val mineA = session("hack-squat", today.minusDays(9), "A", 60.0, 8, 8, 8).on(gym)
        val theirA = session("hack-squat", today.minusDays(2), "A", 40.0, 8, 8, 8).on(travel)
        assertEquals(60.0, Progression.pickLast(listOf(mineA, theirA), p, "hack-squat", "A")?.workingWeight)
    }

    @Test
    fun aPlansCycleWhenItsPutInUse() {
        fun start(plan: LiftPlan, blockStart: LocalDate?, lastUsed: LocalDate?) =
            CycleStart.of(plan, ProgramSettings(blockStart), lastUsed, today)
        val with = planOf(lift(squat, 3, 6..10, "1-2"), schedule = cycle)
        val without = planOf(lift(squat, 3, 6..10, "1-2"))
        assertEquals(CycleStart.KEEP, start(without, null, null))
        assertEquals(CycleStart.START, start(with, null, null))
        // Used last week: carry on. Two weeks away or more: ask.
        assertEquals(CycleStart.KEEP, start(with, today.minusDays(60), today.minusDays(7)))
        assertEquals(CycleStart.ASK, start(with, today.minusDays(60), today.minusDays(14)))
        // Started this week and not used yet, or started long ago and never used.
        assertEquals(CycleStart.KEEP, start(with, Dates.mondayOf(today), null))
        assertEquals(CycleStart.KEEP, start(with, Dates.mondayOf(today), today.minusDays(90)))
        assertEquals(CycleStart.ASK, start(with, today.minusDays(60), null))
    }

    @Test
    fun anotherPlansDayDoesNotSteerThisOnesSupersets() {
        val curl = exercise("leg-curl", Load.TOTAL, 2.5)
        val plan = planOf(lift(squat, 2, 6..10, "1-2"), lift(curl, 2, 6..10, "1-2"))
        val other = Program(plan, ProgramSettings(), travel)
        val p = Program(plan, ProgramSettings(), gym, mapOf(travel to other))
        // A leg curl on the travel plan's own day A earlier today: this plan still starts at its first block.
        val step = Order.nextStep(plan.days[0], p, today, listOf(session("leg-curl", today, "A", 20.0, 10).on(travel)))
        assertEquals("hack-squat", step?.exerciseId)
        assertEquals(
            "leg-curl",
            Order.nextStep(plan.days[0], p, today, listOf(session("leg-curl", today, "A", 20.0, 10).on(gym)))?.exerciseId,
        )
    }
}
