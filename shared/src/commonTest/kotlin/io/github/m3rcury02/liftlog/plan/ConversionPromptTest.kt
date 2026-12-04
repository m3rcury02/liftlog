package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConversionPromptTest {
    private val template = readRepoFile("prompts/plan-import-prompt.md")
    private val plan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!

    @Test
    fun currentPlanGoesIntoItsSection() {
        val json = PlanValidator.encode(plan)
        val p = ConversionPrompt.fill(template, json)
        val section = p.substring(p.indexOf(ConversionPrompt.CURRENT_HEADING), p.indexOf(ConversionPrompt.CONVERT_HEADING))
        assertTrue(section.contains("```json\n$json\n```"))
        assertFalse(p.contains(ConversionPrompt.PLACEHOLDER))
        assertTrue(p.contains("<paste the training plan here>")) // the user's part is left alone
        // What's pasted back can be read: the embedded plan is valid on its own.
        assertTrue(PlanValidator.validatePasted(section).ok)
    }

    @Test
    fun withoutAPlanTheSectionIsRemoved() {
        val p = ConversionPrompt.fill(template, null)
        assertFalse(p.contains(ConversionPrompt.CURRENT_HEADING))
        assertTrue(p.contains(ConversionPrompt.CONVERT_HEADING))
        assertTrue(p.startsWith("You convert a training plan"))
    }

    @Test
    fun anUnexpectedTemplateIsLeftAlone() {
        assertEquals("hello", ConversionPrompt.fill("hello", "{}"))
    }

    @Test
    fun designAsksForAPlanFromTheAnswers() {
        val r =
            PlanRequest(
                PlanRequest.Mode.DESIGN,
                daysPerWeek = 3,
                minutes = 45,
                place = PlanRequest.Place.HOME,
                experience = PlanRequest.Experience.NEW,
                goal = PlanRequest.Goal.FIT,
                notes = "Left knee hurts on lunges",
            )
        val p = ConversionPrompt.build(template, null, r)
        assertTrue(p.startsWith("You convert a training plan"))
        assertFalse(p.contains(ConversionPrompt.CURRENT_HEADING))
        assertFalse(p.contains(ConversionPrompt.CONVERT_HEADING))
        assertFalse(p.contains(ConversionPrompt.PLAN_PLACEHOLDER))
        assertTrue(p.contains(ConversionPrompt.DESIGN_HEADING))
        listOf(
            "- Days a week: 3",
            "- Time per workout: about 45 min",
            "- Where: home or a small gym",
            "- Experience: new to weight training",
            "- Goal: lose fat and get fitter",
            "- Notes from the lifter: Left knee hurts on lunges",
        ).forEach { assertTrue(p.contains(it), it) }
        assertTrue(p.contains("simple English"))
        assertTrue(p.contains("## Rules")) // the format and rules stay
    }

    @Test
    fun convertPutsThePlanTextInItsSection() {
        val p = ConversionPrompt.build(template, null, PlanRequest(PlanRequest.Mode.CONVERT, text = "Day 1: squat 3x8, bench 3x8"))
        val section = p.substring(p.indexOf(ConversionPrompt.CONVERT_HEADING))
        assertTrue(section.contains("Day 1: squat 3x8, bench 3x8"))
        assertFalse(p.contains(ConversionPrompt.PLAN_PLACEHOLDER))
        assertFalse(p.contains(ConversionPrompt.ABOUT_HEADING)) // nothing answered, no section
        // No text: the plan comes as a photo in the AI app.
        val photo = ConversionPrompt.build(template, null, PlanRequest(PlanRequest.Mode.CONVERT, goal = PlanRequest.Goal.MUSCLE))
        assertTrue(photo.contains("photo or file attached"))
        assertTrue(photo.contains("${ConversionPrompt.ABOUT_HEADING}\n\n- Goal: build muscle"))
    }

    @Test
    fun changeKeepsTheCurrentPlanAndItsIds() {
        val json = PlanValidator.encode(plan)
        val p = ConversionPrompt.build(template, json, PlanRequest(PlanRequest.Mode.CHANGE, text = "Swap leg press for lunges"))
        assertTrue(p.contains("```json\n$json\n```"))
        assertTrue(p.indexOf(ConversionPrompt.CURRENT_HEADING) < p.indexOf(ConversionPrompt.CHANGE_HEADING))
        assertTrue(p.contains("keep every id"))
        assertTrue(p.trimEnd().endsWith("understands."))
        assertTrue(p.contains("Swap leg press for lunges"))
    }

    @Test
    fun fixMessageListsEveryProblem() {
        val problems = listOf(Problem("days[0].blocks[0].lifts[0].rir", "use a hyphen, not a dash"), Problem("", "format: missing"))
        val m = ConversionPrompt.fixMessage(problems)
        assertTrue(m.contains("- days[0].blocks[0].lifts[0].rir: use a hyphen, not a dash\n"))
        assertTrue(m.contains("- format: missing\n"))
        assertTrue(m.contains("ONE ```json code block"))
        val many = ConversionPrompt.fixMessage(List(45) { Problem("p$it", "bad") })
        assertTrue(many.contains("…and 5 more"))
        assertFalse(many.contains("p44"))
    }
}
