package io.github.m3rcury02.liftlog.sync

import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.backup.BackupExercise
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupSet
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Merging a phone with its copies in Google Drive (DECISIONS P87). */
class SyncTest {
    private val gym: LiftPlan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!
    private val lift = gym.exercises[0].id
    private val lift2 = gym.exercises[1].id

    private fun entry(
        kg: Double,
        t: Long,
        date: String = "2026-12-01",
        exercise: String = lift,
        plan: Long? = 1,
        day: String = "A",
        n: Int = 1,
    ) = SyncEntry(t, BackupLogEntry(exercise, date, day, List(n) { BackupSet(kg, 8, 1) }, t, plan))

    private fun plan(id: Long, p: LiftPlan = gym, changed: Long = id, settings: BackupSettings = BackupSettings()) =
        SyncPlan(id, changed, settings, plan = p)

    private fun doc(vararg log: SyncEntry, plans: List<SyncPlan> = listOf(plan(1)), active: Long? = plans.firstOrNull()?.id) =
        SyncDoc(
            active = active?.let { SyncActive(it, 0) },
            plans = plans,
            exercises =
                gym.exercises.map { SyncExercise(0, BackupExercise(it.id, it.name, it.load, it.incrementKg)) },
            log = log.toList(),
        )

    /** A phone: what's in its database, and what its last sync gave. */
    private inner class Phone(var has: SyncDoc) {
        var last: SyncDoc? = null

        fun sync(copies: List<SyncDoc>, now: Long): SyncDoc {
            val r = SyncMerge.merge(has, last, copies, now)
            last = r.doc
            // The database doesn't know when something was changed, only when it was logged or saved.
            has =
                r.doc.copy(
                    active = r.doc.active?.copy(changed = 0),
                    plans = r.doc.plans.map { it.copy(changed = it.id) },
                    exercises = r.doc.exercises.map { it.copy(changed = 0) },
                    log = r.doc.log.map { it.copy(changed = it.entry.t) },
                    deleted = emptyList(),
                )
            return r.doc
        }

        fun log(e: SyncEntry) {
            has = has.copy(log = has.log.filter { it.key != e.key } + e)
        }

        fun delete(e: SyncEntry) {
            has = has.copy(log = has.log.filter { it.key != e.key })
        }

        fun kg(e: SyncEntry): Double? = has.log.firstOrNull { it.key == e.key }?.entry?.sets?.first()?.weightKg
    }

    @Test
    fun aNewPhoneGetsEverything() {
        val old = Phone(doc(entry(50.0, 10), entry(60.0, 20, exercise = lift2)))
        val drive = old.sync(emptyList(), now = 100)
        val new = Phone(SyncDoc())
        assertEquals(drive, new.sync(listOf(drive), now = 200))
        assertEquals(old.has, new.has)
        // Nothing changed: the copy stays as it is, so nothing is uploaded.
        assertEquals(drive, old.sync(listOf(drive), now = 300))
        assertEquals(drive, new.sync(listOf(drive), now = 400))
    }

    @Test
    fun correctionsAndDeletionsReachTheOtherPhone() {
        val e = entry(50.0, 10)
        val f = entry(60.0, 20, exercise = lift2)
        val a = Phone(doc(e, f))
        val b = Phone(SyncDoc())
        var drive = a.sync(emptyList(), 100)
        drive = b.sync(listOf(drive), 200)
        b.log(entry(55.0, 10)) // a correction keeps the time the set was logged
        b.delete(f)
        drive = b.sync(listOf(drive), 300)
        drive = a.sync(listOf(drive), 400)
        assertEquals(55.0, a.kg(e))
        assertEquals(null, a.kg(f))
        // Logged again after being deleted: it's back on both.
        a.log(entry(62.5, 20, exercise = lift2))
        drive = a.sync(listOf(drive), 500)
        b.sync(listOf(drive), 600)
        assertEquals(62.5, b.kg(f))
    }

    @Test
    fun theLaterChangeWinsWhicheverPhoneSyncsFirst() {
        for (aFirst in listOf(true, false)) {
            val e = entry(50.0, 10)
            val a = Phone(doc(e))
            val b = Phone(SyncDoc())
            val start = b.sync(listOf(a.sync(emptyList(), 100)), 200)
            a.log(entry(51.0, 10))
            val fromA = a.sync(emptyList(), 300)
            b.log(entry(52.0, 10))
            val fromB = b.sync(emptyList(), 310)
            val both = if (aFirst) listOf(fromA, fromB, start) else listOf(fromB, start, fromA)
            assertEquals(a.sync(both, 400), b.sync(both, 401))
            assertEquals(52.0, a.kg(e))
        }
    }

    /** The case that loses data in simpler designs: B's upload replaced A's, which B never saw. */
    @Test
    fun aLostUploadIsNotADeletion() {
        val a = Phone(doc(entry(50.0, 10)))
        val b = Phone(SyncDoc())
        val start = b.sync(listOf(a.sync(emptyList(), 100)), 200)
        val mine = entry(70.0, 250, date = "2026-12-03")
        a.log(mine)
        a.sync(listOf(start), 300)
        val withoutIt = b.sync(listOf(start), 300)
        val drive = a.sync(listOf(withoutIt), 400)
        assertEquals(70.0, a.kg(mine))
        b.sync(listOf(drive), 500)
        assertEquals(70.0, b.kg(mine))
    }

    @Test
    fun aDeletedDriveCopyOrAWipedPhoneDeletesNothing() {
        val e = entry(50.0, 10)
        val a = Phone(doc(e))
        val drive = a.sync(emptyList(), 100)
        assertEquals(drive, a.sync(emptyList(), 200)) // the copy is gone: it's made again
        a.has = SyncDoc() // the database is gone, but not the note of the last sync
        assertEquals(drive, a.sync(listOf(drive), 300))
        assertEquals(50.0, a.kg(e))
    }

    @Test
    fun aWrongClockCannotBlockLaterChanges() {
        val e = entry(50.0, 10)
        val a = Phone(doc(e))
        val b = Phone(SyncDoc())
        var drive = b.sync(listOf(a.sync(emptyList(), 100)), 200)
        a.log(entry(51.0, 10))
        drive = a.sync(listOf(drive), 9_000_000) // this phone thinks it's years later
        drive = b.sync(listOf(drive), 300)
        b.log(entry(52.0, 10))
        drive = b.sync(listOf(drive), 400)
        a.sync(listOf(drive), 9_000_100)
        assertEquals(52.0, a.kg(e))
    }

    @Test
    fun aSyncCutOffHalfwayIsRepeatedWithoutAFalseChange() {
        val e = entry(50.0, 10)
        val a = Phone(doc(e))
        val b = Phone(SyncDoc())
        var drive = b.sync(listOf(a.sync(emptyList(), 100)), 200)
        b.log(entry(55.0, 10))
        drive = b.sync(listOf(drive), 300)
        val before = a.last
        a.sync(listOf(drive), 400)
        a.last = before // the phone's data was written, the note about it wasn't
        assertEquals(drive, a.sync(listOf(drive), 500))
    }

    @Test
    fun firstSyncKeepsTheSharedPlanInUseAndBothPlans() {
        val travel = gym.copy(name = "Travel")
        val a = Phone(doc(entry(50.0, 10)))
        val drive = a.sync(emptyList(), 100)
        val b = Phone(doc(entry(20.0, 60, plan = 50, date = "2026-12-02"), plans = listOf(plan(50, travel))))
        b.sync(listOf(drive), 200)
        assertEquals(listOf(1L, 50L), b.has.plans.map { it.id })
        assertEquals(1, b.has.active!!.plan)
        assertEquals(2, b.has.log.size)
        // Later switches are followed.
        b.has = b.has.copy(active = SyncActive(50, 0))
        a.sync(listOf(b.sync(listOf(drive), 300)), 400)
        assertEquals(50, a.has.active!!.plan)
    }

    /** A one-plan backup doesn't name its plan, so the phone it was imported on gave it a new id. */
    @Test
    fun theSameTrainingUnderAnotherPlanIdIsNotDoubled() {
        val a = Phone(doc(entry(50.0, 10), entry(60.0, 20, exercise = lift2)))
        a.has = a.has.copy(plans = listOf(plan(1, changed = 90)))
        val drive = a.sync(emptyList(), 100)
        val b =
            Phone(
                doc(
                    entry(50.0, 10, plan = 70),
                    entry(60.0, 20, exercise = lift2, plan = 70),
                    entry(65.0, 80, date = "2026-12-05", plan = 70),
                    plans = listOf(plan(70, gym.copy(exercises = gym.exercises.map { it.copy(incrementKg = 5.0) }), changed = 0)),
                ),
            )
        val r = SyncMerge.merge(b.has, null, listOf(drive), 200)
        assertEquals(mapOf(70L to 1L), r.sameAs)
        assertEquals(listOf(1L), r.doc.plans.map { it.id })
        assertEquals(gym, r.doc.plans.single().plan) // a restored backup is of unknown age, so the shared one is kept
        assertEquals(3, r.doc.log.size)
        assertTrue(r.doc.log.all { it.entry.plan == 1L })
    }

    @Test
    fun theSameWorkoutUnderAnotherPlanIsNotDoubled() {
        val a = Phone(doc(entry(50.0, 10)))
        val drive = a.sync(emptyList(), 100)
        val other = gym.copy(name = "Another name")
        val phone =
            doc(
                entry(50.0, 10, plan = 70),
                entry(50.0, 11, plan = 70, day = "B"),
                plans = listOf(plan(70, other.copy(exercises = other.exercises.reversed()))),
            )
        val r = SyncMerge.merge(phone, null, listOf(drive), 200)
        assertEquals(setOf(EntryKey(lift, "2026-12-01", "A", 70)), r.doubles)
        assertEquals(setOf(1L to 10L, 70L to 11L), r.doc.log.map { it.entry.plan to it.entry.t }.toSet())
        assertTrue(r.doc.deleted.isEmpty())
    }

    @Test
    fun historyFromBeforeThereWasAPlanGoesToTheFirstPlan() {
        val a = Phone(doc(entry(50.0, 10)))
        val drive = a.sync(emptyList(), 100)
        val b = Phone(doc(entry(40.0, 5, date = "2026-11-01", plan = null), plans = emptyList()))
        val r = SyncMerge.merge(b.has, null, listOf(drive), 200)
        assertEquals(setOf<Long?>(1), r.doc.log.map { it.entry.plan }.toSet())
        assertEquals(2, r.doc.log.size)
    }

    @Test
    fun aPlansNewVersionDatesAndHandEditsTravel() {
        val a = Phone(doc())
        val b = Phone(SyncDoc())
        var drive = b.sync(listOf(a.sync(emptyList(), 100)), 200)
        val edited =
            plan(1, gym.copy(name = "Winter"), settings = BackupSettings("2026-12-07")).copy(handEdits = mapOf(lift to setOf("rest_sec")))
        b.has = b.has.copy(plans = listOf(edited))
        drive = b.sync(listOf(drive), 300)
        a.sync(listOf(drive), 400)
        assertEquals(edited, a.has.plans.single())
    }

    @Test
    fun theFileReadsBackAndIsStrict() {
        val b = BackupCodec.parse(readRepoFile("examples/history-backup.json")).backup!!
        val real =
            SyncDoc(
                active = SyncActive(1, 5),
                plans = listOf(SyncPlan(1, 5, b.settings, handEdits = mapOf(lift to setOf("reps")), plan = b.plan!!)),
                exercises = b.exercises.map { SyncExercise(0, it.copy(archived = false)) },
                log = b.log.map { SyncEntry(it.t, it.copy(plan = 1)) },
                deleted = listOf(SyncDeleted(lift, "2026-01-01", "A", 1, 7)),
            )
        val text = SyncCodec.encode(real)
        assertEquals(SyncRead.Ok(real), SyncCodec.parse(text))
        assertEquals(SyncRead.Ok(SyncDoc()), SyncCodec.parse(SyncCodec.encode(SyncDoc())))
        assertEquals(SyncRead.Newer, SyncCodec.parse(text.replace("liftlog-sync/1", "liftlog-sync/2")))
        for (bad in listOf(
            "",
            "[]",
            text.dropLast(20),
            text.replaceFirst("\"changed\"", "\"changd\""),
            text.replaceFirst("\"reps\":", "\"reps\":-"),
            text.replaceFirst("\"active\":{\"plan\":1", "\"active\":{\"plan\":2"),
            SyncCodec.encode(real.copy(log = real.log + real.log[0])),
            SyncCodec.encode(real.copy(exercises = real.exercises.drop(1))),
        )) {
            assertIs<SyncRead.Damaged>(SyncCodec.parse(bad), bad.take(60))
        }
    }

    /**
     * Three phones that log, correct, delete and sync in any order, with uploads crossing. In the
     * end all three have the same, and exactly what the latest change of each entry says.
     */
    @Test
    fun anyOrderEndsTheSameEverywhere() {
        repeat(300) { seed ->
            val r = Random(seed)
            val phones = List(3) { Phone(SyncDoc()) }
            phones[0].has = doc()
            var files = listOf(phones[0].sync(emptyList(), 1))
            phones.forEach { p -> p.sync(files, 2) }
            val latest = mutableMapOf<EntryKey, Double?>()
            var now = 10L
            // What a phone read before it was interrupted by another one's sync.
            val read = mutableMapOf<Phone, List<SyncDoc>>()

            fun sync(p: Phone) {
                now += 1
                val seen = read.remove(p) ?: files
                val result = p.sync(seen, now)
                if (listOf(result) != seen) files = files.filterNot { f -> seen.any { it === f } } + result
            }
            repeat(40) {
                val p = phones[r.nextInt(3)]
                now += 1
                when (r.nextInt(5)) {
                    0, 1 -> {
                        // One lifter: they see the phone's latest before changing something.
                        sync(p)
                        now += 1
                        val old = p.has.log.randomOrNull(r)
                        val e =
                            if (old != null && r.nextBoolean()) {
                                old.copy(entry = old.entry.copy(sets = listOf(BackupSet(now.toDouble() / 100, 8, 1))))
                            } else {
                                entry(now.toDouble() / 100, now, date = "2026-12-${10 + r.nextInt(6)}")
                            }
                        p.log(e)
                        latest[e.key] = p.kg(e)
                        sync(p)
                    }
                    2 -> {
                        sync(p)
                        val e = p.has.log.randomOrNull(r) ?: return@repeat
                        p.delete(e)
                        latest[e.key] = null
                        sync(p)
                    }
                    3 -> sync(p)
                    else -> read[p] = files
                }
            }
            read.clear()
            repeat(2) { phones.forEach { p -> sync(p) } }
            assertEquals(1, files.size, "seed $seed")
            for (p in phones) {
                assertEquals(phones[0].has, p.has, "seed $seed")
                assertEquals(
                    latest.filterValues { it != null },
                    p.has.log.associate { it.key to it.entry.sets[0].weightKg },
                    "seed $seed",
                )
            }
        }
    }
}
