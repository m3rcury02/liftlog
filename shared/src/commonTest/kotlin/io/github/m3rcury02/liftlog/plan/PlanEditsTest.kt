package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanEditsTest {
    private val plan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!
    private val squat = plan.exercise("hack-squat")!!
    private val squatA = plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }

    private fun ok(r: PlanEdits.Result) = assertIs<PlanEdits.Ok>(r, (r as? PlanEdits.Refused)?.problems.toString())

    @Test
    fun editRecordsTheChangedFields() {
        val f = PlanEdits.LiftForm.of(squat, squatA).copy(sets = 4, incrementKg = 5.0, cue = "Slow down")
        val r = ok(PlanEdits.editLift(plan, "A", "hack-squat", f))
        assertEquals(4, r.plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }.sets)
        assertEquals(5.0, r.plan.exercise("hack-squat")!!.incrementKg)
        assertEquals(mapOf("hack-squat" to setOf("A.sets", "increment_kg", "A.cue")), r.editedFields)
    }

    @Test
    fun anEditThatBreaksARuleIsRefused() {
        val f = PlanEdits.LiftForm.of(squat, squatA).copy(repMin = 12, repMax = 8)
        val r = assertIs<PlanEdits.Refused>(PlanEdits.editLift(plan, "A", "hack-squat", f))
        assertTrue(r.problems.single().contains("minimum (12) is more than the maximum (8)"))
        val badRir = PlanEdits.LiftForm.of(squat, squatA).copy(rir = "1–2")
        assertIs<PlanEdits.Refused>(PlanEdits.editLift(plan, "A", "hack-squat", badRir))
    }

    @Test
    fun removingTheOnlyPlaceOfALiftRetiresIt() {
        val r = ok(PlanEdits.removeLift(plan, "B", "rdl"))
        assertNull(r.plan.exercise("rdl"))
        assertEquals(3, r.plan.day("B")!!.blocks.size) // the empty block went too
    }

    @Test
    fun aDayKeepsAtLeastOneLift() {
        val tiny = plan.copy(days = plan.days.map { if (it.id == "B") it.copy(blocks = it.blocks.take(1)) else it })
        assertIs<PlanEdits.Refused>(PlanEdits.removeLift(tiny, "B", "rdl"))
    }

    @Test
    fun reorderSplitAndJoin() {
        val swapped = ok(PlanEdits.moveLift(plan, "A", "standing-calf-raise", -1)).plan
        assertEquals("standing-calf-raise", swapped.day("A")!!.blocks[0].lifts[0].exercise)
        val blocks = ok(PlanEdits.moveBlock(plan, "A", 1, -1)).plan
        assertEquals("incline-db-press", blocks.day("A")!!.blocks[0].lifts[0].exercise)
        val split = ok(PlanEdits.splitLift(plan, "A", "standing-calf-raise")).plan
        assertEquals(5, split.day("A")!!.blocks.size)
        assertEquals(listOf("standing-calf-raise"), split.day("A")!!.blocks[1].lifts.map { it.exercise })
        val joined = ok(PlanEdits.joinBlockAbove(split, "A", 1)).plan
        assertEquals(plan.day("A"), joined.day("A"))
    }

    @Test
    fun joiningIntoAFullBlockIsRefused() {
        // Day B block 3 is a tri-set; joining block 4's two lifts would make five.
        assertIs<PlanEdits.Refused>(PlanEdits.joinBlockAbove(plan, "B", 3))
    }

    @Test
    fun addANewLiftOrAnExistingOne() {
        val dip = ExerciseDef("dip", "Dip", Load.BODYWEIGHT_PLUS, 2.5)
        val r = ok(PlanEdits.addLift(plan, "C", dip, PlanLift("dip", 3, listOf(8, 12), "1-2", 90)))
        assertEquals(5, r.plan.day("C")!!.blocks.size)
        assertEquals(26, r.plan.exercises.size)
        // An exercise already on the day can't be added twice.
        assertIs<PlanEdits.Refused>(
            PlanEdits.addLift(plan, "C", plan.exercise("leg-press")!!, PlanLift("leg-press", 3, listOf(8, 12), "1-2", 90)),
        )
    }

    @Test
    fun handEditsBecomeConflictsOnTheNextImport() {
        val mine = ok(PlanEdits.editLift(plan, "A", "hack-squat", PlanEdits.LiftForm.of(squat, squatA).copy(sets = 4, restAfterSec = 75)))
        val incoming = plan // the LLM's new plan still says 3 sets and 60 s
        val c = UserEdits.conflicts(mine.plan, incoming, mine.editedFields)
        assertEquals(listOf("A.rest_after_sec", "A.sets"), c.map { it.field })
        assertEquals("Hack squat · sets on Day A", c.first { it.field == "A.sets" }.label)
        assertEquals("4" to "3", c.first { it.field == "A.sets" }.let { it.mine to it.theirs })
        // Keep mine for sets, take theirs for rest.
        val merged = UserEdits.keepMine(mine.plan, incoming, c.filter { it.field == "A.sets" })
        val l = merged.day("A")!!.lifts.first { it.exercise == "hack-squat" }
        assertEquals(4, l.sets)
        assertEquals(60, l.restAfterSec)
    }

    @Test
    fun noConflictWhenTheNewPlanAgrees() {
        val mine = ok(PlanEdits.editLift(plan, "A", "hack-squat", PlanEdits.LiftForm.of(squat, squatA).copy(sets = 4)))
        assertTrue(UserEdits.conflicts(mine.plan, mine.plan, mine.editedFields).isEmpty())
    }

    @Test
    fun renamingKeepsEverythingElse() {
        val r = ok(PlanEdits.rename(plan, "  Gym plan "))
        assertEquals(plan.copy(name = "Gym plan"), r.plan)
        assertTrue(r.editedFields.isEmpty())
        assertIs<PlanEdits.Refused>(PlanEdits.rename(plan, "  "))
        assertIs<PlanEdits.Refused>(PlanEdits.rename(plan, "x".repeat(81)))
        assertTrue(PlanValidator.validateJson(PlanValidator.encode(ok(PlanEdits.rename(plan, "x".repeat(80))).plan)).ok)
    }
}
