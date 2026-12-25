package io.github.m3rcury02.liftlog.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import io.github.m3rcury02.liftlog.sync.SyncDoc
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Merging with Google Drive on real databases (DECISIONS P87). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncDataTest {
    private class Phone(context: Context, name: String) {
        val db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        private val dir = File(context.filesDir, "sync-$name").also { it.deleteRecursively() }
        val safety = SafetyCopies(File(dir, "safety"))
        val backups = BackupRepository(db, safety)
        val plans = PlanRepository(db, safety)
        val log = LogRepository(db)
        val settings = SettingsRepository(db)
        val note = File(dir, "last.json")
        val sync = SyncRepository(db, safety, note)

        init {
            safety.source = { backups.exportJson() }
        }

        suspend fun import(text: String, now: Long = 50) {
            val p = backups.preview(text)
            backups.apply(p.check.backup!!, p.merge!!, now)
        }

        /** Everything on the phone, without the times only this phone has. */
        suspend fun content(): SyncDoc =
            sync.phone().let { d ->
                d.copy(
                    plans = d.plans.map { it.copy(changed = 0) }.sortedBy { it.id },
                    exercises = d.exercises.sortedBy { it.exercise.id },
                    log = d.log.sortedBy { it.key.toString() },
                )
            }

        suspend fun safetyCopies() = safety.list().count { "before-sync" in it.name }
    }

    private lateinit var a: Phone
    private lateinit var b: Phone
    private val today = LocalDate(2026, 12, 25)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        a = Phone(context, "a")
        b = Phone(context, "b")
    }

    @After
    fun tearDown() {
        a.db.close()
        b.db.close()
    }

    @Test
    fun aNewPhoneGetsTheRealHistoryAndEveryPlan() =
        runBlocking {
            a.import(TestPlans.realBackup)
            a.plans.addPlan(TestPlans.travel, "import", now = 100, use = false)
            a.settings.save(ProgramSettings(LocalDate(2026, 12, 7), LocalDate(2026, 12, 21)))
            val drive = a.sync.merge(emptyList(), 1_000)
            assertEquals(142, drive.log.sumOf { it.entry.sets.size })
            assertEquals(drive, b.sync.merge(listOf(drive), 2_000))
            assertEquals(a.content(), b.content())
            assertEquals(a.log.historyNow().map { it.copy(planId = null) }, b.log.historyNow().map { it.copy(planId = null) })
            assertEquals(a.settings.now(), b.settings.now())
            assertEquals(a.db.exercises().all().sortedBy { it.id }, b.db.exercises().all().sortedBy { it.id })
            // Nothing changed since: nothing to upload, and nothing was at risk.
            assertEquals(drive, a.sync.merge(listOf(drive), 3_000))
            assertEquals(drive, b.sync.merge(listOf(drive), 4_000))
            assertEquals(0, a.safetyCopies() + b.safetyCopies())
        }

    @Test
    fun aWorkoutACorrectionAndADeletionTravelBothWays() =
        runBlocking {
            a.import(TestPlans.realBackup)
            var drive = b.sync.merge(listOf(a.sync.merge(emptyList(), 1_000)), 2_000)
            val old = b.log.historyNow().first()
            b.log.deleteEntry(old.exerciseId, old.date, old.dayId)
            b.log.saveSet("hack-squat", today, "A", 0, 100.0, 8, 1, now = 2_100, planVersionId = null)
            b.log.saveSet("hack-squat", today, "A", 1, 100.0, 7, 1, now = 2_200, planVersionId = null)
            drive = a.sync.merge(listOf(b.sync.merge(listOf(drive), 3_000)), 4_000)
            assertEquals(b.content(), a.content())
            assertEquals(1, a.safetyCopies()) // an entry was taken out here
            assertFalse(a.log.historyNow().any { it.exerciseId == old.exerciseId && it.date == old.date })

            a.log.saveSet("hack-squat", today, "A", 0, 102.5, 8, 1, now = 4_100, planVersionId = null)
            b.sync.merge(listOf(a.sync.merge(listOf(drive), 5_000)), 6_000)
            assertEquals(a.content(), b.content())
            assertEquals(102.5, b.log.historyNow().last().sets[0].weightKg, 0.0)
        }

    @Test
    fun aPlansChangesTravelAndItsOldVersionStays() =
        runBlocking {
            a.import(TestPlans.realBackup)
            var drive = b.sync.merge(listOf(a.sync.merge(emptyList(), 1_000)), 2_000)
            val plan = b.plans.currentPlan()!!
            b.plans.saveEdit(plan.plan.copy(name = "Winter"), mapOf("hack-squat" to setOf("reps")), now = 2_100)
            val travel = b.plans.addPlan(TestPlans.travel, "import", now = 2_200, use = true)
            b.plans.setRemoved(plan.id, true)
            drive = b.sync.merge(listOf(drive), 3_000)
            a.sync.merge(listOf(drive), 4_000)
            assertEquals(b.content(), a.content())
            assertEquals("Travel", a.plans.currentPlan()!!.plan.name)
            assertEquals(b.plans.allNow().first { it.id == travel }.createdAt, a.plans.currentPlan()!!.createdAt)
            assertEquals(3, a.db.plans().count()) // the gym plan's two versions, and Travel
            assertEquals(b.db.exercises().all().sortedBy { it.id }, a.db.exercises().all().sortedBy { it.id })
            // Settled: the next syncs change nothing.
            assertEquals(drive, a.sync.merge(listOf(drive), 5_000))
            assertEquals(drive, b.sync.merge(listOf(drive), 6_000))
        }

    @Test
    fun aPhoneThatImportedTheBackupBeforeSigningInHasNothingTwice() =
        runBlocking {
            a.import(TestPlans.realBackup, now = 50)
            val drive = a.sync.merge(emptyList(), 1_000)
            b.import(TestPlans.realBackup, now = 900) // the same plan, under another id
            b.log.saveSet("hack-squat", today, "A", 0, 100.0, 8, 1, now = 950, planVersionId = null)
            val now = b.sync.merge(listOf(drive), 2_000)
            assertEquals(1, b.plans.allNow().size)
            assertEquals(143, b.db.log().setCount())
            assertEquals(1, now.plans.size)
            a.sync.merge(listOf(now), 3_000)
            assertEquals(a.content(), b.content())
        }

    @Test
    fun historyWithoutAPlanJoinsTheFirstPlan() =
        runBlocking {
            a.import(TestPlans.realBackup)
            val drive = a.sync.merge(emptyList(), 1_000)
            b.db.exercises().insertIfNew(a.db.exercises().all())
            b.log.saveSet("hack-squat", LocalDate(2026, 1, 5), "A", 0, 60.0, 8, 1, now = 10, planVersionId = null)
            a.sync.merge(listOf(b.sync.merge(listOf(drive), 2_000)), 3_000)
            assertEquals(143, b.db.log().setCount())
            assertEquals(a.content(), b.content())
        }

    @Test
    fun aDamagedNoteOfTheLastSyncLosesNothing() =
        runBlocking {
            a.import(TestPlans.realBackup)
            val drive = a.sync.merge(emptyList(), 1_000)
            a.note.writeText(a.note.readText().take(500))
            assertEquals(drive, a.sync.merge(listOf(drive), 2_000))
            assertEquals(142, a.db.log().setCount())
            assertTrue(a.note.length() > 500)
        }
}
