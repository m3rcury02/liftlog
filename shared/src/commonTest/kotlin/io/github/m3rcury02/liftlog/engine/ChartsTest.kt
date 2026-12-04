package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.readRepoFile
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartsTest {
    private val plan = Fixture.realPlan()
    private val history = History.fromBackup(BackupCodec.parse(readRepoFile("examples/history-backup.json")).backup!!)

    @Test
    fun niceTicks() {
        assertEquals(listOf(45.0, 50.0, 55.0), Charts.niceTicks(42.0, 58.0, 3))
        assertEquals(listOf(40.0, 60.0, 80.0), Charts.niceTicks(38.0, 86.0, 3))
        assertEquals(listOf(0.0, 2.5, 5.0), Charts.niceTicks(0.0, 6.0, 3))
    }

    @Test
    fun hackSquatChart() {
        val sessions = history.filter { it.exerciseId == "hack-squat" }
        val c = Charts.lift(plan.exercise("hack-squat")!!, 6, 10, sessions)!!
        assertEquals(3, c.points.size)
        assertEquals(0f, c.points.first().x)
        assertEquals(1f, c.points.last().x)
        assertEquals(listOf(50.0, 50.0, 80.0), c.points.map { it.weight })
        // Padded 20% of the range either side.
        assertEquals(44.0, c.weightLo, 1e-9)
        assertEquals(86.0, c.weightHi, 1e-9)
        assertEquals(5.0, c.repsLo) // min(6, 8) - 1
        assertEquals(12.0, c.repsHi) // max(10, 11) + 1
        assertEquals(9, c.points[2].repsMin)
        assertEquals(11, c.points[2].repsMax)
        // 23 days: weekly ticks would be too many at 4, so every 14 days.
        assertEquals(listOf(LocalDate(2026, 9, 29), LocalDate(2026, 10, 13)), c.dateTicks.map { it.second })
    }

    @Test
    fun oneSession() {
        val c = Charts.lift(plan.exercise("rdl")!!, 6, 10, listOf(Fixture.session("rdl", LocalDate(2026, 10, 5), "B", 60.0, 8, 8)))!!
        assertEquals(0.5f, c.points.single().x)
        // One weight: pad by max(increment, 5%, 1 kg) = max(2.5, 3, 1) = 3.
        assertEquals(57.0, c.weightLo, 1e-9)
        assertEquals(63.0, c.weightHi, 1e-9)
    }

    @Test
    fun noSessionsNoChart() {
        assertNull(Charts.lift(plan.exercise("rdl")!!, 6, 10, emptyList()))
    }

    @Test
    fun weeklySetsWithPhaseAdjustedPlan() {
        val program = Program(plan, ProgramSettings(blockStart = LocalDate(2026, 9, 28)))
        val weeks = Charts.weekly(history, program, LocalDate(2026, 11, 18))
        // First logged week 28 Sep; today's week 16 Nov is week 8 → 8 slots, all filled.
        assertEquals(8, weeks.size)
        assertEquals(LocalDate(2026, 9, 28), weeks.first().monday)
        assertTrue(weeks.last().isNow)
        assertEquals(history.sumOf { it.sets.size }, weeks.sumOf { it.sets })
        assertEquals(1, weeks.first().sessions)
        // Re-entry caps 3+ set lifts at 2 → fewer planned sets than the full 65.
        assertTrue(weeks.first().plan < 65, "re-entry plan ${weeks.first().plan}")
        assertEquals(65, weeks.last().plan) // full targets
        // Weeks with nothing logged still show, as zero.
        assertEquals(0, weeks.first { it.monday == LocalDate(2026, 10, 26) }.sets)
    }

    @Test
    fun weeklyAfterAGapShowsTheLatestEight() {
        val program = Program(plan, ProgramSettings())
        val weeks = Charts.weekly(history, program, LocalDate(2027, 3, 3))
        assertEquals(8, weeks.size)
        assertTrue(weeks.all { it.sets == 0 })
        assertTrue(weeks.all { it.plan == 65 })
    }

    @Test
    fun scheduleLine() {
        val program = Program(plan, ProgramSettings(blockStart = LocalDate(2026, 9, 28)))
        val short = { d: LocalDate -> Dates.short(d, LocalDate(2026, 10, 1)) }
        assertEquals("Build from 12 Oct · next easy week: week of 23 Nov.", Notes.scheduleLine(program, LocalDate(2026, 10, 1), short))
        assertEquals("Next easy week: week of 23 Nov.", Notes.scheduleLine(program, LocalDate(2026, 11, 4), short))
        assertNull(Notes.scheduleLine(program, LocalDate(2026, 11, 25), short)) // in the deload
        assertNull(Notes.scheduleLine(Program(plan, ProgramSettings()), LocalDate(2026, 11, 4), short))
    }
}
