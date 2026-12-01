package io.github.m3rcury02.liftlog.plan

/**
 * Gets the JSON out of a pasted LLM reply (SPEC 3.2, DECISIONS P3). The text is never
 * rewritten: what comes out is a slice of what went in, minus a byte-order mark.
 */
object JsonExtractor {
    enum class Source { FENCED_BLOCK, BRACES }

    sealed interface Result

    data class Found(val json: String, val source: Source) : Result

    data class NotFound(val message: String) : Result

    private val fence =
        Regex("""```[ \t]*json[ \t]*\r?\n(.*?)```""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BOM = Char(0xFEFF)

    fun extract(pasted: String): Result {
        val text = pasted.trimStart(BOM)
        fence.find(text)?.let { return Found(it.groupValues[1].trimStart(BOM).trim(), Source.FENCED_BLOCK) }
        val start = text.indexOf('{')
        if (start < 0) {
            return NotFound(
                "No JSON found. Paste the whole reply, including the ```json block, or just the { … } plan.",
            )
        }
        val end = matchingBrace(text, start)
        // Unclosed: hand everything from the brace to the parser, which reports where it breaks.
        return Found(if (end < 0) text.substring(start).trim() else text.substring(start, end + 1), Source.BRACES)
    }

    /** Index of the `}` closing the `{` at [start], skipping braces inside strings; -1 if none. */
    fun matchingBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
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
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    /**
     * True when curly quotes appear outside JSON strings, i.e. where JSON needs straight quotes.
     * Used only to explain a parse error; nothing is ever replaced.
     */
    fun hasCurlyQuotesOutsideStrings(json: String): Boolean {
        var inString = false
        var escaped = false
        for (c in json) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '“', '”', '‘', '’' -> return true
                }
            }
        }
        return false
    }
}
