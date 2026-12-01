package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.readRepoFile
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The cases SPEC 6.6 lists, from real use. Written before the engine. */
class SpecCasesTest {
    private val today = LocalDate(2026, 10, 20)
    private val lastWeek = LocalDate(2026, 10, 13)

    @Test
    fun hackSquatTopOfRangeAddsWeight() {
        val ex = Fixture.exercise("hack-squat", Load.TOTAL, 2.5)
        val lift = Fixture.lift(ex, sets = 3, reps = 6..10, rir = "1-2")
        val s = Fixture.suggest(lift, listOf(Fixture.session("hack-squat", lastWeek, "A", 50.0, 11, 10, 10)), today)
        assertIs<Suggestion.AddWeight>(s)
        assertEquals(52.5, s.weightKg)
        assertEquals(listOf(6, 6, 6), s.aim)
    }

    @Test
    fun zeroOnADumbbellLiftIsFirstTimeNotDropToZero() {
        val ex = Fixture.exercise("lateral-raise", Load.PER_DUMBBELL, 2.5)
        val lift = Fixture.lift(ex, sets = 3, reps = 12..20, rir = "0-1")
        val s = Fixture.suggest(lift, listOf(Fixture.session("lateral-raise", lastWeek, "A", 0.0, 7, 8, 8)), today)
        assertIs<Suggestion.FirstTime>(s)
    }

    @Test
    fun legCurlWithRirLoggedHoldsAndAims() {
        val ex = Fixture.exercise("seated-leg-curl", Load.TOTAL, 5.0)
        val lift = Fixture.lift(ex, sets = 3, reps = 10..15, rir = "2")
        val last = Fixture.session("seated-leg-curl", lastWeek, "A", 25.0, 20, 14, 11, rir = listOf(1, 0, 1))
        val s = Fixture.suggest(lift, listOf(last), today)
        assertIs<Suggestion.SameWeight>(s)
        assertEquals(25.0, s.weightKg)
        assertEquals(listOf(15, 15, 12), s.aim)
    }

    @Test
    fun assistedPullUpAtTheTopGetsLessAssistance() {
        val ex = Fixture.exercise("assisted-pull-up", Load.ASSISTED, 5.0)
        val lift = Fixture.lift(ex, sets = 3, reps = 6..10, rir = "1-2")
        val s =
            Fixture.suggest(
                lift,
                listOf(Fixture.session("assisted-pull-up", lastWeek, "C", 30.0, 10, 10, 10)),
                today,
            )
        assertIs<Suggestion.AddWeight>(s)
        assertEquals(25.0, s.weightKg)
    }

    @Test
    fun supersetOrderAlternatesThenMovesOn() {
        val plan = Fixture.realPlan()
        val dayA = plan.day("A")!!
        val program = Program(plan, ProgramSettings())
        val sessions = mutableListOf<SessionLog>()
        val order = mutableListOf<String>()
        var t = 1L
        repeat(7) {
            val step = Order.nextStep(dayA, program, today, sessions)!!
            order += Order.labelOf(dayA, step.exerciseId)
            sessions.logSet(step.exerciseId, today, "A", t++)
        }
        assertEquals(listOf("1a", "1b", "1a", "1b", "1a", "1b", "2a"), order)
    }

    @Test
    fun blockPhasesByDate() {
        val plan = Fixture.realPlan()
        val program = Program(plan, ProgramSettings(blockStart = LocalDate(2026, 9, 28)))

        fun at(y: Int, m: Int, d: Int) = program.phaseAt(LocalDate(y, m, d))!!
        assertEquals(Triple(1, 1, "Re-entry"), at(2026, 10, 1).let { Triple(it.block, it.week, it.phase.name) })
        assertEquals(Triple(1, 3, "Build"), at(2026, 10, 15).let { Triple(it.block, it.week, it.phase.name) })
        assertEquals(Triple(1, 6, "Full targets"), at(2026, 11, 4).let { Triple(it.block, it.week, it.phase.name) })
        assertEquals(Triple(1, 9, "Deload"), at(2026, 11, 25).let { Triple(it.block, it.week, it.phase.name) })
        assertEquals(Triple(2, 1, "Full targets"), at(2026, 12, 2).let { Triple(it.block, it.week, it.phase.name) })
    }

    @Test
    fun realHistoryBecomesEngineHistory() {
        val backup = BackupCodec.parse(readRepoFile("examples/history-backup.json")).backup!!
        val history = History.fromBackup(backup)
        assertEquals(53, history.size)
        assertEquals(142, history.sumOf { it.sets.size })
        assertEquals(24, history.map { it.exerciseId }.toSet().size)
        assertEquals(9, history.map { it.date to it.dayId }.toSet().size) // sessions
    }
}
