package io.github.m3rcury02.liftlog.plan

/**
 * The messages Restbell writes for an AI app, from the bundled prompts/plan-import-prompt.md
 * (SPEC 8 screen 6, DECISIONS P67, P70, P81, P82). They're made for the free versions of ChatGPT
 * and Gemini: each job sends only the sections it needs, and stays under [FREE_LIMIT] characters
 * unless the plan itself is too long for that.
 */
object ConversionPrompt {
    const val FORMAT_HEADING = "## Format"
    const val RULES_HEADING = "## How to convert"
    const val CONVERT_HEADING = "## PLAN TO CONVERT"
    const val PLAN_PLACEHOLDER = "<paste the training plan here>"
    const val CURRENT_HEADING = "## CURRENT PLAN"
    const val KNOWN_HEADING = "## KNOWN LIFTS"
    const val DESIGN_HEADING = "## NO PLAN YET: DESIGN ONE"
    const val CHANGE_HEADING = "## WHAT TO CHANGE"
    const val ABOUT_HEADING = "## ABOUT THE LIFTER"
    const val DESIGN_RULES_HEADING = "## HOW TO DESIGN IT"

    /** The bundled prompt's first words: how a copy of our own message is told from an answer. */
    const val OPENING = "You write a strength-training plan as JSON for the Restbell app."

    /** The first words of [fixMessage]. */
    const val FIX_OPENING = "Restbell’s check rejected this plan."

    /**
     * Free ChatGPT turns a longer paste into a file, and takes three files a day (OpenAI's release
     * notes and file uploads page, December 2026). Its whole chat, answers included, holds 27,000
     * tokens; free Gemini's holds 32,000.
     */
    const val FREE_LIMIT = 10_000

    private const val KNOWN_WHEN_LONG = 1_500

    /** Asked of every reply, so what the app shows from it is easy to read. */
    private const val PLAIN =
        "Write `notes`, `cue`s, `decisions` and `warnings` in short, simple English that someone new to the gym understands."

    /**
     * For an answer that stopped before the end. It goes into the same chat, which already has the
     * first message, so it can be short.
     */
    const val CUT_OFF_MESSAGE =
        "Your answer was cut off before the end, so Restbell couldn’t read it. Send the whole plan again in one message, " +
            "as ONE ```json code block, with every day and lift written out. Make it shorter: one line per exercise and " +
            "per lift, no indentation, no optional key you don’t need, and short `notes`, `decisions` and `warnings`."

    /** For an answer without a plan: the AI asked a question or wrote prose. Same chat. */
    const val PLAN_NOW_MESSAGE =
        "Write the whole plan now, as ONE ```json code block in the liftplan/1 format from my first message, in the " +
            "chat itself. Don’t ask me anything first: where something is missing, choose sensibly and say so in `warnings`."

    /**
     * "Copy the AI instructions": the convert message with the place for the plan left open, for a
     * lifter who writes the rest in the AI app.
     */
    fun fill(template: String, current: LiftPlan?, others: List<ExerciseDef> = emptyList()): String {
        val at = template.indexOf(CONVERT_HEADING)
        if (at < 0) return template
        return withKnown(template.substring(0, at), template.substring(at), current, others, days = true)
    }

    /**
     * The plan helper's message for what [r] asks: design a plan from the lifter's answers, with
     * rules made from them ([PlanDesign]), convert one, or change the [current] one. Only a change
     * carries the current plan. The others get its lifts' ids, and so do lifts from other plans and
     * past ones ([others]), because history belongs to the id. The lifter's answers go in ABOUT THE
     * LIFTER in every mode.
     */
    fun build(template: String, current: LiftPlan?, r: PlanRequest, others: List<ExerciseDef> = emptyList()): String {
        val at = template.indexOf(CONVERT_HEADING)
        if (at < 0) return template
        val about = PlanDesign.about(r.profile)
        val aboutBlock = if (about.isEmpty()) "" else "\n\n$ABOUT_HEADING\n\n" + about.joinToString("\n") { "- $it" }
        val end = "\n\n$PLAIN\n"
        return when {
            r.mode == PlanRequest.Mode.CONVERT ->
                withKnown(template.substring(0, at), convert(template.substring(at), r, aboutBlock) + end, current, others, days = true)
            r.mode == PlanRequest.Mode.CHANGE && current != null ->
                withKnown(withoutExample(basics(template)) + planBlock(current), change(r, aboutBlock) + end, null, others)
            else -> withKnown(basics(template), design(r, aboutBlock) + end, current, others)
        }
    }

    /** The sections every job needs: what happens to the answer, the format, and the check. */
    private fun basics(template: String): String =
        template.substringBefore(RULES_HEADING).substringBefore(CONVERT_HEADING).trimEnd() + "\n\n"

    /** A change shows the current plan, which is example enough. */
    private fun withoutExample(basics: String): String {
        val start = basics.indexOf("The shape, with made-up values:")
        val end = basics.indexOf("```\n", basics.indexOf("```json", start) + 1)
        if (start < 0 || end < 0) return basics
        return basics.substring(0, start) + "The shape is the CURRENT PLAN’s, below." + basics.substring(end + 3)
    }

    private fun planBlock(plan: LiftPlan): String =
        "$CURRENT_HEADING\n\nIts old `decisions` and `warnings` are left out.\n\n" +
            "```json\n${PlanValidator.encodeCompact(plan.copy(decisions = emptyList(), warnings = emptyList()))}\n```\n\n"

    /**
     * [head] and [task] with the lifts that have an id between them: all of [current]'s, and as many
     * [others] as fit in [FREE_LIMIT]. A message that's too long without them gets [KNOWN_WHEN_LONG]
     * characters of them. One that's left out isn't lost: the review spots a new lift with a known name
     * (SPEC 4).
     */
    private fun withKnown(
        head: String,
        task: String,
        current: LiftPlan?,
        others: List<ExerciseDef>,
        days: Boolean = false,
    ): String {
        fun line(e: ExerciseDef) = "- `${e.id}`: ${e.name} (${e.load.name.lowercase()})\n"
        val inUse = current?.exercises.orEmpty().joinToString("") { line(it) }
        val intro =
            "$KNOWN_HEADING\n\nThe lifter’s history hangs on these ids. For the same exercise, use its `id` and `load` from here, even " +
                "if the name differs a little. Make a new id only for an exercise that has none yet.\n\n"
        val dayIds =
            if (days && current != null) {
                "\nDay ids of the plan they use now, to keep for the same days: " +
                    current.days.joinToString(", ") { "`${it.id}` ${it.name}" } + ".\n"
            } else {
                ""
            }
        val mine = if (inUse.isEmpty()) "" else "In the plan they use now:\n$inUse$dayIds\n"
        val heading = if (inUse.isEmpty()) "" else "From before, or from their other plans:\n"
        val left = FREE_LIMIT - (head.length + intro.length + mine.length + heading.length + 1 + task.length)
        var room = if (left < 0) KNOWN_WHEN_LONG else left
        val more = others.map(::line).takeWhile { l -> (room - l.length >= 0).also { room -= l.length } }.joinToString("")
        val known = mine + if (more.isEmpty()) "" else "$heading$more\n"
        return head + (if (known.isEmpty()) "" else intro + known) + task
    }

    /** [section] is the template's own PLAN TO CONVERT, so its instructions are written once. */
    private fun convert(section: String, r: PlanRequest, aboutBlock: String): String {
        val text = r.text.trim().ifEmpty { "(The plan is in the photo or file attached to this message.)" }
        val use =
            if (aboutBlock.isEmpty()) {
                ""
            } else {
                "\n\nThe plan comes first. Use ABOUT THE LIFTER only to choose between options the plan gives, " +
                    "and add a warning where something in the plan doesn't suit them."
            }
        return section.trimEnd().replace(PLAN_PLACEHOLDER, text) + aboutBlock + use
    }

    private fun design(r: PlanRequest, aboutBlock: String): String {
        val who = if (aboutBlock.isEmpty()) "a typical lifter, because this one gave no answers" else "the lifter in ABOUT THE LIFTER"
        return "$DESIGN_HEADING\n\n" +
            "Design a plan for $who.\n\n" +
            "They must be able to do it exactly as written: in their time, with their equipment, without making any pain or " +
            "health problem worse, and with enough work for their goal. HOW TO DESIGN IT gives the numbers to keep to. Inside " +
            "them, the exercises and how they fit together are yours to choose." +
            (if (aboutBlock.isEmpty()) "" else " Where ABOUT THE LIFTER and HOW TO DESIGN IT disagree, the lifter comes first.") +
            aboutBlock +
            "\n\n$DESIGN_RULES_HEADING\n\n" +
            PlanDesign.rules(r.profile).mapIndexed { i, rule -> "${i + 1}. $rule" }.joinToString("\n")
    }

    private fun change(r: PlanRequest, aboutBlock: String): String =
        "$CHANGE_HEADING\n\n" +
            "Change the CURRENT PLAN above as the lifter asks below, and return the whole updated plan. Whatever they don't " +
            "mention stays exactly as it is: exercises, sets, reps, rest, order, schedule and notes. Every exercise and day " +
            "that stays keeps its id; a different exercise never takes over an old one's id. If their change forces another " +
            "one (a day gets too long, say), make the smallest one that works. Say everything you changed in `decisions`." +
            (if (aboutBlock.isEmpty()) "" else " Keep the plan suited to them (ABOUT THE LIFTER), above all any pain or health.") +
            "\n\n" +
            r.text.trim().ifEmpty { "(The lifter writes what to change in their next message. Wait for it.)" } +
            aboutBlock

    /**
     * What to send back to the AI when its reply didn't pass the checks: the problems, and a
     * request for the whole plan again. It points back to the format, which the chat already has. At
     * most [max] problems, then a count of the rest: an AI that got one wrong usually got the
     * same thing wrong everywhere.
     */
    fun fixMessage(problems: List<Problem>, max: Int = 20): String =
        buildString {
            append("$FIX_OPENING Fix the problems below and send the whole corrected plan again, ")
            append("as ONE ```json code block, one line per exercise and per lift. The same format applies. ")
            append("Change only what the problems need: everything else, ids included, stays exactly as it is.\n\n")
            append("The list may not be complete, so fix the same mistake wherever else it appears. ")
            append("Places are counted from 0: `days[0]` is the first day.\n\n")
            problems.take(max).forEach { append("- $it\n") }
            if (problems.size > max) append("- …and ${problems.size - max} more like these.\n")
        }

    /**
     * The same, for a new chat that hasn't seen the instructions or the plan: an AI app opened with
     * a message starts one. [answer] is the text that failed the checks.
     */
    fun fixRequest(template: String, answer: String, problems: List<Problem>): String {
        val json = (JsonExtractor.extract(answer) as? JsonExtractor.Found)?.json ?: return fixMessage(problems)
        return basics(template) +
            "## THE PLAN TO FIX\n\nAn earlier answer, which Restbell couldn’t use:\n\n```json\n${CompactJson.of(json)}\n```\n\n" +
            "## WHAT TO DO\n\n${fixMessage(problems)}"
    }

    /**
     * Whether [text] has a plan in it, so a copied answer can be picked up by itself. Our own
     * message, copied, isn't an answer even though it carries an example and maybe the current plan.
     */
    fun isAnswer(text: String): Boolean = !isOwnMessage(text) && PLAN_FORMAT.containsMatchIn(text)

    /** Any message Restbell writes for the AI. */
    fun isOwnMessage(text: String): Boolean = listOf(OPENING, FIX_OPENING, CUT_OFF_MESSAGE, PLAN_NOW_MESSAGE).any { it in text }

    private val PLAN_FORMAT = Regex(""""format"\s*:\s*"liftplan/1"""")
}
