package io.github.m3rcury02.liftlog.plan

/**
 * JSON with no spaces outside its texts and one line per object: about half the length of indented
 * JSON, which is what free AI apps have room for (DECISIONS P82), and still easy for an AI to follow
 * line by line. Only spaces between values change, never a value.
 */
object CompactJson {
    /** [json] shortened, or as it is when it can't be parsed: then its spaces may be part of the mistake. */
    fun of(json: String): String = if (runCatching { PlanValidator.json.parseToJsonElement(json) }.isSuccess) shorten(json) else json

    private fun shorten(json: String): String =
        buildString {
            var inString = false
            var escaped = false
            for (c in json) {
                if (inString) {
                    append(c)
                    when {
                        escaped -> escaped = false
                        c == '\\' -> escaped = true
                        c == '"' -> inString = false
                    }
                } else if (!c.isWhitespace()) {
                    if (c == '{' && isNotEmpty()) append('\n')
                    if (c == '"') inString = true
                    append(c)
                }
            }
        }
}
