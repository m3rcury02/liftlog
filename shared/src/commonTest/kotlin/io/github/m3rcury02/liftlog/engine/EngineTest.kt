package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.engine.Fixture.exercise
import io.github.m3rcury02.liftlog.engine.Fixture.lift
import io.github.m3rcury02.liftlog.engine.Fixture.session
import io.github.m3rcury02.liftlog.engine.Fixture.suggest
import io.github.m3rcury02.liftlog.plan.BlockSchedule
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.PlanDay
import io.github.m3rcury02.liftlog.plan.Rir
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import io.github.m3rcury02.liftlog.readRepoFile
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Edge cases found while porting the prototype's engine. */
class EngineTest {
    private val start = LocalDate(2026, 9, 28)
    private val today = LocalDate(2026, 11, 18) // block 1, week 8, Full targets
    private val real = Fixture.realPlan()
    private val schedule = real.blockSchedule!!
    private val realProgram = Program(real, ProgramSettings(blockStart = start))

    private val squat = exercise("hack-squat", Load.TOTAL, 2.5)
    private val squatLift = lift(squat, sets = 3, reps = 6..10, rir = "1-2")

    // ---------- Progression ----------

    @Test
    fun wellUnderTheRangeIsTooHeavy() {
        val s = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 3, 4, 4)), today)
        assertIs<Suggestion.TooHeavy>(s)
        assertEquals(45.0, s.weightKg) // min(roundTo(45, 2.5), 47.5)
        assertEquals(listOf(6, 6, 6), s.aim)
    }

    @Test
    fun tooHeavyOnALightWeightDropsOneIncrement() {
        val s = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 5.0, 2, 2, 2)), today)
        assertEquals(2.5, (s as Suggestion.TooHeavy).weightKg) // roundTo(4.5) = 5 isn't lighter
    }

    @Test
    fun tooHeavyAssistedAddsAssistance() {
        val l = lift(exercise("assisted-pull-up", Load.ASSISTED, 5.0), sets = 3, reps = 6..10, rir = "1-2")
        val s = suggest(l, listOf(session("assisted-pull-up", today.minusDays(7), "A", 20.0, 2, 2, 2)), today)
        assertEquals(25.0, (s as Suggestion.TooHeavy).weightKg)
    }

    @Test
    fun aRepOrTwoUnderStaysAndAddsReps() {
        val s = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 5, 6, 6)), today)
        assertIs<Suggestion.SameWeight>(s)
        assertEquals(listOf(6, 7, 7), s.aim)
    }

    @Test
    fun repsInReserveAboveTargetCountAsReps() {
        val l = lift(squat, sets = 3, reps = 8..12, rir = "1-2")
        val s =
            suggest(
                l,
                listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 12, 11, 10, rir = listOf(2, 3, 4))),
                today,
            )
        assertIs<Suggestion.AddWeight>(s) // effective 12, 12, 12
        assertTrue(s.hadRepsToSpare) // RIR 4 ≥ 2 + 2
    }

    @Test
    fun aLighterBackOffSetDoesNotEarnMoreWeight() {
        // DECISIONS D1: set 1 is the working weight; a set done lighter doesn't count toward the top.
        val last =
            SessionLog(
                "hack-squat",
                today.minusDays(7),
                "A",
                listOf(LoggedSet(50.0, 10, null), LoggedSet(50.0, 10, null), LoggedSet(45.0, 10, null)),
                1,
            )
        val s = suggest(squatLift, listOf(last), today)
        assertIs<Suggestion.SameWeight>(s)
        assertEquals(50.0, s.weightKg)
    }

    @Test
    fun fewerSetsThanPrescribedHoldsAndAimsTheMinimumForMissingSets() {
        val s = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 10, 10)), today)
        assertIs<Suggestion.SameWeight>(s)
        assertEquals(listOf(10, 10, 6), s.aim)
    }

    @Test
    fun todaysSetsDontChangeTheSuggestionButAreReported() {
        val history =
            listOf(
                session("hack-squat", today.minusDays(7), "A", 50.0, 10, 10, 10),
                session("hack-squat", today, "A", 52.5, 6),
            )
        val s = suggest(squatLift, history, today)
        assertIs<Suggestion.AddWeight>(s)
        assertEquals(1, s.today!!.sets.size)
    }

    @Test
    fun deloadSessionsAreSkippedButFullSessionsInADeloadWeekCount() {
        val settings = ProgramSettings(blockStart = start)
        val program = Program(Fixture.planOf(squatLift, schedule = schedule), settings)
        val deloadWeek = LocalDate(2026, 11, 25) // week 9
        val after = LocalDate(2026, 12, 2)
        val before = session("hack-squat", LocalDate(2026, 11, 18), "A", 50.0, 10, 10, 10)
        val light = session("hack-squat", deloadWeek, "A", 50.0, 5, 5) // 2 sets = half of 3: a deload session
        val s1 =
            Progression.suggest(
                program.effective(squatLift.lift, "A", after),
                listOf(before, light),
                after,
                "A",
                program,
            )
        assertEquals(before, s1.last)
        assertIs<Suggestion.AddWeight>(s1)

        val full = session("hack-squat", deloadWeek, "A", 50.0, 9, 8, 8) // all 3 sets: counts
        assertFalse(program.isDeloadSession(full))
        val s2 =
            Progression.suggest(
                program.effective(squatLift.lift, "A", after),
                listOf(before, full),
                after,
                "A",
                program,
            )
        assertEquals(full, s2.last)
    }

    @Test
    fun deloadWeekHoldsTheWeight() {
        val program = Program(Fixture.planOf(squatLift, schedule = schedule), ProgramSettings(blockStart = start))
        val d = LocalDate(2026, 11, 26)
        val eff = program.effective(squatLift.lift, "A", d)
        assertEquals(2, eff.sets)
        assertEquals(Rir(3, 4), eff.rir)
        val s =
            Progression.suggest(
                eff,
                listOf(session("hack-squat", LocalDate(2026, 11, 18), "A", 60.0, 10, 10, 10)),
                d,
                "A",
                program,
            )
        assertIs<Suggestion.Deload>(s)
        assertEquals(60.0, s.weightKg)
        assertEquals(
            "60 kg · 2 sets, stop 3–4 reps short",
            Notes.status(eff, s, false).let {
                it.bold + it.after
            },
        )
    }

    @Test
    fun sameDayHistoryOnlyWhenRepRangesDiffer() {
        val calf = exercise("calf-raise", Load.TOTAL, 5.0)

        fun plan(cRange: List<Int>) =
            LiftPlan(
                name = "x",
                exercises = listOf(calf),
                days =
                    listOf(
                        PlanDay("A", "Day A", listOf(PlanBlock(listOf(lift(calf, 3, 8..12, "1").lift)))),
                        PlanDay(
                            "C",
                            "Day C",
                            listOf(PlanBlock(listOf(lift(calf, 3, 8..12, "1").lift.copy(reps = cRange)))),
                        ),
                    ),
            )
        val history =
            listOf(
                session("calf-raise", LocalDate(2026, 11, 9), "A", 40.0, 12, 12, 12),
                session("calf-raise", LocalDate(2026, 11, 13), "C", 60.0, 15, 15, 15),
            )
        // Different ranges: Day A reads Day A's session.
        val p1 = Program(plan(listOf(10, 15)), ProgramSettings())
        assertEquals(
            40.0,
            Progression.suggest(
                p1.effective(p1.plan.days[0].lifts[0], "A", today),
                history,
                today,
                "A",
                p1,
            ).last!!.workingWeight,
        )
        // Same ranges: the latest session, wherever it was done.
        val p2 = Program(plan(listOf(8, 12)), ProgramSettings())
        assertEquals(
            60.0,
            Progression.suggest(
                p2.effective(p2.plan.days[0].lifts[0], "A", today),
                history,
                today,
                "A",
                p2,
            ).last!!.workingWeight,
        )
    }

    @Test
    fun aLiftThatMovedDaysReadsItsLatestSession() {
        // lat-pulldown was logged on Day A under an older plan; it's on Day B now.
        val history =
            listOf(
                session("lat-pulldown", LocalDate(2026, 10, 13), "A", 35.0, 8, 8, 8),
                session("lat-pulldown", LocalDate(2026, 11, 13), "B", 40.0, 9, 9, 9),
            )
        val eff = realProgram.effective(real.day("B")!!.lifts.first { it.exercise == "lat-pulldown" }, "B", today)
        assertEquals(40.0, Progression.suggest(eff, history, today, "B", realProgram).last!!.workingWeight)
    }

    @Test
    fun noLongerNeedingAssistance() {
        val l = lift(exercise("assisted-pull-up", Load.ASSISTED, 5.0), sets = 3, reps = 6..10, rir = "1-2")
        val s = suggest(l, listOf(session("assisted-pull-up", today.minusDays(7), "A", 0.0, 10, 10, 10)), today)
        assertIs<Suggestion.AddWeight>(s)
        assertEquals(0.0, s.weightKg)
        assertEquals(
            "You no longer need assistance. Switch “Weight means” to bodyweight under Edit lift.",
            Notes.status(Fixture.effectiveOf(l), s, false).text,
        )
    }

    @Test
    fun bodyweightZeroIsARealWeight() {
        val l = lift(exercise("dip", Load.BODYWEIGHT_PLUS, 2.5), sets = 3, reps = 6..10, rir = "1-2")
        val up = suggest(l, listOf(session("dip", today.minusDays(7), "A", 0.0, 10, 10, 10)), today)
        assertEquals(2.5, (up as Suggestion.AddWeight).weightKg)
        assertEquals("BW + 2.5 kg", Notes.status(Fixture.effectiveOf(l), up, false).bold)
        val below = suggest(l, listOf(session("dip", today.minusDays(7), "A", 0.0, 2, 2, 2)), today)
        assertEquals("Too hard", Notes.status(Fixture.effectiveOf(l), below, false).chips.single().text)
    }

    @Test
    fun realHistorySpotCheck() {
        // Hack squat 22 Oct: 80 × 9 (RIR 3), 11, 10 at target 1–2 → effective 10, 11, 10 → add weight.
        val history = History.fromBackup(BackupCodec.parse(readRepoFile("examples/history-backup.json")).backup!!)
        val eff = realProgram.effective(real.day("A")!!.lifts.first { it.exercise == "hack-squat" }, "A", today)
        val s = Progression.suggest(eff, history, today, "A", realProgram)
        assertIs<Suggestion.AddWeight>(s)
        assertEquals(82.5, s.weightKg)
    }

    // ---------- Order ----------

    private fun runDay(dayId: String, program: Program = Program(real, ProgramSettings())): List<String> {
        val day = real.day(dayId)!!
        val sessions = mutableListOf<SessionLog>()
        val out = mutableListOf<String>()
        var t = 1L
        while (true) {
            val step = Order.nextStep(day, program, today, sessions) ?: break
            out += Order.labelOf(day, step.exerciseId)
            sessions.logSet(step.exerciseId, today, dayId, t++)
        }
        return out
    }

    @Test
    fun wholeDayBOrderIncludingATriSet() {
        assertEquals(
            listOf(
                "1",
                "1",
                "1",
                "2a",
                "2b",
                "2a",
                "2b",
                "2a",
                "2b",
                "3a",
                "3b",
                "3c",
                "3a",
                "3b",
                "3c",
                "3a",
                "4a",
                "4b",
                "4a",
                "4b",
            ),
            runDay("B"),
        )
    }

    @Test
    fun reEntryWeekCapsSetsAtTwo() {
        val reEntry = Program(real, ProgramSettings(blockStart = Dates.mondayOf(today)))
        val order = runDay("A", reEntry)
        assertEquals(16, order.size) // 22 sets, with every 3-set lift capped at 2
        assertEquals(0 to 16, Order.setsDone(real.day("A")!!, reEntry, today, emptyList()))
    }

    @Test
    fun aBlockStartedOutOfOrderIsFinishedFirst() {
        val day = real.day("A")!!
        val program = Program(real, ProgramSettings())
        val sessions = mutableListOf<SessionLog>()
        sessions.logSet("incline-db-press", today, "A", 1) // 2a before block 1
        assertEquals("2b", Order.labelOf(day, Order.nextStep(day, program, today, sessions)!!.exerciseId))
        var t = 2L
        repeat(5) { sessions.logSet(Order.nextStep(day, program, today, sessions)!!.exerciseId, today, "A", t++) }
        // Block 2 done; back to block 1.
        assertEquals("1a", Order.labelOf(day, Order.nextStep(day, program, today, sessions)!!.exerciseId))
    }

    /** DECISIONS P73: a lift skipped today counts as finished with whatever was logged. */
    @Test
    fun aSkippedLiftIsPassedOverAndLeavesTheTotal() {
        val day = real.day("B")!!
        val program = Program(real, ProgramSettings())
        val sessions = mutableListOf<SessionLog>()
        // Block 1 is RDL alone: skip it and the day starts at block 2.
        assertEquals("2a", Order.labelOf(day, Order.nextStep(day, program, today, sessions, setOf("rdl"))!!.exerciseId))
        assertEquals(0 to 17, Order.setsDone(day, program, today, sessions, setOf("rdl"))) // 20 less RDL's 3

        // A superset partner skipped after one set: the other lift carries on alone.
        sessions.logSet("machine-chest-press", today, "B", 1)
        sessions.logSet("lat-pulldown", today, "B", 2)
        val skipped = setOf("rdl", "lat-pulldown")
        val order = mutableListOf<String>()
        var t = 3L
        while (true) {
            val step = Order.nextStep(day, program, today, sessions, skipped) ?: break
            order += Order.labelOf(day, step.exerciseId)
            sessions.logSet(step.exerciseId, today, "B", t++)
        }
        assertEquals(listOf("2a", "2a", "3a", "3b", "3c", "3a", "3b", "3c", "3a", "4a", "4b", "4a", "4b"), order)
        // 20 sets, less RDL's 3 and the 2 lat pulldown sets not done.
        assertEquals(15 to 15, Order.setsDone(day, program, today, sessions, skipped))
    }

    @Test
    fun skippingEveryLiftEndsTheDay() {
        val day = real.day("A")!!
        val program = Program(real, ProgramSettings())
        val all = day.lifts.map { it.exercise }.toSet()
        assertNull(Order.nextStep(day, program, today, emptyList(), all))
        assertEquals(0 to 0, Order.setsDone(day, program, today, emptyList(), all))
    }

    @Test
    fun nextDay() {
        val days = real.days
        assertEquals("A", Order.nextDay(days, emptyList(), today).id)
        assertEquals("B", Order.nextDay(days, listOf(session("rdl", today.minusDays(2), "A", 60.0, 8)), today).id)
        assertEquals("A", Order.nextDay(days, listOf(session("leg-press", today.minusDays(1), "C", 60.0, 8)), today).id)
        assertEquals("C", Order.nextDay(days, listOf(session("leg-press", today, "C", 60.0, 8)), today).id)
        assertEquals("A", Order.nextDay(days, listOf(session("x", today.minusDays(1), "Z", 60.0, 8)), today).id) // P22
        val two =
            listOf(
                session("a", today.minusDays(3), "B", 1.0, 1, t = 5),
                session("b", today.minusDays(3), "A", 1.0, 1, t = 9),
            )
        assertEquals("B", Order.nextDay(days, two, today).id) // latest by time on the same date
    }

    @Test
    fun setsDoneToday() {
        val day = real.day("A")!!
        val history =
            listOf(
                session("hack-squat", today, "A", 50.0, 10, 10, 10, 10),
                session("standing-calf-raise", today, "A", 40.0, 12),
            )
        assertEquals(4 to 22, Order.setsDone(day, Program(real, ProgramSettings()), today, history)) // extra 4th set not counted
    }

    // ---------- Phases ----------

    @Test
    fun earlyDeloadThenANewBlock() {
        val p = Program(real, ProgramSettings(blockStart = start, earlyDeloadWeek = LocalDate(2026, 10, 19)))
        val d = p.phaseAt(LocalDate(2026, 10, 21))!!
        assertTrue(d.isDeload && d.earlyDeload)
        assertEquals(0, d.week)
        assertEquals(
            Triple(2, 1, "Full targets"),
            p.phaseAt(LocalDate(2026, 10, 28))!!.let {
                Triple(it.block, it.week, it.phase.name)
            },
        )
        assertEquals(
            Triple(2, 9, "Deload"),
            p.phaseAt(LocalDate(2026, 12, 23))!!.let {
                Triple(it.block, it.week, it.phase.name)
            },
        )
        assertEquals("Re-entry", p.phaseAt(LocalDate(2026, 10, 1))!!.phase.name) // earlier weeks unchanged
    }

    @Test
    fun deloadThisWeekDuringTheRealDeloadKeepsItsWeekNumber() {
        val p = Program(real, ProgramSettings(blockStart = start, earlyDeloadWeek = LocalDate(2026, 11, 23)))
        val d = p.phaseAt(LocalDate(2026, 11, 25))!!
        assertEquals(9, d.week)
        assertFalse(d.earlyDeload)
    }

    @Test
    fun noPhaseMeansFullWeeks() {
        assertNull(Program(real, ProgramSettings()).phaseAt(today))
        assertNull(realProgram.phaseAt(LocalDate(2026, 9, 27)))
        val noSchedule = Program(real.copy(blockSchedule = null), ProgramSettings(blockStart = start))
        assertNull(noSchedule.phaseAt(today))
        val eff = noSchedule.effective(real.days[0].lifts[0], "A", today)
        assertEquals(3, eff.sets)
        assertTrue(eff.techniqueOn)
    }

    @Test
    fun laterBlocksRepeat() {
        assertEquals(
            Triple(3, 1, "Full targets"),
            realProgram.phaseAt(LocalDate(2027, 2, 3))!!.let {
                Triple(it.block, it.week, it.phase.name)
            },
        )
    }

    @Test
    fun emptyFirstBlockStartsWithTheLaterBlocks() {
        val p =
            Program(
                real.copy(blockSchedule = BlockSchedule(emptyList(), schedule.laterBlocks)),
                ProgramSettings(blockStart = start),
            )
        assertEquals(
            Triple(1, 1, "Full targets"),
            p.phaseAt(LocalDate(2026, 10, 1))!!.let {
                Triple(it.block, it.week, it.phase.name)
            },
        )
        assertEquals(
            Triple(2, 1, "Full targets"),
            p.phaseAt(LocalDate(2026, 12, 2))!!.let {
                Triple(it.block, it.week, it.phase.name)
            },
        )
    }

    @Test
    fun applyPhase() {
        val l3 = real.day("A")!!.lifts[0] // hack squat 3 sets, 1-2
        val l2 = real.day("A")!!.lifts.first { it.sets == 2 }

        fun eff(l: io.github.m3rcury02.liftlog.plan.PlanLift, d: LocalDate) = realProgram.effective(l, "A", d)
        val w1 = LocalDate(2026, 10, 1)
        assertEquals(2, eff(l3, w1).sets)
        assertEquals(2, eff(l2, w1).sets)
        assertEquals(Rir(3, 3), eff(l3, w1).rir)
        assertFalse(eff(l3, w1).techniqueOn)
        val w9 = LocalDate(2026, 11, 25)
        assertEquals(2, eff(l3, w9).sets)
        assertEquals(1, eff(l2, w9).sets)
        assertTrue(eff(l3, w9).holdLoad)
        assertEquals(Rir(1, 2), eff(l3, today).rir)
        assertTrue(eff(l3, today).techniqueOn)
    }

    // ---------- Stall and regression ----------

    private fun weekly(vararg reps: List<Int>, weights: List<Double>? = null, id: String = "hack-squat") =
        reps.mapIndexed { i, r ->
            val d = LocalDate(2026, 10, 1).plusDays(7 * i)
            session(id, d, "A", weights?.get(i) ?: 50.0, *r.toIntArray())
        }

    @Test
    fun stalledAfterThreeSessionsWithoutProgress() {
        val eff = Fixture.effectiveOf(squatLift)
        val p = Program(Fixture.planOf(squatLift), ProgramSettings())
        assertTrue(Checks.stalled(eff, weekly(listOf(8, 8, 8), listOf(8, 8, 8), listOf(8, 8, 7), listOf(8, 7, 8)), p))
        assertFalse(Checks.stalled(eff, weekly(listOf(8, 8, 8), listOf(8, 8, 8), listOf(8, 8, 9), listOf(8, 8, 8)), p))
        assertFalse(Checks.stalled(eff, weekly(listOf(8, 8, 8), listOf(8, 8, 8), listOf(8, 8, 8)), p)) // only 3
        assertFalse(
            Checks.stalled(
                eff,
                weekly(
                    listOf(8, 8, 8),
                    listOf(8, 8, 8),
                    listOf(8, 8, 8),
                    listOf(6, 6, 6),
                    weights = listOf(50.0, 50.0, 50.0, 52.5),
                ),
                p,
            ),
        )
        assertFalse(Checks.stalled(eff, weekly(listOf(8, 8, 8), listOf(8, 8), listOf(8, 8, 8), listOf(8, 8, 8)), p)) // one incomplete
    }

    @Test
    fun stalledAssistedCountsLessAssistanceAsProgress() {
        val l = lift(exercise("assisted-pull-up", Load.ASSISTED, 5.0), 3, 6..10, "1-2")
        val p = Program(Fixture.planOf(l), ProgramSettings())
        val s =
            weekly(
                listOf(8, 8, 8),
                listOf(8, 8, 8),
                listOf(8, 8, 8),
                listOf(7, 7, 7),
                weights = listOf(30.0, 30.0, 30.0, 25.0),
                id = l.exercise.id,
            )
        assertFalse(Checks.stalled(Fixture.effectiveOf(l), s, p))
    }

    @Test
    fun wentBackwardsThisWeek() {
        val mon = Dates.mondayOf(today)
        val prev = session("hack-squat", mon.minusDays(5), "A", 80.0, 10, 10, 10)
        val cur = session("hack-squat", mon.plusDays(1), "A", 80.0, 9, 9, 10)
        assertEquals(listOf("Hack squat"), Checks.regressedThisWeek(realProgram, listOf(prev, cur), today))
        // RIR on every set of both: 3 reps fewer but 3 more in reserve → not backwards.
        val prevQ = prev.copy(sets = prev.sets.map { it.copy(rir = 1) })
        val curQ = cur.copy(sets = cur.sets.mapIndexed { i, s -> s.copy(rir = if (i < 2) 2 else 2) })
        assertEquals(emptyList(), Checks.regressedThisWeek(realProgram, listOf(prevQ, curQ), today))
        // Different weight → not compared.
        assertEquals(
            emptyList(),
            Checks.regressedThisWeek(
                realProgram,
                listOf(
                    prev,
                    cur.copy(
                        sets =
                            cur.sets.map {
                                it.copy(weightKg = 82.5)
                            },
                    ),
                ),
                today,
            ),
        )
        // Last week's drop doesn't count this week.
        assertEquals(
            emptyList(),
            Checks.regressedThisWeek(
                realProgram,
                listOf(prev.copy(date = mon.minusDays(12)), cur.copy(date = mon.minusDays(5))),
                today,
            ),
        )
    }

    // ---------- Notes ----------

    @Test
    fun warmUps() {
        assertEquals(
            "50 kg × 8, then 75 kg × 3–4. Rest 45–60 s between them.",
            Notes.warmupText(squat, Warmup.RAMP, 100.0),
        )
        val rdl = exercise("rdl", Load.TOTAL, 2.5, bar = 20.0)
        assertEquals("Bar × 8, then 30 kg × 3–4. Rest 45–60 s between them.", Notes.warmupText(rdl, Warmup.RAMP, 40.0))
        val db = exercise("incline-db-press", Load.PER_DUMBBELL, 2.5)
        assertEquals("One light set: 12.5 kg × 6–8, per dumbbell.", Notes.warmupText(db, Warmup.LIGHT, 20.0))
        assertEquals(
            "Two warm-up sets: 8 reps at about half your working weight, then 3–4 at about three-quarters. Rest 45–60 s between them.",
            Notes.warmupText(squat, Warmup.RAMP, null),
        )
        assertEquals(
            "Two warm-up sets: 8 reps at about half your working weight, then 3–4 at about three-quarters.",
            Notes.warmupText(squat, Warmup.RAMP, 5.0),
        )
        assertEquals(
            "One easy set of 6–8 with more assistance.",
            Notes.warmupText(exercise("apu", Load.ASSISTED, 5.0), Warmup.LIGHT, 30.0),
        )
        assertEquals("", Notes.warmupText(squat, Warmup.NONE, 100.0))
    }

    @Test
    fun techniqueText() {
        val drop = real.day("A")!!.lifts.first { it.technique == Technique.DROP } // oh-triceps-ext
        val on = realProgram.effective(drop, "A", today)
        assertEquals(
            "Last set: when you can’t do another rep, lower the weight to about 15 kg and keep going until you can’t again. " +
                "Log the main set only.",
            Notes.techniqueText(on, 20.0, realProgram),
        )
        val off = realProgram.effective(drop, "A", LocalDate(2026, 10, 1))
        assertTrue(
            Notes.techniqueText(
                off,
                null,
                realProgram,
            ).startsWith("Starts in week 5 of the cycle. Last set: when you can’t do another rep, lower the weight by 25–30%"),
        )
        val deload = realProgram.effective(drop, "A", LocalDate(2026, 11, 25))
        assertEquals("Skip it this week (easy week).", Notes.techniqueText(deload, 20.0, realProgram))
    }

    @Test
    fun effort() {
        assertEquals("Do every set until you can’t do one more rep", Notes.effortText(Rir(0, 0)))
        assertEquals(
            "Stop when you could do at most 1 more rep. On the last set, keep going until you can’t do one more",
            Notes.effortText(Rir(0, 1)),
        )
        assertEquals("Stop each set when you could still do 1 more rep", Notes.effortText(Rir(1, 1)))
        assertEquals("Stop each set when you could still do 2 more reps", Notes.effortText(Rir(2, 2)))
        assertEquals("Stop each set when you could still do 1–2 more reps", Notes.effortText(Rir(1, 2)))
        assertEquals("go to your limit", Notes.effortShort(Rir(0, 0)))
        assertEquals("leave 1 rep", Notes.effortShort(Rir(1, 1)))
        assertEquals("leave 1–2 reps", Notes.effortShort(Rir(1, 2)))
    }

    @Test
    fun restNotes() {
        val dayA = real.day("A")!!
        val names = { id: String -> real.exercise(id)!!.name }
        val hack = realProgram.effective(dayA.lifts[0], "A", today)
        assertEquals(
            "1:00 after every set. The timer starts when you tap Done. Take turns with Standing calf raise. " +
                "About 3 min between sets of this lift.",
            Notes.restText(hack, dayA.blocks[0], names),
        )
        val dayB = real.day("B")!!
        val lat = realProgram.effective(dayB.blocks[2].lifts[1], "B", today)
        assertEquals(
            "1:00 after every set. The timer starts when you tap Done. Take turns with Leg extension and Reverse pec deck. " +
                "About 4½ min between sets of this lift.",
            Notes.restText(lat, dayB.blocks[2], names),
        )
        val rdl = realProgram.effective(dayB.blocks[0].lifts[0], "B", today)
        assertEquals("2:30 after every set. The timer starts when you tap Done.", Notes.restText(rdl, dayB.blocks[0], names))
        assertEquals("1", Notes.halfMin(45))
        assertEquals("1½", Notes.halfMin(100))
    }

    @Test
    fun notesComeInSpecOrder() {
        val dayA = real.day("A")!!
        val oh = realProgram.effective(dayA.blocks[3].lifts[0], "A", today) // drop set, unilateral, cue, no swaps
        val s = Suggestion.FirstTime(null, null)
        val labels =
            Notes.forLift(
                oh,
                s,
                stalled = true,
                block = dayA.blocks[3],
                weightKg = 20.0,
                program = realProgram,
            ) {
                real.exercise(it)!!.name
            }.map { it.label }
        assertEquals(listOf("Stuck", "Effort", "Tip", "One side at a time", "Rest", "Drop set"), labels)
        val hack = realProgram.effective(dayA.blocks[0].lifts[0], "A", today)
        val labels2 =
            Notes.forLift(
                hack,
                s,
                stalled = false,
                block = dayA.blocks[0],
                weightKg = 80.0,
                program = realProgram,
            ) {
                real.exercise(it)!!.name
            }.map { it.label }
        assertEquals(listOf("Warm-up", "Effort", "Tip", "Rest", "Can’t do it? Swap for"), labels2)
    }

    @Test
    fun stallTextSuggestsTenPercentAndTheFirstSwap() {
        val l =
            Fixture.effectiveOf(
                lift(
                    exercise("leg-press", Load.TOTAL, 5.0, swaps = listOf("Bulgarian split squat")),
                    3,
                    8..12,
                    "1-2",
                ),
            )
        assertEquals(
            "No extra rep or weight in your last 3 sessions. First make sure you really push close to your limit. " +
                "Then drop to about 90 kg (10% less) " +
                "and build back up, or swap to Bulgarian split squat.",
            Notes.stallText(l, session("leg-press", today, "A", 100.0, 8)),
        )
    }

    @Test
    fun plates() {
        val rdl = exercise("rdl", Load.TOTAL, 2.5, bar = 20.0)
        assertEquals("Each side: 25 + 15 on a 20 kg bar", (Plates.forWeight(rdl, 100.0) as Plates.Loaded).text)
        assertEquals("Each side: 20 + 2.5 + 1.25 on a 20 kg bar", (Plates.forWeight(rdl, 67.5) as Plates.Loaded).text)
        assertEquals(
            "21 kg can’t be loaded evenly with standard plates",
            (Plates.forWeight(rdl, 21.0) as Plates.Message).text,
        )
        assertEquals("Just the empty 20 kg bar", (Plates.forWeight(rdl, 20.0) as Plates.Message).text)
        assertEquals("Lighter than the empty 20 kg bar", (Plates.forWeight(rdl, 15.0) as Plates.Message).text)
        assertNull(Plates.forWeight(squat, 100.0))
        assertNull(Plates.forWeight(exercise("db", Load.PER_DUMBBELL, 2.5, bar = 2.0), 20.0))
    }

    @Test
    fun statusLines() {
        val eff = Fixture.effectiveOf(squatLift)
        val add =
            suggest(
                squatLift,
                listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 10, 10, 10, rir = listOf(4, 2, 2))),
                today,
            )
        Notes.status(eff, add, stalled = true).let {
            assertEquals(listOf("Add weight", "Stuck", "Had reps to spare"), it.chips.map { c -> c.text })
            assertEquals("52.5 kg · aim for 6+ reps each set", it.text)
        }
        val same = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 9, 8, 8)), today)
        assertEquals("50 kg · aim 10 · 9 · 9 reps", Notes.status(eff, same, false).text)
        val heavy = suggest(squatLift, listOf(session("hack-squat", today.minusDays(7), "A", 50.0, 3, 3, 3)), today)
        assertEquals("Go down to 45 kg so you can do 6–10 reps", Notes.status(eff, heavy, false).text)
        assertEquals(
            "Pick a weight that lets you do about 6 reps with 1–2 reps to spare.",
            Notes.status(eff, Suggestion.FirstTime(null, null), false).text,
        )
        val partway = suggest(squatLift, listOf(session("hack-squat", today, "A", 52.5, 8, 7)), today)
        Notes.status(eff, partway, false).let {
            assertEquals("2 of 3 sets", it.chips.single().text)
            assertEquals("52.5 kg × 8 · 7", it.text)
        }
        val done = suggest(squatLift, listOf(session("hack-squat", today, "A", 52.5, 8, 7, 7)), today)
        assertEquals("Done today", Notes.status(eff, done, false).chips.single().text)
    }

    @Test
    fun blockHeaders() {
        val a = real.day("A")!!
        assertEquals("Superset: take turns, 1a → 1b · rest 1:00 between lifts, 1:15 after 1b", Notes.blockHeader(a, 0))
        assertEquals("Superset: take turns, 2a → 2b · rest 1:30 after every set", Notes.blockHeader(a, 1))
        val b = real.day("B")!!
        assertEquals("Rest 2:30 after every set", Notes.blockHeader(b, 0))
        assertEquals("Tri-set: take turns, 3a → 3b → 3c · rest 1:00 after every set", Notes.blockHeader(b, 2))
    }

    @Test
    fun phaseBanners() {
        fun at(d: LocalDate, p: Program = realProgram) = Notes.phaseBanner(p.phaseAt(d), p)
        assertEquals(
            "Week 1 · Re-entry" to
                "2 sets for lifts that usually have 3 or more. Stop 3 reps short on every set. No drop sets, myo-reps or partials yet.",
            at(LocalDate(2026, 10, 1)),
        )
        assertEquals(
            "Week 3 · Build" to "Stop 2 reps short on every set. No drop sets, myo-reps or partials yet.",
            at(LocalDate(2026, 10, 15)),
        )
        assertEquals(
            "Week 6 · Full targets" to "Each lift’s usual effort, with the last-set extras. Easy week in 3 weeks.",
            at(LocalDate(2026, 11, 4)),
        )
        assertEquals("Each lift’s usual effort, with the last-set extras. Easy week next week.", at(today)!!.second)
        assertEquals(
            "Week 9 · Deload" to
                "An easy week to recover: half the sets, stop 3–4 reps short, same weights. No drop sets, myo-reps or partials.",
            at(LocalDate(2026, 11, 25)),
        )
        assertEquals("Cycle 2 · week 1 · Full targets", at(LocalDate(2026, 12, 2))!!.first)
        assertEquals(
            "Each lift’s usual effort, with the last-set extras. Easy week in 8 weeks.",
            at(LocalDate(2026, 12, 2))!!.second,
        )
        val early = Program(real, ProgramSettings(blockStart = start, earlyDeloadWeek = LocalDate(2026, 10, 19)))
        assertEquals("Deload week", at(LocalDate(2026, 10, 20), early)!!.first)
        assertNull(Notes.phaseBanner(null, realProgram))
    }

    @Test
    fun changeSinceFirstLog() {
        val short = { d: LocalDate ->
            "${d.day} ${d.month.name.lowercase().take(3).replaceFirstChar { it.uppercase() }}"
        }
        val es = weekly(listOf(8, 8, 8), listOf(8, 8, 8), weights = listOf(50.0, 52.5))
        assertEquals("+2.5 kg since 1 Oct" to 1, Notes.changeSince(Load.TOTAL, es, short))
        assertEquals(
            "Same weight, +3 reps since 1 Oct" to 1,
            Notes.changeSince(Load.TOTAL, weekly(listOf(8, 8, 8), listOf(9, 9, 9)), short),
        )
        assertEquals(
            "5 kg less assistance since 1 Oct" to 1,
            Notes.changeSince(Load.ASSISTED, weekly(listOf(8), listOf(8), weights = listOf(30.0, 25.0)), short),
        )
        assertEquals("First logged 1 Oct" to 0, Notes.changeSince(Load.TOTAL, weekly(listOf(8)), short))
    }
}
