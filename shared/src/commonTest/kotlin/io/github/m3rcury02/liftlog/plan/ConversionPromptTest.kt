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
        assertTrue(p.startsWith(ConversionPrompt.OPENING))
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
        assertTrue(p.startsWith(ConversionPrompt.OPENING))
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
        assertTrue(p.contains("Design one for the lifter in ABOUT THE LIFTER"))
        assertFalse(p.contains("Don't make one up.")) // only about a plan to convert
        // Nothing answered: the message doesn't point to a section that isn't there.
        val none = ConversionPrompt.build(template, null, PlanRequest(PlanRequest.Mode.DESIGN))
        assertFalse(none.contains("ABOUT THE LIFTER"))
        assertTrue(none.contains("a typical lifter"))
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
        assertTrue(photo.contains("The plan comes first."))
        // The template's own instructions stay, so a forgotten photo doesn't become an invented plan.
        listOf(p, photo).forEach { assertTrue(it.contains("Don't make one up.")) }
    }

    @Test
    fun changeKeepsTheCurrentPlanAndItsIds() {
        val json = PlanValidator.encode(plan)
        val p = ConversionPrompt.build(template, json, PlanRequest(PlanRequest.Mode.CHANGE, text = "Swap leg press for lunges"))
        assertTrue(p.contains("```json\n$json\n```"))
        assertTrue(p.indexOf(ConversionPrompt.CURRENT_HEADING) < p.indexOf(ConversionPrompt.CHANGE_HEADING))
        assertTrue(p.contains("that stays keeps its id; a different exercise never takes over an old one's id"))
        assertTrue(p.contains("Whatever they don't mention stays exactly as it is"))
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
        assertTrue(m.contains("Change only what the problems need"))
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

    /**
     * DECISIONS P81: the AI is told every limit it's checked against. When one changes in
     * [PlanValidator], change it in the prompt and here.
     */
    @Test
    fun thePromptStatesTheValidatorsLimits() {
        val format = template.substringAfter("## Format").substringBefore("## Rules")
        listOf(
            "\"name\": string (≤ 80 chars)",
            "≤ 2000 chars",
            "\"exercises\": [   // 1 to 200",
            "≤ 40 chars, lowercase letters and digits joined by single hyphens",
            "≤ 60 chars",
            "more than 0, at most 50",
            "optional, 0 to 50",
            "at most 4, each ≤ 40 chars",
            "\"days\": [   // 1 to 7",
            "≤ 8 chars",
            "\"blocks\": [   // 1 to 12",
            "4 = circuit",
            "at most once a day",
            "\"sets\": 1 to 10",
            "[min, max] (1 to 100)",
            "0 to 9, lower number first",
            "\"rest_after_sec\": 10 to 900",
            "≤ 24 chars",
            "\"cue\": string (optional, ≤ 80 chars)",
            "0 to 8, done once",
            "1 to 8, repeated",
            "phase = { \"name\": string (≤ 30 chars), \"weeks\": 1 to 26",
            "\"decisions\": [string] (at most 50, each ≤ 500 chars)",
            "\"warnings\": [string] (at most 50, each ≤ 500 chars)",
            "are whole numbers",
        ).forEach { assertTrue(format.contains(it), it) }
        // Every value of every fixed list.
        (
            Load.entries.map { it.name } + Warmup.entries.map { it.name } + Technique.entries.map { it.name } +
                SetsRule.entries.map { it.name }
        )
            .forEach { assertTrue(format.contains("\"${it.lowercase()}\""), it) }
    }

    /** The limits above are the ones really enforced: at the limit a plan passes, one past it fails. */
    @Test
    fun theStatedLimitsAreTheRealOnes() {
        fun ok(
            name: Int = 5,
            id: Int = 5,
            swaps: Int = 0,
            swap: Int = 5,
            days: Int = 1,
            blocks: Int = 1,
            sets: Int = 3,
            reps: String = "[8, 12]",
            rest: Int = 90,
            restText: Int = 5,
            cue: Int = 5,
            increment: String = "2.5",
            weeks: Int = 4,
            later: Int = 1,
            first: Int = 0,
            notes: Int = 5,
            decisions: Int = 0,
            decision: Int = 5,
        ): Boolean {
            fun t(n: Int) = "\"" + "a".repeat(n) + "\""
            val ids = List(blocks) { if (it == 0) "a".repeat(id) else "x$it" }
            val exercises =
                ids.joinToString {
                    """{"id":"$it","name":"X","load":"total","increment_kg":$increment,"swaps":[${List(swaps) {
                        t(swap)
                    }.joinToString()}]}"""
                }
            val lifts =
                ids.joinToString {
                    """{"lifts":[{"exercise":"$it","sets":$sets,"reps":$reps,"rir":"1-2","rest_after_sec":$rest,""" +
                        """"rest_text":${t(restText)},"cue":${t(cue)}}]}"""
                }
            val phase = """{"name":"Build","weeks":$weeks,"sets":"base","rir":null,"techniques":false}"""
            val json =
                """{"format":"liftplan/1","name":${t(name)},"notes":${t(notes)},"exercises":[$exercises],""" +
                    """"days":[${List(days) { """{"id":"D$it","name":"Day","blocks":[$lifts]}""" }.joinToString()}],""" +
                    """"block_schedule":{"first_block":[${List(first) { phase }.joinToString()}],""" +
                    """"later_blocks":[${List(later) { phase }.joinToString()}]},""" +
                    """"decisions":[${List(decisions) { t(decision) }.joinToString()}]}"""
            return PlanValidator.validateJson(json).ok
        }
        assertTrue(ok())
        assertTrue(ok(name = 80) && !ok(name = 81))
        assertTrue(ok(notes = 2000) && !ok(notes = 2001))
        assertTrue(ok(id = 40) && !ok(id = 41))
        assertTrue(ok(swaps = 4, swap = 40) && !ok(swaps = 5) && !ok(swaps = 1, swap = 41))
        assertTrue(ok(increment = "50") && !ok(increment = "51") && !ok(increment = "0"))
        assertTrue(ok(days = 7) && !ok(days = 8) && !ok(days = 0))
        assertTrue(ok(blocks = 12) && !ok(blocks = 13))
        assertTrue(ok(sets = 10) && !ok(sets = 11) && !ok(sets = 0))
        assertTrue(ok(reps = "[1, 100]") && !ok(reps = "[1, 101]") && !ok(reps = "[0, 5]") && !ok(reps = "[12, 8]"))
        assertTrue(ok(rest = 10) && ok(rest = 900) && !ok(rest = 9) && !ok(rest = 901))
        assertTrue(ok(restText = 24) && !ok(restText = 25))
        assertTrue(ok(cue = 80) && !ok(cue = 81))
        assertTrue(ok(weeks = 26) && !ok(weeks = 27) && !ok(weeks = 0))
        assertTrue(ok(first = 8, later = 8) && !ok(first = 9) && !ok(later = 9) && !ok(later = 0))
        assertTrue(ok(decisions = 50, decision = 500) && !ok(decisions = 51) && !ok(decisions = 1, decision = 501))
    }

    @Test
    fun everyMessageSaysHowItIsJudgedAndThatNobodyAnswers() {
        val json = PlanValidator.encode(plan)
        val messages =
            PlanRequest.Mode.entries.map { ConversionPrompt.build(template, json, PlanRequest(it, text = "x")) } +
                ConversionPrompt.fixRequest(template, json, listOf(Problem("name", "is missing.")))
        messages.forEach { m ->
            listOf(
                "What to do is at the end",
                "the whole plan is rejected",
                "Nobody will answer questions",
                "not in a canvas, file or link",
                "## Check it once",
                "One pass is enough",
            ).forEach { assertTrue(m.contains(it), it) }
        }
    }
}
