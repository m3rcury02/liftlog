package io.github.m3rcury02.liftlog.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    @Test
    fun numbersDropTrailingZeros() {
        assertEquals("50", Format.num(50.0))
        assertEquals("52.5", Format.num(52.5))
        assertEquals("1.25", Format.num(1.25))
        assertEquals("0", Format.num(0.0))
    }

    @Test
    fun roundToStep() {
        assertEquals(45.0, Format.roundTo(50 * 0.9, 2.5))
        assertEquals(22.5, Format.roundTo(23.0, 2.5))
        assertEquals(25.0, Format.roundTo(23.75, 2.5)) // halves round up, like Math.round
    }

    @Test
    fun clock() {
        assertEquals("1:30", Format.clock(90))
        assertEquals("0:05", Format.clock(5))
        assertEquals("0:00", Format.clock(-3))
    }
}

class ParsingAndDatesTest {
    @Test
    fun weights() {
        kotlin.test.assertEquals(52.5, Format.parseWeight("52.5"))
        kotlin.test.assertEquals(52.5, Format.parseWeight(" 52,5 "))
        kotlin.test.assertEquals(0.0, Format.parseWeight("0"))
        kotlin.test.assertEquals(null, Format.parseWeight(""))
        kotlin.test.assertEquals(null, Format.parseWeight("1001"))
        kotlin.test.assertEquals(null, Format.parseWeight("-5"))
        kotlin.test.assertEquals(null, Format.parseWeight("12kg"))
    }

    @Test
    fun dates() {
        val today = kotlinx.datetime.LocalDate(2026, 12, 1)
        kotlin.test.assertEquals("Today", Dates.day(today, today))
        kotlin.test.assertEquals("Yesterday", Dates.day(kotlinx.datetime.LocalDate(2026, 11, 30), today))
        kotlin.test.assertEquals("Mon 16 Nov", Dates.day(kotlinx.datetime.LocalDate(2026, 11, 16), today))
        kotlin.test.assertEquals("29 Sep", Dates.short(kotlinx.datetime.LocalDate(2026, 9, 29), today))
        kotlin.test.assertEquals("3 Jan 2027", Dates.short(kotlinx.datetime.LocalDate(2027, 1, 3), today))
    }
}
