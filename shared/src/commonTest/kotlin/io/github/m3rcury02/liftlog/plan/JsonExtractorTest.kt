package io.github.m3rcury02.liftlog.plan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JsonExtractorTest {
    private fun found(s: String) = assertIs<JsonExtractor.Found>(JsonExtractor.extract(s))

    @Test
    fun firstJsonFenceWins() {
        val r = found("intro\n```json\n{\"a\":1}\n```\nmore\n```json\n{\"b\":2}\n```")
        assertEquals("{\"a\":1}", r.json)
        assertEquals(JsonExtractor.Source.FENCED_BLOCK, r.source)
    }

    @Test
    fun fenceLabelIgnoresCase() {
        assertEquals("{}", found("```JSON\n{}\n```").json)
    }

    @Test
    fun unlabelledFenceFallsBackToBraces() {
        val r = found("```\n{\"a\":1}\n```")
        assertEquals("{\"a\":1}", r.json)
        assertEquals(JsonExtractor.Source.BRACES, r.source)
    }

    @Test
    fun bracesInsideStringsDontCount() {
        assertEquals(
            """{"cue":"use {this} \"}\" grip","x":{"y":1}}""",
            found("""See: {"cue":"use {this} \"}\" grip","x":{"y":1}} done""").json,
        )
    }

    @Test
    fun unclosedObjectGoesToTheParser() {
        assertEquals("{\"a\": [1, 2", found("text {\"a\": [1, 2").json)
    }

    @Test
    fun noBraces() {
        assertIs<JsonExtractor.NotFound>(JsonExtractor.extract("no plan here"))
    }

    @Test
    fun curlyQuoteDetection() {
        assertTrue(JsonExtractor.hasCurlyQuotesOutsideStrings("{“a”: 1}"))
        assertFalse(JsonExtractor.hasCurlyQuotesOutsideStrings("{\"a\": \"it’s “fine”\"}"))
    }
}
