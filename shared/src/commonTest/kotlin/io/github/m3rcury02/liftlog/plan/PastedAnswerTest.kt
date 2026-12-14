package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.plan.PastedAnswer.Kind
import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** DECISIONS P72: what went wrong with a paste, in terms the lifter can act on. */
class PastedAnswerTest {
    private val template = readRepoFile("prompts/plan-import-prompt.md")
    private val planJson = readRepoFile("examples/current-plan.liftplan.json")
    private val plan = PlanValidator.validateJson(planJson).plan!!
    private val reply = "Here's your plan:\n\n```json\n$planJson\n```\n\nEnjoy your training!"

    private fun kind(text: String) = PastedAnswer.check(text).kind

    @Test
    fun aGoodAnswerPasses() {
        val r = PastedAnswer.check(reply)
        assertTrue(r.ok)
        assertNull(r.kind)
        assertEquals(plan, r.check.plan)
        assertNull(kind(planJson)) // just the JSON, from the code block's own Copy button
    }

    @Test
    fun nothingCopied() {
        assertEquals(Kind.EMPTY, kind(""))
        assertEquals(Kind.EMPTY, kind("  \n "))
    }

    /** The message for the AI holds the current plan, which is valid: it must not be imported as the answer. */
    @Test
    fun restbellsOwnMessageIsNotTheAnswer() {
        val prompt = ConversionPrompt.build(template, PlanValidator.encode(plan), PlanRequest(PlanRequest.Mode.CHANGE, text = "Fewer days"))
        assertTrue(PlanValidator.validatePasted(prompt).ok) // what would have happened before
        assertEquals(Kind.OWN_MESSAGE, kind(prompt))
        assertEquals(Kind.OWN_MESSAGE, kind(ConversionPrompt.fill(template, null)))
        // The whole chat selected: the lifter's message and the AI's answer.
        assertEquals(Kind.OWN_MESSAGE, kind(prompt + "\n\n" + reply))
        val fix = ConversionPrompt.fixMessage(listOf(Problem("name", "is missing.")), template, planJson)
        assertEquals(Kind.OWN_MESSAGE, kind(fix))
        assertFalse(PastedAnswer.looksLikeAnswer(prompt))
    }

    @Test
    fun aChatLinkIsNotTheAnswer() {
        assertEquals(Kind.LINK, kind("https://chatgpt.com/share/6761a3b2-1f0c-8001-9a2e-5c1d2e3f4a5b"))
        assertEquals(Kind.LINK, kind("Check out this chat: https://g.co/gemini/share/a1b2c3d4e5f6"))
        assertTrue(PastedAnswer.looksLikeAnswer("https://claude.ai/share/abc"))
    }

    @Test
    fun aBackupIsRestoredElsewhere() {
        assertEquals(Kind.BACKUP, kind(readRepoFile("examples/history-backup.json")))
    }

    @Test
    fun noPlanInTheAnswer() {
        assertEquals(Kind.NO_PLAN, kind("Before I write your plan: how many days a week can you train?"))
        assertEquals(Kind.NO_PLAN, kind("Day 1: Squat 3x8, Bench 3x8. Day 2: Deadlift 3x5. Use {your weight} for the first week."))
        assertEquals(Kind.NO_PLAN, kind("Sure! Here's the start of it: {"))
        assertFalse(PastedAnswer.looksLikeAnswer("Call me at 98765 43210"))
    }

    @Test
    fun anAnswerCutOffBeforeTheEnd() {
        val stopped = reply.substring(0, reply.indexOf("\"days\"") + 400)
        assertEquals(Kind.CUT_OFF, kind(stopped))
        // Stopped right after a lift's closing brace, still inside the plan.
        val atBrace = planJson.substring(0, planJson.indexOf("\"rest_after_sec\"", planJson.indexOf("\"days\"")))
        assertEquals(Kind.CUT_OFF, kind("```json\n" + atBrace.substringBeforeLast("}") + "}"))
        assertTrue(PastedAnswer.looksLikeAnswer(stopped))
    }

    @Test
    fun aWholePlanWithMistakesGoesBackToTheAi() {
        val r = PastedAnswer.check(reply.replace("\"rir\": \"1-2\"", "\"rir\": \"1–2\""))
        assertEquals(Kind.MISTAKES, r.kind)
        assertTrue(r.check.errors.any { it.path.endsWith(".rir") })
        // A brace missing in the middle, but the plan ends: a mistake for the AI, not a cut-off.
        val missing = planJson.replaceFirst("}\n", "\n")
        assertEquals(Kind.MISTAKES, kind(missing))
        // The AI finished its message (the code block is closed): a brace missing anywhere is its mistake.
        val inside = planJson.replaceFirst("\"exercise\": \"hack-squat\",", "\"exercise\": \"hack-squat\" }, {")
        assertEquals(Kind.MISTAKES, kind("```json\n${planJson.substringBeforeLast("}")}\n```"))
        assertEquals(Kind.MISTAKES, kind("```json\n$inside\n```"))
        assertTrue(PastedAnswer.looksLikeAnswer(missing))
    }
}
