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
    const val KNOWN_HEADING = "## KNOWN LIFTS"

    /** The bundled prompt's first words: how a copy of our own message is told from an answer. */
    const val OPENING = "You convert a training plan into JSON for the Restbell app."

    /** Asked of every reply the helper builds, so what the app shows from it is easy to read. */
    private const val PLAIN =
        "Write `notes`, `cue`s, `decisions` and `warnings` in short, simple English that someone new to the gym understands."

    /**
     * The plan helper's prompt (DECISIONS P67, P70): the template with the current plan filled in,
     * and its last section replaced by what [r] asks for: a plan designed from the lifter's
     * answers, with rules made from them ([PlanDesign]), a plan to convert, or a change to the
     * current plan. The lifter's answers go in ABOUT THE LIFTER in every mode. For [known], see
     * [fill].
     */
    fun build(template: String, currentPlanJson: String?, r: PlanRequest, known: List<ExerciseDef> = emptyList()): String {
        val filled = fill(template, currentPlanJson, known)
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

    /**
     * The same, for a new chat that hasn't seen the instructions or the plan: an AI app opened with
     * a message starts one. [answer] is the text that failed the checks.
     */
    fun fixRequest(template: String, answer: String, problems: List<Problem>): String {
        val rules = template.substringBefore(CURRENT_HEADING).trimEnd()
        val json = (JsonExtractor.extract(answer) as? JsonExtractor.Found)?.json ?: return fixMessage(problems)
        return "$rules\n\n## THE PLAN TO FIX\n\nAn earlier answer, which Restbell couldn’t use:\n\n```json\n$json\n```\n\n" +
            "## WHAT TO DO\n\nKeep the plan as it is, ids too, except for the parts below.\n\n${fixMessage(problems)}"
    }

    /**
     * Whether [text] has a plan in it, so a copied answer can be picked up by itself. Our own
     * message, copied, isn't an answer even though it can carry the current plan.
     */
    fun isAnswer(text: String): Boolean = OPENING !in text && PLAN_FORMAT.containsMatchIn(text)

    private val PLAN_FORMAT = Regex(""""format"\s*:\s*"liftplan/1"""")

    /**
     * With no current plan, the CURRENT PLAN section is removed, as its own text says to. [known]
     * are the lifts outside the current plan (past ones, and those of the lifter's other plans):
     * listed so the AI reuses their ids, because history belongs to the id.
     */
    fun fill(template: String, currentPlanJson: String?, known: List<ExerciseDef> = emptyList()): String {
        val start = template.indexOf(CURRENT_HEADING)
        val convert = template.indexOf(CONVERT_HEADING)
        if (start < 0 || convert < 0 || convert < start) return template
        if (known.isNotEmpty()) {
            val list = known.joinToString("\n") { "- `${it.id}`: ${it.name} (${it.load.name.lowercase()})" }
            val section = "$KNOWN_HEADING\n\nNot in the current plan, but the app has history for them.\n\n$list\n\n"
            return fill(template.substring(0, convert) + section + template.substring(convert), currentPlanJson, KNOWN_HEADING)
        }
        return fill(template, currentPlanJson, CONVERT_HEADING)
    }

    /** Fill in or remove the CURRENT PLAN section, which ends at the heading [until]. */
    private fun fill(template: String, currentPlanJson: String?, until: String): String {
        val start = template.indexOf(CURRENT_HEADING)
        val end = template.indexOf(until, start)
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
