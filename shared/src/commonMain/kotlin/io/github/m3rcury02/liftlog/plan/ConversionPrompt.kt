package io.github.m3rcury02.liftlog.plan

/**
 * "Copy conversion prompt" (SPEC 8 screen 6): the bundled prompts/plan-import-prompt.md with
 * the current plan already pasted into its CURRENT PLAN section, so the LLM keeps the ids.
 */
object ConversionPrompt {
    const val CURRENT_HEADING = "## CURRENT PLAN"
    const val CONVERT_HEADING = "## PLAN TO CONVERT"
    const val PLACEHOLDER = "<paste here, or delete this section>"

    /** With no current plan, the CURRENT PLAN section is removed, as its own text says to. */
    fun fill(template: String, currentPlanJson: String?): String {
        val start = template.indexOf(CURRENT_HEADING)
        val end = template.indexOf(CONVERT_HEADING)
        if (start < 0 || end < 0 || end < start) return template
        if (currentPlanJson == null) return template.substring(0, start) + template.substring(end)
        val section = template.substring(start, end)
        val filled =
            if (section.contains(PLACEHOLDER)) {
                section.replace(PLACEHOLDER, "```json\n${currentPlanJson.trim()}\n```")
            } else {
                section.trimEnd() + "\n\n```json\n${currentPlanJson.trim()}\n```\n\n"
            }
        return template.substring(0, start) + filled + template.substring(end)
    }
}
