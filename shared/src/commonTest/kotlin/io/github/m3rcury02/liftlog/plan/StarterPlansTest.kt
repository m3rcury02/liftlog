package io.github.m3rcury02.liftlog.plan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The ready-made plans (DECISIONS P72) pass the same checks as an AI's answer, with nothing to warn about. */
class StarterPlansTest {
    @Test
    fun everyPlanPassesTheImportCheckWithoutWarnings() {
        StarterPlans.all.forEach { s ->
            val r = PlanValidator.validatePasted(s.json)
            assertTrue(r.ok, "${s.id}: ${r.errors}")
            assertEquals(emptyList(), r.warnings, s.id)
            assertEquals(s.plan, r.plan, "${s.id} survives the round trip unchanged")
        }
    }

    @Test
    fun idsAndTitlesAreUnique() {
        assertEquals(StarterPlans.all.size, StarterPlans.all.map { it.id }.toSet().size)
        assertEquals(StarterPlans.all.size, StarterPlans.all.map { it.title }.toSet().size)
        StarterPlans.all.forEach { assertEquals(it, StarterPlans.byId(it.id)) }
        assertNull(StarterPlans.byId("nope"))
    }

    @Test
    fun everyWorkoutFitsAnHour() {
        StarterPlans.all.forEach { s ->
            s.plan.days.forEach { d ->
                val min = PlanSummary.estimatedMinutes(d)
                assertTrue(min in 30..60, "${s.id} ${d.name}: $min min")
            }
            assertTrue(s.minutes <= 60)
        }
    }

    @Test
    fun everyLiftHasACueAndEveryExerciseHasSwaps() {
        StarterPlans.all.forEach { s ->
            s.plan.days.flatMap { it.lifts }.forEach { l -> assertNotNull(l.cue, "${s.id} ${l.exercise}") }
            s.plan.exercises.forEach { e -> assertTrue(e.swaps.size in 1..3, "${s.id} ${e.id}") }
        }
    }

    @Test
    fun aSharedIdMeansTheSameExerciseInEveryPlan() {
        // Switching plans keeps a lift's history only because the id is the same; the definition must match too.
        val byId = StarterPlans.all.flatMap { it.plan.exercises }.groupBy { it.id }
        byId.forEach { (id, defs) -> assertEquals(1, defs.toSet().size, id) }
    }

    @Test
    fun beginnersGetNoCycleAndTheFourDayPlanHasEasyWeeks() {
        assertNull(StarterPlans.fullBody3.plan.blockSchedule)
        assertNull(StarterPlans.fullBody2.plan.blockSchedule)
        assertNull(StarterPlans.homeDumbbells3.plan.blockSchedule)
        val bs = assertNotNull(StarterPlans.upperLower4.plan.blockSchedule)
        assertTrue(bs.laterBlocks.any { it.holdLoad }, "\"Start an easy week now\" needs a hold_load phase (P16)")
    }

    @Test
    fun beginnerPlansLeaveRepsToSpareAndUseNoTechniques() {
        listOf(StarterPlans.fullBody3, StarterPlans.homeDumbbells3).forEach { s ->
            s.plan.days.flatMap { it.lifts }.forEach { l ->
                assertEquals(Rir(2, 3), l.rirRange, "${s.id} ${l.exercise}")
                assertEquals(Technique.NONE, l.technique)
            }
        }
    }

    @Test
    fun switchingBetweenStarterPlansKeepsSharedLifts() {
        val from = StarterPlans.fullBody3.plan
        val to = StarterPlans.upperLower4.plan
        val d = PlanDiff.compare(from, to, from.exercises.map { PlanDiff.Known(it.id, it.name, archived = false) })
        val kept = d.kept.map { it.id }.toSet()
        assertTrue("leg-press" in kept && "lat-pulldown" in kept && "db-shoulder-press" in kept, kept.toString())
    }

    @Test
    fun theFirstLiftOfEveryDayWarmsUp() {
        StarterPlans.all.forEach { s ->
            s.plan.days.forEach { d -> assertTrue(d.lifts.first().warmup != Warmup.NONE, "${s.id} ${d.name}") }
        }
    }
}
