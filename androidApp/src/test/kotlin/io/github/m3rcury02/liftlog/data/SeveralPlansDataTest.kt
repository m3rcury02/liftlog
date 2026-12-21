package io.github.m3rcury02.liftlog.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Several plans in the database and in backups (DECISIONS P72, P74). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SeveralPlansDataTest {
    private class Phone(context: Context, name: String) {
        val db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        val safety = SafetyCopies(File(context.filesDir, "safety-$name").also { it.deleteRecursively() })
        val backups = BackupRepository(db, safety)
        val plans = PlanRepository(db, safety)
        val log = LogRepository(db)
        val settings = SettingsRepository(db)

        init {
            safety.source = { backups.exportJson() }
        }

        suspend fun import(text: String, now: Long = 50) {
            val p = backups.preview(text)
            assertTrue(p.check.errors.toString(), p.check.ok)
            backups.apply(p.check.backup!!, p.merge!!, now)
        }

        suspend fun archived() = db.exercises().all().filter { it.archived }.map { it.id }.toSet()

        suspend fun active() = plans.currentPlan()!!
    }

    private lateinit var phone: Phone
    private lateinit var other: Phone
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        phone = Phone(context, "a")
        other = Phone(context, "b")
    }

    @After
    fun tearDown() {
        phone.db.close()
        other.db.close()
    }

    @Test
    fun aPlanForLaterChangesNothingUntilItsUsed() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val gym = phone.active()
            val travel = phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = false)
            assertEquals(gym, phone.active())
            assertEquals(listOf(gym.id, travel), phone.plans.allNow().map { it.id })
            // Its new lift is known, and bench press, a past lift until now, is in a plan again.
            assertEquals(setOf("cable-curl", "hammer-curl"), phone.archived())
            // The lift both have is still described as in the plan in use.
            assertEquals("Hack squat", phone.db.exercises().get("hack-squat")!!.name)

            phone.plans.switchTo(travel)
            assertEquals(TestPlans.travel, phone.active().plan)
            assertEquals("Squat machine", phone.db.exercises().get("hack-squat")!!.name)
            assertEquals(setOf("cable-curl", "hammer-curl"), phone.archived()) // the gym plan's lifts aren't past lifts
            assertEquals(142, phone.db.log().setCount())
        }

    @Test
    fun eachPlanHasItsOwnDatesHandEditsAndVersions() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val gym = phone.active()
            phone.plans.saveEdit(gym.plan.copy(notes = "Edited"), mapOf("hack-squat" to setOf("A.sets")), now = 90)
            val travel = phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = true)
            assertEquals(ProgramSettings(), phone.settings.now())
            assertTrue(phone.plans.userEdited().isEmpty())
            assertEquals(1, phone.plans.versions.first().size)

            phone.settings.save(ProgramSettings(LocalDate(2026, 12, 7), null))
            phone.plans.accept(TestPlans.travel.copy(name = "Hotel"), "import", now = 110)
            assertEquals(2, phone.plans.versions.first().size)

            phone.plans.switchTo(gym.id)
            assertEquals(LocalDate(2026, 9, 28), phone.settings.now().blockStart)
            assertEquals(mapOf("hack-squat" to setOf("A.sets")), phone.plans.userEdited())
            assertEquals("Edited", phone.active().plan.notes)
            assertEquals(2, phone.plans.versions.first().size)

            // Starting a plan's cycle again also ends its early easy week.
            phone.plans.switchTo(travel, startCycle = LocalDate(2027, 1, 4))
            assertEquals(ProgramSettings(LocalDate(2027, 1, 4), null), phone.settings.now())
            assertEquals("Hotel", phone.active().plan.name)
        }

    @Test
    fun theSameDayLetterOnTwoPlansIsTwoSessions() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val gym = phone.active().id
            val d = LocalDate(2026, 12, 1)
            phone.log.saveSet("hack-squat", d, "A", 0, 80.0, 8, null, now = 1000, planVersionId = null)
            val travel = phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = true)
            phone.log.saveSet("push-up", d, "A", 0, 0.0, 20, null, now = 2000, planVersionId = null)
            val today = phone.log.historyNow().filter { it.date == d }
            assertEquals(mapOf("hack-squat" to gym, "push-up" to travel), today.associate { it.exerciseId to it.planId })

            // A correction reaches the session of the plan it was done under.
            phone.log.saveSet("hack-squat", d, "A", 0, 82.5, 8, null, now = 3000, planVersionId = null, planId = gym)
            phone.log.deleteEntry("push-up", d, "A", travel)
            assertEquals(listOf(82.5), phone.log.historyNow().filter { it.date == d }.map { it.workingWeight })
        }

    @Test
    fun removingAPlanDeletesNothing() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val gym = phone.active().id
            phone.plans.setRemoved(gym, true)
            assertFalse("the plan in use stays", phone.active().removed)

            phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = true)
            phone.plans.setRemoved(gym, true)
            assertTrue(phone.plans.allNow().first { it.id == gym }.removed)
            assertTrue("rdl" in phone.archived())
            assertFalse("hack-squat" in phone.archived()) // the travel plan has it too
            assertEquals(142, phone.db.log().setCount())
            assertEquals(2, phone.db.plans().count())

            phone.plans.setRemoved(gym, false)
            assertFalse("rdl" in phone.archived())
            assertEquals(2, phone.plans.allNow().count { !it.removed })
        }

    @Test
    fun renamingIsANewVersionOfThatPlanOnly() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val travel = phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = false)
            phone.plans.rename(travel, TestPlans.travel.copy(name = "Hotel gym"), now = 120)
            assertEquals("Hotel gym", phone.plans.allNow().first { it.id == travel }.plan.name)
            assertEquals("rename", phone.plans.allNow().first { it.id == travel }.source)
            assertEquals(1, phone.plans.versions.first().size) // the plan in use has no new version
            assertEquals("Hack squat", phone.db.exercises().get("hack-squat")!!.name)
        }

    @Test
    fun aBackupBringsEveryPlanToAnotherPhone() =
        runBlocking {
            phone.import(TestPlans.realBackup)
            val gym = phone.active()
            val d = LocalDate(2026, 12, 1)
            val travel =
                phone.plans.addPlan(TestPlans.travel, "import", now = 100, use = true, settings = ProgramSettings(LocalDate(2026, 11, 30)))
            phone.log.saveSet("push-up", d, "A", 0, 0.0, 20, null, now = 2000, planVersionId = null)
            val old = phone.plans.addPlan(TestPlans.travel.copy(name = "Old"), "import", now = 100, use = false)
            phone.plans.setRemoved(old, true)

            val text = phone.backups.exportJson()
            assertTrue(Backup.FORMAT_PLANS in text)
            other.import(text)
            assertEquals(BackupCodec.parse(text).backup!!.copy(exportedAt = null), other.backups.export().copy(exportedAt = null))
            assertEquals(TestPlans.travel, other.active().plan)
            assertEquals(LocalDate(2026, 11, 30), other.active().settings.blockStart)
            val gymThere = other.plans.allNow().first { it.createdAt == gym.createdAt }
            assertEquals(gym.plan to gym.settings, gymThere.plan to gymThere.settings)
            assertEquals(53, other.log.historyNow().count { it.planId == gymThere.id })
            assertEquals(other.active().id, other.log.historyNow().last { it.date == d }.planId)
            assertEquals(phone.archived(), other.archived())

            // Again: nothing to add.
            val again = other.backups.preview(text)
            assertTrue(again.merge!!.nothingToAdd)
            assertTrue(again.merge!!.clashes.isEmpty())
            assertEquals(travel, phone.active().id)
        }

    @Test
    fun anOldBackupsHistoryGoesToThePlanWithItsName() =
        runBlocking {
            // The phone uses the travel plan; the gym plan is there without its history.
            phone.plans.accept(TestPlans.travel, "import", now = 10)
            val gym = phone.plans.addPlan(BackupCodec.parse(TestPlans.realBackup).backup!!.plan!!, "import", now = 20, use = false)
            phone.import(TestPlans.realBackup)
            assertEquals(setOf<Long?>(gym), phone.log.historyNow().map { it.planId }.toSet())
            assertEquals(TestPlans.travel, phone.active().plan)
        }

    @Test
    fun theFirstPlanTakesOverWhatWasThereBeforeIt() =
        runBlocking {
            phone.import(BackupCodec.encode(BackupCodec.parse(TestPlans.realBackup).backup!!.copy(plan = null)))
            assertNull(phone.plans.currentPlan())
            assertEquals(LocalDate(2026, 9, 28), phone.settings.now().blockStart)
            assertEquals(setOf(null), phone.log.historyNow().map { it.planId }.toSet())

            phone.plans.accept(TestPlans.travel, "import", now = 10)
            val first = phone.active()
            assertEquals(LocalDate(2026, 9, 28), first.settings.blockStart)
            assertEquals(setOf<Long?>(first.id), phone.log.historyNow().map { it.planId }.toSet())
            // The next one starts without dates.
            phone.plans.addPlan(TestPlans.travel.copy(name = "Second"), "import", now = 20, use = true)
            assertEquals(ProgramSettings(), phone.settings.now())
        }
}
