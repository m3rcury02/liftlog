package io.github.m3rcury02.liftlog.sync

import android.app.job.JobScheduler
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.data.BackupRepository
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.LogRepository
import io.github.m3rcury02.liftlog.data.PlanRepository
import io.github.m3rcury02.liftlog.data.SafetyCopies
import io.github.m3rcury02.liftlog.data.SyncRepository
import io.github.m3rcury02.liftlog.data.TestPlans
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Signing in, syncing and what happens when something goes wrong (DECISIONS P87). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncManagerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val drive = FakeDrive()
    private var time = 1_000L
    private val phones = mutableListOf<Phone>()
    private lateinit var a: Phone
    private lateinit var b: Phone

    private inner class Phone(name: String) {
        val db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        private val dir = File(context.filesDir, "manager-$name").also { it.deleteRecursively() }
        private val safety = SafetyCopies(File(dir, "safety"))
        val backups = BackupRepository(db, safety)
        val plans = PlanRepository(db, safety)
        val log = LogRepository(db)
        val google = FakeGoogle()

        // Each phone has its own preferences.
        private val own =
            object : android.content.ContextWrapper(context) {
                override fun getSharedPreferences(n: String, mode: Int) = context.getSharedPreferences("$n-$name", mode)
            }
        val note = File(dir, "last.json")
        val sync = SyncManager(own, { SyncRepository(db, safety, note) }, google, drive, clock = { ++time })

        init {
            safety.source = { backups.exportJson() }
            phones += this
        }

        suspend fun import() {
            val p = backups.preview(TestPlans.realBackup)
            backups.apply(p.check.backup!!, p.merge!!, 50)
        }

        suspend fun signIn() = sync.signIn(Access.Granted("token-1")).join()

        suspend fun set(day: Int, kg: Double) =
            log.saveSet("hack-squat", LocalDate(2026, 12, day), "A", 0, kg, 8, 1, now = ++time, planVersionId = null)

        suspend fun sets() = db.log().setCount()
    }

    @Before
    fun setUp() {
        a = Phone("a")
        b = Phone("b")
    }

    @After
    fun tearDown() = phones.forEach { it.db.close() }

    @Test
    fun nothingHappensBeforeSigningIn() =
        runBlocking {
            a.import()
            drive.before = { error("Drive was used") }
            a.sync.opened()
            a.sync.left()
            assertTrue(a.sync.sync())
            assertTrue(a.google.asked.isEmpty())
            assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
        }

    @Test
    fun signingInBacksUpAndANewPhoneGetsItAll() =
        runBlocking {
            a.import()
            a.signIn()
            assertEquals("lifter@example.com", a.sync.state.value.account)
            assertNotNull(a.sync.state.value.lastSync)
            assertNull(a.sync.state.value.problem)
            b.signIn()
            assertEquals(142, b.sets())
            assertEquals(1, drive.uploads) // the new phone had nothing to add
            // A later sync asks for the same account, not for a choice.
            a.sync.sync()
            assertEquals(listOf<String?>("lifter@example.com"), a.google.asked.distinct())
            assertEquals(1, drive.uploads)
        }

    @Test
    fun anEmptyPhoneDoesNotMakeAnEmptyCopy() =
        runBlocking {
            a.signIn()
            assertTrue(drive.files.isEmpty())
            assertNull(a.sync.state.value.problem)
        }

    @Test
    fun twoPhonesUploadingAtOnceLoseNothing() =
        runBlocking {
            a.import()
            a.signIn()
            b.signIn()
            a.set(20, 100.0)
            b.set(21, 105.0)
            // B syncs from start to end just before A's upload.
            drive.before = { call ->
                if (call == "add") {
                    drive.before = {}
                    b.sync.sync()
                }
            }
            a.sync.sync()
            assertEquals(2, drive.files.size)
            b.sync.sync()
            assertEquals(1, drive.files.size)
            a.sync.sync()
            assertEquals(144, a.sets())
            assertEquals(144, b.sets())
        }

    @Test
    fun aFileReplacedWhileReadingIsLookedUpAgain() =
        runBlocking {
            a.import()
            a.signIn()
            b.signIn()
            b.set(21, 105.0)
            drive.before = { call ->
                if (call == "read") {
                    drive.before = {}
                    b.sync.sync()
                }
            }
            a.sync.sync()
            assertEquals(143, a.sets())
            assertEquals(1, drive.files.size)
        }

    @Test
    fun anInterruptedUploadIsMadeUpForNextTime() =
        runBlocking {
            a.import()
            a.signIn()
            b.signIn()
            a.set(20, 100.0)
            val before = drive.files.toMap()
            drive.before = { if (it == "add") throw SyncException(SyncProblem.OFFLINE) }
            assertFalse(a.sync.sync()) // worth trying again
            assertEquals(before.keys, drive.files.keys)
            assertEquals(SyncProblem.OFFLINE, a.sync.state.value.problem)
            assertFalse(a.sync.state.value.needsAttention(time)) // being offline for a moment is normal
            assertTrue(a.sync.state.value.needsAttention(time + 4 * 24 * 60 * 60 * 1000L))
            drive.before = { if (it == "delete") throw SyncException(SyncProblem.OFFLINE) }
            a.sync.sync()
            assertEquals(2, drive.files.size) // the new copy is there, the old one not yet gone
            drive.before = {}
            b.sync.sync()
            assertEquals(143, b.sets())
            assertEquals(1, drive.files.size)
        }

    @Test
    fun aCopyThatCannotBeReadIsLeftAlone() =
        runBlocking {
            a.import()
            a.signIn()
            val good = drive.files.values.single()
            val newer = SyncCodec.encode(drive.doc()).replace("liftlog-sync/1", "liftlog-sync/9")
            val packed =
                java.io.ByteArrayOutputStream().also { o ->
                    java.util.zip.GZIPOutputStream(o).use { it.write(newer.toByteArray()) }
                }
            a.set(20, 100.0)
            val cases =
                mapOf(
                    good.copyOf(300) to SyncProblem.DAMAGED,
                    ByteArray(0) to SyncProblem.DAMAGED,
                    packed.toByteArray() to SyncProblem.NEWER,
                )
            for ((bad, problem) in cases) {
                drive.files.clear()
                drive.files["bad"] = bad
                assertTrue(a.sync.sync()) // trying again by itself wouldn't help
                assertEquals(problem, a.sync.state.value.problem)
                assertTrue(a.sync.state.value.needsAttention(time))
                assertEquals(setOf("bad"), drive.files.keys)
                assertEquals(143, a.sets())
            }
        }

    @Test
    fun anOldTokenIsReplacedOnce() =
        runBlocking {
            a.import()
            a.signIn()
            var token = 1
            a.google.next = { Access.Granted("token-${token++}") }
            drive.before = { if (a.google.dropped.isEmpty()) throw TokenExpired() }
            a.sync.sync()
            assertNull(a.sync.state.value.problem)
            assertEquals(listOf("token-1"), a.google.dropped)
            drive.before = { throw TokenExpired() }
            a.sync.sync()
            assertEquals(SyncProblem.SIGN_IN, a.sync.state.value.problem)
        }

    @Test
    fun signingOutStopsAndSigningInAgainRemembersDeletions() =
        runBlocking {
            a.import()
            a.signIn()
            b.signIn()
            a.sync.left()
            assertEquals(1, context.getSystemService(JobScheduler::class.java).allPendingJobs.size)
            a.sync.signOut()
            assertTrue(context.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
            assertEquals(SyncState(), a.sync.state.value)
            val e = a.log.historyNow().first()
            a.log.deleteEntry(e.exerciseId, e.date, e.dayId)
            a.sync.sync()
            assertEquals(1, drive.uploads)
            a.signIn()
            b.sync.sync()
            assertEquals(142 - e.sets.size, b.sets())
        }

    @Test
    fun deletingTheCopySignsOutAndKeepsThePhonesLog() =
        runBlocking {
            a.import()
            a.signIn()
            a.sync.deleteCopy().join()
            assertTrue(drive.files.isEmpty())
            assertNull(a.sync.state.value.account)
            assertFalse(a.note.exists())
            assertEquals(142, a.sets())
            a.signIn()
            assertEquals(142, drive.doc().log.sumOf { it.entry.sets.size })
        }

    @Test
    fun aSyncWaitingBehindTheDeletionDoesNotPutTheCopyBack() =
        runBlocking {
            a.import()
            a.signIn()
            var waiting: Job? = null
            drive.before = {
                if (it == "delete" && waiting == null) {
                    waiting = a.sync.syncNow()
                    delay(200) // it has seen that someone is signed in, and waits for its turn
                }
            }
            a.sync.deleteCopy().join()
            waiting!!.join()
            assertTrue(drive.files.isEmpty())
            assertEquals(1, drive.uploads)
            assertEquals(SyncState(), a.sync.state.value)
        }

    @Test
    fun signingOutDuringASyncLeavesNoMessageBehind() =
        runBlocking {
            a.signIn()
            drive.before = {
                a.sync.signOut()
                throw SyncException(SyncProblem.OFFLINE)
            }
            a.sync.sync()
            assertEquals(SyncState(), a.sync.state.value)
        }

    @Test
    fun aFailedDeletionSaysSoAndStaysSignedIn() =
        runBlocking {
            a.import()
            a.signIn()
            drive.before = { if (it == "delete") throw SyncException(SyncProblem.OFFLINE) }
            a.sync.deleteCopy().join()
            assertNotNull(a.sync.state.value.account)
            assertEquals(SyncProblem.OFFLINE, a.sync.state.value.problem)
        }

    @Test
    fun theSignInIsRememberedAndAFailedOneIsNot() =
        runBlocking {
            a.sync.signIn(Access.Failed(SyncProblem.NOT_SET_UP)).join()
            assertEquals(SyncState(problem = SyncProblem.NOT_SET_UP), a.sync.state.value)
            a.sync.signIn(Access.Cancelled).join()
            assertNull(a.sync.state.value.account)
            a.import()
            a.signIn()
            val again = Phone("a")
            assertEquals("lifter@example.com", again.sync.state.value.account)
            assertNotNull(again.sync.state.value.lastSync)
        }
}
