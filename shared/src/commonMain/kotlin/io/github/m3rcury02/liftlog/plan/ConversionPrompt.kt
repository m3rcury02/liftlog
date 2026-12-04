package io.github.m3rcury02.liftlog.plan

/**
 * "Copy conversion prompt" (SPEC 8 screen 6): the bundled prompts/plan-import-prompt.md with
 * the current plan already pasted into its CURRENT PLAN section, so the LLM keeps the ids.
 */
object ConversionPrompt {
    const val CURRENT_HEADING = "## CURRENT PLAN"
    const val CONVERT_HEADING = "## PLAN TO CONVERT"
    const val PLACEHOLDER = "<paste here, or delete this section>"
    const val PLAN_PLACEHOLDER = "<paste the training plan here>"
    const val DESIGN_HEADING = "## NO PLAN YET: DESIGN ONE"
    const val CHANGE_HEADING = "## WHAT TO CHANGE"
    const val ABOUT_HEADING = "## ABOUT THE LIFTER"

    /** Asked of every reply the helper builds, so what the app shows from it is easy to read. */
    private const val PLAIN = "Write `decisions` and `warnings` in short, simple English that someone new to the gym understands."

    /**
     * The plan helper's prompt (DECISIONS P67): the template with the current plan filled in,
     * and its last section replaced by what [r] asks for: a plan to design, a plan to convert,
     * or a change to the current plan.
     */
    fun build(template: String, currentPlanJson: String?, r: PlanRequest): String {
        val filled = fill(template, currentPlanJson)
        val at = filled.indexOf(CONVERT_HEADING)
        if (at < 0) return filled
        val head = filled.substring(0, at)
        val about = r.aboutLines()
        val aboutBlock = if (about.isEmpty()) "" else "\n\n$ABOUT_HEADING\n\n" + about.joinToString("\n") { "- $it" }
        val tail =
            when (r.mode) {
                PlanRequest.Mode.CONVERT -> {
                    val text = r.text.trim().ifEmpty { "(The plan is in the photo or file attached to this message.)" }
                    "$CONVERT_HEADING\n\n$text$aboutBlock\n\n$PLAIN"
                }
                PlanRequest.Mode.DESIGN ->
                    "$DESIGN_HEADING\n\n" +
                        "There is no plan to convert. Design a plan for this lifter, then write it in the format above, " +
                        "following the rules. Use common exercises their equipment allows, safe for their experience, with " +
                        "sets, rep ranges, effort and rest that suit their goal. Keep each workout within their time: the app " +
                        "estimates a workout as all rest timers + 45 s per set + 3 min per `ramp` and 1 min per `light` warm-up. " +
                        "For someone new to training, use simple exercises, effort \"2-3\", no techniques and no " +
                        "`block_schedule`. Put a few short tips for the lifter in `notes`, and your main choices in " +
                        "`decisions`." +
                        aboutBlock + "\n\n$PLAIN"
                PlanRequest.Mode.CHANGE ->
                    "$CHANGE_HEADING\n\n" +
                        "Change the CURRENT PLAN above as the lifter asks below. Keep everything else the same, and keep " +
                        "every id. Return the whole updated plan. Record what you changed in `decisions`.\n\n" +
                        r.text.trim().ifEmpty { "(The lifter will say what to change after this message.)" } +
                        aboutBlock + "\n\n$PLAIN"
            }
        return head + tail + "\n"
    }

    /**
     * What to send back to the AI when its reply didn't pass the checks: every problem, and
     * a request for the whole plan again. At most [max] problems, then a count of the rest.
     */
    fun fixMessage(problems: List<Problem>, max: Int = 40): String =
        buildString {
            append("Restbell couldn’t use your reply. Fix these problems and send the whole corrected plan again, ")
            append("as ONE ```json code block in the liftplan/1 format, following the same rules:\n\n")
            problems.take(max).forEach { append("- $it\n") }
            if (problems.size > max) append("- …and ${problems.size - max} more like these.\n")
        }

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
