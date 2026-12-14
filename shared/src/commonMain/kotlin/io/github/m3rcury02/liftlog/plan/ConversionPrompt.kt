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
    const val RULES_HEADING = "## HOW TO DESIGN IT"

    /** Asked of every reply the helper builds, so what the app shows from it is easy to read. */
    private const val PLAIN =
        "Write `notes`, `cue`s, `decisions` and `warnings` in short, simple English that someone new to the gym understands."

    /**
     * The plan helper's prompt (DECISIONS P67, P70): the template with the current plan filled in,
     * and its last section replaced by what [r] asks for: a plan designed from the lifter's
     * answers, with rules made from them ([PlanDesign]), a plan to convert, or a change to the
     * current plan. The lifter's answers go in ABOUT THE LIFTER in every mode.
     */
    fun build(template: String, currentPlanJson: String?, r: PlanRequest): String {
        val filled = fill(template, currentPlanJson)
        val at = filled.indexOf(CONVERT_HEADING)
        if (at < 0) return filled
        val head = filled.substring(0, at)
        val about = PlanDesign.about(r.profile)
        val aboutBlock = if (about.isEmpty()) "" else "\n\n$ABOUT_HEADING\n\n" + about.joinToString("\n") { "- $it" }
        val tail =
            when (r.mode) {
                PlanRequest.Mode.CONVERT -> {
                    val text = r.text.trim().ifEmpty { "(The plan is in the photo or file attached to this message.)" }
                    val use =
                        if (about.isEmpty()) {
                            ""
                        } else {
                            "\n\nFollow the plan as written. Use ABOUT THE LIFTER only to choose between options the plan gives, " +
                                "and add a warning where something in the plan doesn't suit them."
                        }
                    "$CONVERT_HEADING\n\n$text$aboutBlock$use\n\n$PLAIN"
                }
                PlanRequest.Mode.DESIGN ->
                    "$DESIGN_HEADING\n\n" +
                        "There is no plan to convert. Design a plan made for this lifter from ABOUT THE LIFTER, following " +
                        "HOW TO DESIGN IT, then write it in the format above. The rules above on ids, rest and load still apply; " +
                        "HOW TO DESIGN IT replaces the rules about converting. ABOUT THE LIFTER comes first where they disagree." +
                        aboutBlock +
                        "\n\n$RULES_HEADING\n\n" +
                        PlanDesign.rules(r.profile).mapIndexed { i, rule -> "${i + 1}. $rule" }.joinToString("\n") +
                        "\n\n$PLAIN"
                PlanRequest.Mode.CHANGE ->
                    "$CHANGE_HEADING\n\n" +
                        "Change the CURRENT PLAN above as the lifter asks below. Keep everything else the same, and keep " +
                        "every id. Return the whole updated plan. Record what you changed in `decisions`." +
                        (if (about.isEmpty()) "" else " Keep the plan suited to them (ABOUT THE LIFTER), above all any pain or health.") +
                        "\n\n" +
                        r.text.trim().ifEmpty { "(The lifter will say what to change after this message.)" } +
                        aboutBlock + "\n\n$PLAIN"
            }
        return head + tail + "\n"
    }

    const val FORMAT_HEADING = "## Format"

    /**
     * What to send back to the AI when its reply didn't pass the checks (DECISIONS P72): every
     * problem, the plan as the AI wrote it, and the format and rules it must follow. It stands
     * on its own, because the share sheet opens a new chat in most AI apps, where the AI has
     * never seen the first message. At most [max] problems, then a count of the rest.
     */
    fun fixMessage(problems: List<Problem>, template: String, answer: String, max: Int = 40): String =
        buildString {
            append(PastedAnswer.FIX_MARKER)
            append(". Fix the problems listed under PROBLEMS and send the whole corrected plan again, ")
            append("as ONE ```json code block in the liftplan/1 format described under FORMAT AND RULES. ")
            append("Change only what the problems need: keep everything else, and every id, the same. ")
            append("Write nothing after the code block.\n\n")
            append("## PROBLEMS\n\n")
            problems.take(max).forEach { append("- $it\n") }
            if (problems.size > max) append("- …and ${problems.size - max} more like these.\n")
            append("\n## THE PLAN WITH PROBLEMS\n\n```json\n${answer.trim()}\n```\n")
            formatAndRules(template)?.let { append("\n## FORMAT AND RULES\n\n$it\n") }
        }

    /**
     * For an answer that stopped before the end (DECISIONS P72). It goes into the same chat,
     * which already has the first message, so it can be short.
     */
    const val CUT_OFF_MESSAGE =
        "Your answer was cut off before the end, so Restbell couldn’t read it. Send the whole plan again in one message, " +
            "as ONE ```json code block, with every day and lift written out. To make it shorter, leave out optional keys " +
            "at their default and don’t indent the JSON."

    /** For an answer without a plan: the AI asked a question or wrote prose. Same chat. */
    const val PLAN_NOW_MESSAGE =
        "Please write the whole plan now, as ONE ```json code block in the liftplan/1 format from my first message, " +
            "in the chat itself. Don’t ask me anything first: where something is missing, choose sensibly and say so in " +
            "`warnings`."

    /** The template's format and rules: from "## Format" to the first section the lifter fills in. */
    fun formatAndRules(template: String): String? {
        val start = template.indexOf(FORMAT_HEADING)
        if (start < 0) return null
        val end = listOf(CURRENT_HEADING, CONVERT_HEADING).map { template.indexOf(it, start) }.filter { it > 0 }.minOrNull()
        return (if (end == null) template.substring(start) else template.substring(start, end)).trim()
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
