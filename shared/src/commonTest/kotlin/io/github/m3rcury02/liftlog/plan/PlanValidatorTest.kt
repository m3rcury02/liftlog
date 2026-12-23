package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanValidatorTest {
    private fun check(json: String) = PlanValidator.validateJson(json)

    private fun errorsOf(edit: (MutableMap<String, Any?>) -> Unit): List<Problem> {
        val r = check(JsonEdit.edit(Plans.minimal, edit))
        assertNull(r.plan, "expected the plan to be rejected")
        return r.errors
    }

    private fun assertError(path: String, contains: String, edit: (MutableMap<String, Any?>) -> Unit) {
        val errs = errorsOf(edit)
        assertTrue(
            errs.any { it.path == path && it.message.contains(contains, ignoreCase = true) },
            "expected \"$contains\" at $path, got: $errs",
        )
    }

    // ---- The real plan ----

    @Test
    fun realPlanIsValidWithNoWarnings() {
        val r = check(readRepoFile("examples/current-plan.liftplan.json"))
        assertTrue(r.ok, r.errors.toString())
        assertEquals(emptyList(), r.warnings)
        val plan = r.plan!!
        assertEquals(25, plan.exercises.size)
        assertEquals(listOf("A", "B", "C"), plan.days.map { it.id })
        assertEquals(Load.ASSISTED, plan.exercise("assisted-pull-up")!!.load)
        assertEquals(false, plan.blockSchedule!!.firstBlock[0].holdLoad) // omitted → false (DECISIONS P1)
        assertNull(plan.blockSchedule!!.laterBlocks[0].rir)
    }

    @Test
    fun realPlanSummary() {
        val s = PlanSummary.of(check(readRepoFile("examples/current-plan.liftplan.json")).plan!!)
        assertEquals(listOf(22, 20, 23), s.days.map { it.sets })
        assertEquals(65, s.setsPerWeek)
        assertEquals(25, s.weeklySetsPerExercise.size)
        assertEquals(3, s.weeklySetsPerExercise.first { it.first.id == "hack-squat" }.second)
        assertEquals(5, s.decisions.size)
        // Day A: rests 1545 s + 45 s × 22 sets + 3 min ramp + 2 × 1 min light = 2835 s ≈ 47 min.
        assertEquals(47, s.days[0].estimatedMinutes)
    }

    @Test
    fun minimalPlanIsValid() {
        val r = check(Plans.minimal)
        assertTrue(r.ok, r.errors.toString())
    }

    @Test
    fun exportRoundTrips() {
        val plan = check(readRepoFile("examples/current-plan.liftplan.json")).plan!!
        val again = check(PlanValidator.encode(plan))
        assertTrue(again.ok, again.errors.toString())
        assertEquals(plan, again.plan)
    }

    // ---- Parsing and extraction (SPEC 3.2) ----

    @Test
    fun invalidJson() {
        val r = check("""{ "format": "liftplan/1", "name": "x", }""")
        assertNull(r.plan)
        assertTrue(r.errors.single().message.startsWith("Not valid JSON"), r.errors.toString())
    }

    @Test
    fun replyWithChatterAroundTheCodeBlock() {
        val reply =
            "Here's your plan converted:\n\n```json\n${Plans.minimal}\n```\n\n" +
                "Let me know if you want changes! {not json}"
        assertTrue(PlanValidator.validatePasted(reply).ok)
    }

    @Test
    fun replyWithoutCodeBlockUsesTheBraces() {
        val reply = "Sure, here it is: ${Plans.minimal} Hope it helps."
        assertTrue(PlanValidator.validatePasted(reply).ok)
    }

    @Test
    fun byteOrderMarkIsStripped() {
        val bom = Char(0xFEFF)
        assertTrue(PlanValidator.validatePasted("$bom" + Plans.minimal).ok)
        assertTrue(PlanValidator.validatePasted("```json\n$bom${Plans.minimal}\n```").ok)
    }

    @Test
    fun curlyQuotesAsJsonQuotesAreReportedNotFixed() {
        val curly = Plans.minimal.replace("\"name\": \"Test plan\"", "“name”: “Test plan”")
        val r = PlanValidator.validatePasted(curly)
        assertNull(r.plan)
        assertTrue(r.errors.single().message.contains("curly quotes"), r.errors.toString())
    }

    @Test
    fun curlyQuotesInsideStringsAreFine() {
        val r = check(Plans.minimal.replace("\"Test plan\"", "\"Coach’s “best” plan\""))
        assertTrue(r.ok, r.errors.toString())
        assertEquals("Coach’s “best” plan", r.plan!!.name)
    }

    @Test
    fun nothingToFind() {
        val r = PlanValidator.validatePasted("I couldn't convert that plan, sorry.")
        assertTrue(r.errors.single().message.startsWith("No JSON found"))
    }

    // ---- SPEC 3.1 rules ----

    @Test
    fun formatMustBeExact() = assertError("format", "liftplan/1") { it["format"] = "liftplan/2" }

    @Test
    fun formatIsRequired() = assertError("format", "missing") { it.remove("format") }

    @Test
    fun nameIsRequired() = assertError("name", "missing") { it.remove("name") }

    @Test
    fun nameAtMost80() = assertError("name", "at most 80") { it["name"] = "x".repeat(81) }

    @Test
    fun notesAtMost2000() = assertError("notes", "at most 2000") { it["notes"] = "x".repeat(2001) }

    @Test
    fun unknownKeyAtTheTop() = assertError("author", "unknown key") { it["author"] = "Coach" }

    /** A key that exists, one level off: ChatGPT put a form tip on the exercise (DECISIONS P83). */
    @Test
    fun aKeyInTheWrongPlaceSaysWhereItBelongs() {
        assertError("exercises[0].cue", "belongs on the lift in \"days\"") { it.list("exercises")[0].o()["cue"] = "Slow down" }
        assertError("days[0].blocks[0].lifts[0].increment_kg", "belongs on the exercise") { it.lift(0, 0, 0)["increment_kg"] = 5 }
    }

    @Test
    fun unknownKeyInALiftSuggestsTheRightOne() =
        assertError("days[0].blocks[0].lifts[0].rest_after_secs", "did you mean \"rest_after_sec\"") {
            val l = it.lift(0, 0, 0)
            l["rest_after_secs"] = l.remove("rest_after_sec")
        }

    @Test
    fun unknownKeyInAPhase() =
        assertError("block_schedule.first_block[0].deload", "unknown key") {
            it.obj("block_schedule").list("first_block")[0].o()["deload"] = true
        }

    @Test
    fun badLoadEnum() =
        assertError("exercises[0].load", "one of: total, per_dumbbell, bodyweight_plus, assisted") {
            it.list("exercises")[0].o()["load"] = "dumbbell"
        }

    @Test
    fun badWarmupEnum() =
        assertError("days[0].blocks[0].lifts[0].warmup", "one of") {
            it.lift(0, 0, 0)["warmup"] =
                "full"
        }

    @Test
    fun badTechniqueEnum() =
        assertError("days[0].blocks[0].lifts[0].technique", "one of") {
            it.lift(0, 0, 0)["technique"] =
                "rest-pause"
        }

    @Test
    fun badSetsRule() =
        assertError("block_schedule.later_blocks[0].sets", "one of") {
            it.obj("block_schedule").list("later_blocks")[0].o()["sets"] = "double"
        }

    @Test
    fun missingExercise() =
        assertError("days[0].blocks[1].lifts[0].exercise", "isn't defined") {
            it.lift(0, 1, 0)["exercise"] = "leg-curls"
        }

    @Test
    fun duplicateExerciseId() =
        assertError("exercises[2].id", "used twice") {
            it.list("exercises")[2].o()["id"] = "hack-squat"
        }

    @Test
    fun duplicateDayId() = assertError("days[1].id", "used twice") { it.list("days")[1].o()["id"] = "A" }

    @Test
    fun malformedExerciseId() =
        assertError("exercises[0].id", "lowercase") {
            it.list("exercises")[0].o()["id"] = "Hack Squat"
            it.lift(0, 0, 0)["exercise"] = "Hack Squat"
            it.lift(1, 0, 0)["exercise"] = "Hack Squat"
        }

    @Test
    fun exerciseIdAtMost40() =
        assertError("exercises[0].id", "at most 40") {
            it.list("exercises")[0].o()["id"] =
                "a".repeat(41)
        }

    @Test
    fun dayIdAtMost8() = assertError("days[0].id", "at most 8") { it.list("days")[0].o()["id"] = "Monday-A1" }

    @Test
    fun exerciseUsedTwiceInOneDay() =
        assertError("days[0].blocks[1].lifts[0].exercise", "already on this day") {
            it.lift(0, 1, 0)["exercise"] = "hack-squat"
        }

    @Test
    fun repsMinMoreThanMax() =
        assertError("days[0].blocks[0].lifts[0].reps", "minimum (12) is more than the maximum (8)") {
            it.lift(0, 0, 0)["reps"] = mutableListOf<Any?>(12, 8)
        }

    @Test
    fun repsMustBeAPair() =
        assertError("days[0].blocks[0].lifts[0].reps", "[min, max]") {
            it.lift(0, 0, 0)["reps"] = mutableListOf<Any?>(8)
        }

    @Test
    fun repsInRange() =
        assertError("days[0].blocks[0].lifts[0].reps", "1 to 100") {
            it.lift(0, 0, 0)["reps"] = mutableListOf<Any?>(0, 8)
        }

    @Test
    fun setsInRange() = assertError("days[0].blocks[0].lifts[0].sets", "from 1 to 10") { it.lift(0, 0, 0)["sets"] = 11 }

    @Test
    fun setsMustBeWhole() =
        assertError("days[0].blocks[0].lifts[0].sets", "whole number") {
            it.lift(0, 0, 0)["sets"] =
                3.5
        }

    @Test
    fun setsAsTextIsAnError() =
        assertError("days[0].blocks[0].lifts[0].sets", "whole number") {
            it.lift(0, 0, 0)["sets"] =
                "3"
        }

    @Test
    fun restInRange() =
        assertError("days[0].blocks[0].lifts[0].rest_after_sec", "from 10 to 900") {
            it.lift(0, 0, 0)["rest_after_sec"] = 5
        }

    @Test
    fun restTextAtMost24() =
        assertError("days[0].blocks[0].lifts[0].rest_text", "at most 24") {
            it.lift(0, 0, 0)["rest_text"] = "rest about two to three minutes"
        }

    @Test
    fun cueAtMost80() =
        assertError("days[0].blocks[0].lifts[0].cue", "at most 80") {
            it.lift(0, 0, 0)["cue"] =
                "x".repeat(81)
        }

    @Test
    fun rirWithEnDashIsNotFixed() =
        assertError("days[0].blocks[0].lifts[0].rir", "plain hyphen") {
            it.lift(0, 0, 0)["rir"] =
                "1–2"
        }

    @Test
    fun rirOrder() =
        assertError("days[0].blocks[0].lifts[0].rir", "can't be bigger") {
            it.lift(0, 0, 0)["rir"] = "3-1"
        }

    @Test
    fun rirRange() = assertError("days[0].blocks[0].lifts[0].rir", "0 to 9") { it.lift(0, 0, 0)["rir"] = "10" }

    @Test
    fun rirIsRequired() = assertError("days[0].blocks[0].lifts[0].rir", "missing") { it.lift(0, 0, 0).remove("rir") }

    @Test
    fun incrementMustBePositive() =
        assertError("exercises[0].increment_kg", "more than 0") {
            it.list("exercises")[0].o()["increment_kg"] = 0
        }

    @Test
    fun barAtMost50() =
        assertError("exercises[0].bar_kg", "from 0 to 50") {
            it.list("exercises")[0].o()["bar_kg"] = 60
        }

    @Test
    fun atMostFourSwaps() =
        assertError("exercises[0].swaps", "0 to 4 items") {
            it.list("exercises")[0].o()["swaps"] = mutableListOf<Any?>("a", "b", "c", "d", "e")
        }

    @Test
    fun atMostSevenDays() =
        assertError("days", "1 to 7 items") {
            val days = it.list("days")
            repeat(6) { i -> days += JsonEdit.toMutable(JsonEdit.toJson(days[1])).o().also { d -> d["id"] = "D$i" } }
        }

    @Test
    fun atMostFourLiftsPerBlock() =
        assertError("days[0].blocks[0].lifts", "1 to 4 items") {
            val lifts = it.list("days")[0].o().list("blocks")[0].o().list("lifts")
            repeat(3) { lifts += lifts[0] }
        }

    @Test
    fun noEmptyDays() =
        assertError("days[0].blocks", "1 to 12 items") {
            it.list("days")[0].o()["blocks"] =
                mutableListOf<Any?>()
        }

    @Test
    fun phaseNeedsTechniques() =
        assertError("block_schedule.first_block[0].techniques", "missing") {
            it.obj("block_schedule").list("first_block")[0].o().remove("techniques")
        }

    @Test
    fun laterBlocksCantBeEmpty() =
        assertError("block_schedule.later_blocks", "1 to 8 items") {
            it.obj("block_schedule")["later_blocks"] = mutableListOf<Any?>()
        }

    @Test
    fun phaseWeeksInRange() =
        assertError("block_schedule.first_block[0].weeks", "from 1 to 26") {
            it.obj("block_schedule").list("first_block")[0].o()["weeks"] = 0
        }

    @Test
    fun emptyFirstBlockIsAllowed() {
        val r = check(JsonEdit.edit(Plans.minimal) { it.obj("block_schedule")["first_block"] = mutableListOf<Any?>() })
        assertTrue(r.ok, r.errors.toString())
    }

    @Test
    fun scheduleIsOptional() {
        val r = check(JsonEdit.edit(Plans.minimal) { it.remove("block_schedule") })
        assertTrue(r.ok, r.errors.toString())
        assertNull(r.plan!!.blockSchedule)
    }

    @Test
    fun nullOnlyWherePermitted() =
        assertError("days[0].blocks[0].lifts[0].cue", "text") {
            it.lift(0, 0, 0)["cue"] =
                null
        }

    @Test
    fun everyProblemIsReportedAtOnce() {
        val errs =
            errorsOf {
                it["format"] = "liftplan"
                it.list("exercises")[0].o()["load"] = "kg"
                it.lift(0, 0, 0)["sets"] = 0
                it.lift(0, 1, 0)["exercise"] = "nope"
                it["extra"] = 1
            }
        val paths = errs.map { it.path }.toSet()
        assertTrue(
            paths.containsAll(
                listOf(
                    "format",
                    "exercises[0].load",
                    "days[0].blocks[0].lifts[0].sets",
                    "days[0].blocks[1].lifts[0].exercise",
                    "extra",
                ),
            ),
            errs.toString(),
        )
    }

    // ---- Warnings: allowed, but shown ----

    @Test
    fun unusedExerciseWarns() {
        val r =
            check(
                JsonEdit.edit(Plans.minimal) {
                    it.list("exercises") +=
                        mutableMapOf<String, Any?>(
                            "id" to "calf-raise",
                            "name" to "Calf raise",
                            "load" to "total",
                            "increment_kg" to 5,
                        )
                },
            )
        assertTrue(r.ok)
        assertEquals("exercises[3]", r.warnings.single().path)
    }

    @Test
    fun longDayWarns() {
        val r =
            check(
                JsonEdit.edit(Plans.minimal) {
                    it.lift(1, 0, 0)["sets"] = 10
                    it.lift(1, 0, 0)["rest_after_sec"] = 600
                },
            )
        assertTrue(r.ok)
        assertTrue(r.warnings.any { it.path == "days[1]" && it.message.contains("over 75") }, r.warnings.toString())
    }

    @Test
    fun moreThan30SetsWarns() {
        val r =
            check(
                JsonEdit.edit(Plans.minimal) {
                    it.list("exercises") +=
                        mutableMapOf<String, Any?>(
                            "id" to "calf-raise",
                            "name" to "Calf raise",
                            "load" to "total",
                            "increment_kg" to 5,
                        )
                    it.list("days")[0].o().list("blocks")[1].o().list("lifts") +=
                        mutableMapOf<String, Any?>(
                            "exercise" to "calf-raise",
                            "sets" to 10,
                            "reps" to mutableListOf<Any?>(10, 15),
                            "rir" to "1",
                            "rest_after_sec" to 10,
                        )
                    for (b in 0..1) {
                        for (l in it.list("days")[0].o().list("blocks")[b].o().list("lifts")) {
                            l.o()["sets"] = 10
                            l.o()["rest_after_sec"] = 10
                        }
                    }
                },
            )
        assertTrue(r.ok)
        assertTrue(
            r.warnings.any {
                it.path == "days[0]" && it.message.contains("more than 30")
            },
            r.warnings.toString(),
        )
    }

    @Test
    fun supersetRestOver180Warns() {
        val r = check(JsonEdit.edit(Plans.minimal) { it.lift(0, 0, 1)["rest_after_sec"] = 240 })
        assertTrue(r.ok)
        assertEquals("days[0].blocks[0].lifts[1].rest_after_sec", r.warnings.single().path)
    }

    @Test
    fun straightSetsMayRestLong() {
        val r = check(JsonEdit.edit(Plans.minimal) { it.lift(1, 0, 0)["rest_after_sec"] = 240 })
        assertTrue(r.ok)
        assertEquals(emptyList(), r.warnings)
    }

    @Test
    fun rirParsing() {
        assertEquals(Rir(1, 2), Rir.parse("1-2"))
        assertEquals(Rir(2, 2), Rir.parse("2"))
        assertNull(Rir.parse("1–2"))
        assertNull(Rir.parse("2-1"))
        assertEquals("1–2", Rir(1, 2).display)
        assertNotNull(Rir.parse("0"))
    }

    @Test
    fun setsRules() {
        assertEquals(listOf(1, 2, 2, 2, 2), (1..5).map { SetsRule.CAP2.apply(it) })
        assertEquals(listOf(1, 1, 2, 2, 3), (1..5).map { SetsRule.HALF.apply(it) })
        assertEquals(4, SetsRule.BASE.apply(4))
    }
}
