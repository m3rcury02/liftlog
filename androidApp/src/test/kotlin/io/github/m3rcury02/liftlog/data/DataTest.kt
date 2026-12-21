package io.github.m3rcury02.liftlog.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.plan.PlanValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataTest {
    private lateinit var db: LiftLogDatabase
    private lateinit var safety: SafetyCopies
    private lateinit var backups: BackupRepository
    private lateinit var plans: PlanRepository
    private lateinit var log: LogRepository
    private val realBackup = File(System.getProperty("liftlog.repoRoot"), "examples/history-backup.json").readText()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        safety = SafetyCopies(File(context.filesDir, "safety-test").also { it.deleteRecursively() })
        backups = BackupRepository(db, safety)
        plans = PlanRepository(db, safety)
        log = LogRepository(db)
        safety.source = { if (db.log().setCount() == 0 && db.plans().count() == 0) null else backups.exportJson() }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun importReal() {
        val p = backups.preview(realBackup)
        assertTrue(p.check.errors.toString(), p.check.ok)
        backups.apply(p.check.backup!!, p.merge!!, now = 1L)
    }

    @Test
    fun realHistoryImportsIntoAnEmptyDatabase() =
        runBlocking {
            importReal()
            val ex = db.exercises().all()
            assertEquals(28, ex.size)
            assertEquals(3, ex.count { it.archived })
            assertEquals(setOf("bench-press", "cable-curl", "hammer-curl"), ex.filter { it.archived }.map { it.id }.toSet())
            assertEquals(53, db.log().entryCount())
            assertEquals(142, db.log().setCount())
            assertEquals(9, db.log().sessionCount())
            assertEquals(1, db.plans().count())
            val current = plans.currentPlan()!!
            assertEquals("backup", current.source)
            assertEquals("3-day full body with antagonist supersets", current.plan.name)
            assertEquals(LocalDate(2026, 9, 28), current.settings.blockStart)
            assertEquals(53, log.history.first().size)
        }

    @Test
    fun importingTwiceAddsNothing() =
        runBlocking {
            importReal()
            val p = backups.preview(realBackup)
            assertTrue(p.merge!!.nothingToAdd)
            assertEquals(53, p.merge!!.duplicates)
            backups.apply(p.check.backup!!, p.merge!!, now = 2L)
            assertEquals(28, db.exercises().count())
            assertEquals(53, db.log().entryCount())
            assertEquals(142, db.log().setCount())
            assertEquals(1, db.plans().count())
        }

    @Test
    fun exportMatchesWhatWasImported() =
        runBlocking {
            importReal()
            val original = BackupCodec.parse(realBackup).backup!!
            val exported = BackupCodec.parse(backups.exportJson())
            assertTrue(exported.errors.toString(), exported.ok)
            val b = exported.backup!!
            assertEquals(original.settings, b.settings)
            assertEquals(original.plan, b.plan)
            assertEquals(original.exercises.sortedBy { it.id }, b.exercises)
            assertEquals(original.log.sortedWith(compareBy({ it.date }, { it.t })), b.log)
        }

    @Test
    fun aSafetyCopyIsWrittenBeforeRiskyOperations() =
        runBlocking {
            importReal()
            val before = safety.list().size
            val p =
                PlanValidator.validateJson(
                    File(System.getProperty("liftlog.repoRoot"), "examples/current-plan.liftplan.json").readText(),
                ).plan!!
            plans.accept(p.copy(name = "Renamed"), "import", now = 5L)
            assertEquals(before + 1, safety.list().size)
            assertTrue(safety.list().first().readText().contains("liftlog-backup/1"))
        }

    @Test
    fun acceptingAPlanArchivesDroppedLiftsAndKeepsTheirHistory() =
        runBlocking {
            importReal()
            val p = plans.currentPlan()!!.plan
            val without =
                p.copy(
                    exercises = p.exercises.filter { it.id != "rdl" },
                    days = p.days.map { d -> d.copy(blocks = d.blocks.filter { b -> b.lifts.none { it.exercise == "rdl" } }) },
                )
            plans.accept(without, "import", now = 9L)
            assertTrue(db.exercises().get("rdl")!!.archived)
            assertEquals(142, db.log().setCount())
            assertEquals(2, db.plans().count())
            assertEquals(1, plans.versions.first().count { it.isCurrent })
            // Bringing it back un-archives it.
            plans.accept(p, "import", now = 10L)
            assertFalse(db.exercises().get("rdl")!!.archived)
        }

    @Test
    fun loggingAndCorrectingSets() =
        runBlocking {
            importReal()
            val d = LocalDate(2026, 12, 1)
            log.saveSet("hack-squat", d, "A", 0, 82.5, 10, null, now = 1000, planVersionId = plans.currentPlan()!!.versionId)
            log.saveSet("hack-squat", d, "A", 1, 82.5, 9, 1, now = 2000, planVersionId = null)
            var s = log.historyNow().last { it.exerciseId == "hack-squat" }
            assertEquals(d, s.date)
            assertEquals(listOf(10, 9), s.reps)
            assertEquals(2000, s.t)
            // A correction keeps the set's time.
            log.saveSet("hack-squat", d, "A", 0, 82.5, 11, null, now = 5000, planVersionId = null)
            s = log.historyNow().last { it.exerciseId == "hack-squat" }
            assertEquals(listOf(11, 9), s.reps)
            assertEquals(2000, s.t)
            val planId = plans.currentPlan()!!.id
            val session = db.log().session("2026-12-01", "A", planId)
            assertNotNull(session!!.planVersionId)
            log.deleteEntry("hack-squat", d, "A")
            assertEquals(null, db.log().session("2026-12-01", "A", planId))
            assertEquals(142, db.log().setCount())
        }

    @Test
    fun clashesKeepThePhonesEntry() =
        runBlocking {
            importReal()
            val d = LocalDate(2026, 10, 13)
            log.replaceEntry("hack-squat", d, "A", listOf(Triple(50.0, 12, null), Triple(50.0, 12, null), Triple(50.0, 12, null)), now = 1)
            val p = backups.preview(realBackup)
            assertEquals(1, p.merge!!.clashes.size)
            backups.apply(p.check.backup!!, p.merge!!, now = 3)
            assertEquals(listOf(12, 12, 12), log.historyNow().first { it.exerciseId == "hack-squat" && it.date == d }.reps)
        }
}
