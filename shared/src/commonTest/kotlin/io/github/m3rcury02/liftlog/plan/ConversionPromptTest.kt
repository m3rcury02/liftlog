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
        val profile =
            LifterProfile(
                goal = LifterProfile.Goal.FIT,
                weekdays = setOf(1, 3, 5),
                minutes = 45,
                place = LifterProfile.Place.HOME,
                equipment = setOf(LifterProfile.Equipment.BENCH, LifterProfile.Equipment.DUMBBELLS),
                experience = LifterProfile.Experience.NEW,
                pain = setOf(LifterProfile.Pain.KNEES),
                notes = "Left knee hurts on lunges",
            )
        val p = ConversionPrompt.build(template, null, PlanRequest(PlanRequest.Mode.DESIGN, profile))
        assertTrue(p.startsWith("You convert a training plan"))
        assertFalse(p.contains(ConversionPrompt.CURRENT_HEADING))
        assertFalse(p.contains(ConversionPrompt.CONVERT_HEADING))
        assertFalse(p.contains(ConversionPrompt.PLAN_PLACEHOLDER))
        assertTrue(p.indexOf(ConversionPrompt.DESIGN_HEADING) < p.indexOf(ConversionPrompt.ABOUT_HEADING))
        assertTrue(p.indexOf(ConversionPrompt.ABOUT_HEADING) < p.indexOf(ConversionPrompt.RULES_HEADING))
        listOf(
            "- Goal: lose fat and get fitter.",
            "- Training days: Mon, Wed, Fri (3 days a week).",
            "- Time per workout: about 45 min, warm-up included.",
            "- Where: at home with only: dumbbells, a bench.",
            "- Experience: new to weight training (less than 6 months).",
            "- Pain or injury: knees.",
            "- Notes from the lifter: Left knee hurts on lunges",
            "1. **Days.** 3 workouts a week: three full-body workouts",
            "day A is the first of these",
            "each main muscle (chest, back, shoulders, arms, quads, hamstrings, glutes): 6–10.",
            "Effort \"2-3\"",
            "Use only what they listed under Where",
            "Give every lift a `cue`",
            "No techniques",
            "Each workout must fit about 45 min",
            "No `block_schedule`",
            "Knees: avoid deep, heavy knee bends",
            "Add to `warnings`: pain during a lift",
            "their week (\"Mon: A · Wed: B …\")",
        ).forEach { assertTrue(p.contains(it), it) }
        assertFalse(p.contains("back-to-back days (")) // Mon, Wed, Fri: never two days in a row
        assertTrue(p.trimEnd().endsWith("understands."))
        assertTrue(p.contains("## Rules")) // the format and rules stay
    }

    @Test
    fun convertPutsThePlanTextInItsSection() {
        val p = ConversionPrompt.build(template, null, PlanRequest(PlanRequest.Mode.CONVERT, text = "Day 1: squat 3x8, bench 3x8"))
        val section = p.substring(p.indexOf(ConversionPrompt.CONVERT_HEADING))
        assertTrue(section.contains("Day 1: squat 3x8, bench 3x8"))
        assertFalse(p.contains(ConversionPrompt.PLAN_PLACEHOLDER))
        assertFalse(p.contains(ConversionPrompt.ABOUT_HEADING)) // nothing answered, no section
        assertFalse(p.contains(ConversionPrompt.RULES_HEADING)) // the trainer's plan is followed, not redesigned
        // No text: the plan comes as a photo in the AI app. Saved answers help choose between options.
        val photo =
            ConversionPrompt.build(
                template,
                null,
                PlanRequest(PlanRequest.Mode.CONVERT, LifterProfile(goal = LifterProfile.Goal.MUSCLE)),
            )
        assertTrue(photo.contains("photo or file attached"))
        assertTrue(photo.contains("${ConversionPrompt.ABOUT_HEADING}\n\n- Goal: build muscle."))
        assertTrue(photo.contains("Follow the plan as written."))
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
        assertFalse(p.contains(ConversionPrompt.RULES_HEADING))
        // The saved answers go along, so a change doesn't undo what suits them.
        val withPain =
            ConversionPrompt.build(
                template,
                json,
                PlanRequest(PlanRequest.Mode.CHANGE, LifterProfile(pain = setOf(LifterProfile.Pain.SHOULDERS)), "Fewer days"),
            )
        assertTrue(withPain.contains("- Pain or injury: shoulders."))
        assertTrue(withPain.contains("above all any pain or health"))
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

    @Test
    fun liftsFromOtherPlansAreListedSoTheirIdsAreReused() {
        val known = listOf(ExerciseDef("goblet-squat", "Goblet squat", Load.PER_DUMBBELL, 2.0))
        val line = "- `goblet-squat`: Goblet squat (per_dumbbell)"
        val json = PlanValidator.encode(plan)
        val p = ConversionPrompt.build(template, json, PlanRequest(PlanRequest.Mode.DESIGN), known)
        val at = listOf(ConversionPrompt.CURRENT_HEADING, ConversionPrompt.KNOWN_HEADING, line, ConversionPrompt.DESIGN_HEADING)
        assertEquals(at.map { p.indexOf(it) }.sorted(), at.map { p.indexOf(it) })
        assertTrue(at.all { it in p })
        assertTrue(p.contains("```json\n$json\n```"))
        // Also when there's no plan any more, only past lifts.
        val none = ConversionPrompt.fill(template, null, known)
        assertFalse(none.contains(ConversionPrompt.CURRENT_HEADING))
        assertTrue(none.contains(line) && none.contains(ConversionPrompt.CONVERT_HEADING))
        assertFalse(ConversionPrompt.fill(template, json).contains(ConversionPrompt.KNOWN_HEADING))
    }

    @Test
    fun ourOwnMessageIsNotAnAnswer() {
        val json = PlanValidator.encode(plan)
        assertTrue(template.startsWith(ConversionPrompt.OPENING))
        assertTrue(ConversionPrompt.isAnswer("Here you go:\n```json\n$json\n```"))
        assertTrue(ConversionPrompt.isAnswer("""{"format":"liftplan/1"}"""))
        assertFalse(ConversionPrompt.isAnswer(ConversionPrompt.build(template, json, PlanRequest(PlanRequest.Mode.CHANGE, text = "x"))))
        assertFalse(ConversionPrompt.isAnswer("""{"format":"liftlog-backup/1"}"""))
        assertFalse(ConversionPrompt.isAnswer("the liftplan/1 format"))
    }

    @Test
    fun aFixRequestStandsOnItsOwn() {
        val problems = listOf(Problem("days[0].name", "is missing."))
        val r = ConversionPrompt.fixRequest(template, "Sure!\n```json\n{\"format\": \"liftplan/1\"}\n```", problems)
        assertTrue(r.startsWith(ConversionPrompt.OPENING))
        assertTrue(r.contains("## Rules"))
        assertTrue(r.contains("```json\n{\"format\": \"liftplan/1\"}\n```"))
        assertTrue(r.contains("- days[0].name: is missing.\n"))
        assertFalse(r.contains(ConversionPrompt.CURRENT_HEADING) || r.contains(ConversionPrompt.CONVERT_HEADING))
        assertFalse(ConversionPrompt.isAnswer(r))
        // No plan in it at all: only the list of problems.
        assertEquals(ConversionPrompt.fixMessage(problems), ConversionPrompt.fixRequest(template, "Hello", problems))
    }
}
