package io.github.m3rcury02.liftlog.plan

/**
 * What was pasted as the AI's answer, and when it can't be used, why, in terms the lifter can
 * act on (DECISIONS P72). The validator's problems say what's wrong inside a plan; this says
 * what went wrong before that: the wrong text copied, a link, an answer cut off. Nothing in the
 * text is changed or fixed.
 */
object PastedAnswer {
    enum class Kind {
        /** Nothing, or only spaces. */
        EMPTY,

        /** Restbell's own message for the AI, pasted back here instead of into the AI app. */
        OWN_MESSAGE,

        /** A link to the chat (an AI app's Share button) instead of the answer's text. */
        LINK,

        /** A Restbell backup file, which is restored in Settings, not here. */
        BACKUP,

        /** No plan in it: the AI asked a question, or wrote the plan as ordinary text. */
        NO_PLAN,

        /** The plan starts but never ends: copied before the AI finished, or the AI stopped. */
        CUT_OFF,

        /** A whole plan with mistakes: the validator's problems, to send back to the AI. */
        MISTAKES,
    }

    data class Result(val kind: Kind?, val check: PlanCheck) {
        val ok: Boolean get() = kind == null && check.ok
    }

    /** The first line of every message Restbell writes for the AI. */
    const val PROMPT_MARKER = "You convert a training plan into JSON for the Restbell app"

    /** The first words of [ConversionPrompt.fixMessage]. */
    const val FIX_MARKER = "Restbell couldn’t use the plan below"

    private val backup = Regex(""""format"\s*:\s*"liftlog-backup/1"""")
    private val url = Regex("""https?://\S+""")

    /**
     * Checks [pasted] the way the import does (SPEC 3.2, 3.1). A [Kind] other than [Kind.MISTAKES]
     * is decided before the plan is validated: Restbell's own message holds a valid plan (the
     * current one), which must not be taken for the AI's answer.
     */
    fun check(pasted: String): Result {
        before(pasted)?.let { return Result(it, PlanCheck(null, emptyList(), emptyList())) }
        val r = PlanValidator.validatePasted(pasted)
        return Result(if (r.ok) null else Kind.MISTAKES, r)
    }

    /** Why [pasted] isn't an AI's answer with a plan in it, or null when it may be one. */
    fun before(pasted: String): Kind? {
        val text = pasted.trim().trimStart('﻿')
        if (text.isEmpty()) return Kind.EMPTY
        if (isOwnMessage(text)) return Kind.OWN_MESSAGE
        val found = JsonExtractor.extract(text) as? JsonExtractor.Found
        if (found == null) return if (isLink(text)) Kind.LINK else Kind.NO_PLAN
        val json = found.json
        if (isBackup(json)) return Kind.BACKUP
        if (!json.startsWith("{")) return null
        // Prose with a stray brace has none of a plan's words; a plan cut off early hasn't either.
        if (listOf("\"exercises\"", "\"days\"", "liftplan").none { json.contains(it) }) return Kind.NO_PLAN
        if (isCutOff(found)) return Kind.CUT_OFF
        return null
    }

    /**
     * Worth checking without being asked (DECISIONS P72): it may hold a plan, or it's a chat
     * link the lifter should hear about. Ordinary copied text, or Restbell's own message, isn't.
     */
    fun looksLikeAnswer(text: String): Boolean =
        when (before(text)) {
            null, Kind.CUT_OFF, Kind.LINK -> true
            else -> false
        }

    fun isOwnMessage(text: String): Boolean = text.contains(PROMPT_MARKER) || text.contains(FIX_MARKER)

    /** A short text with a link and no braces: what the Share button of an AI app sends. */
    private fun isLink(text: String): Boolean = text.length <= 500 && '{' !in text && url.containsMatchIn(text)

    private fun isBackup(json: String): Boolean = backup.containsMatchIn(json)

    /**
     * The opening brace is never closed. A closed code block means the AI finished its message,
     * so a brace missing there is a mistake for the AI to fix; so is a plan one brace short at
     * its very end. Anything else stopped part-way.
     */
    private fun isCutOff(found: JsonExtractor.Found): Boolean {
        val json = found.json
        if (found.source == JsonExtractor.Source.FENCED_BLOCK || JsonExtractor.matchingBrace(json, 0) >= 0) return false
        val end = json.trimEnd().trimEnd('`').trimEnd()
        return !(openDepth(json) == 1 && (end.endsWith("}") || end.endsWith("]")))
    }

    /** How many braces and brackets are still open at the end of [json], ignoring those in strings. */
    private fun openDepth(json: String): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in json) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> depth--
            }
        }
        return depth
    }
}
