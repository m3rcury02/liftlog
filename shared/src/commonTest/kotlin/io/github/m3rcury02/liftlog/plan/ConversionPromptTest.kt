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
}
