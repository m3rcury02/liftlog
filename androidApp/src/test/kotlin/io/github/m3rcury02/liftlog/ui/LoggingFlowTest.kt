package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class LoggingFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: WorkoutViewModel
    private var clock = 1_800_000_000_000L
    private val planFile = File(System.getProperty("liftlog.repoRoot"), "examples/current-plan.liftplan.json")
    private val plan = PlanValidator.validateJson(planFile.readText()).plan!!

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
        runBlocking { container.plans.accept(plan, "import", now = 1) }
        vm = WorkoutViewModel(container, todayProvider = { LocalDate(2026, 12, 1) }, now = ::tick)
    }

    private fun tick(): Long {
        clock += 1000
        return clock
    }

    @After
    fun tearDown() {
        container.timer.skip()
        db.close()
    }

    /**
     * Wait for [cond], moving Compose's virtual clock and idling the main looper while giving
     * Room's real background threads time to deliver.
     */
    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + WAIT
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting" }
            compose.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            Thread.sleep(10)
        }
    }

    private fun show(dark: Boolean = false) {
        compose.setContent { LiftLogTheme(dark = dark) { WorkoutShell(container, vm) {} } }
        waitFor { vm.data.value?.plan != null }
        compose.onNodeWithTag("tab-A").performClick()
    }

    /** Type weight and reps into the open lift's next set and tap Done. Returns the lift's label. */
    private fun logNextSet(counts: MutableMap<String, Int>): String {
        val id = vm.openLift!!
        val n = counts.getOrDefault(id, 0)
        compose.onNodeWithTag("weight-$id").performScrollTo().performTextReplacement("50")
        compose.onNodeWithTag("reps-$id-$n").performScrollTo().performTextReplacement("10")
        compose.onNodeWithTag("done-$id-$n").performScrollTo().performClick()
        compose.waitForIdle()
        counts[id] = n + 1
        return Order.labelOf(plan.day("A")!!, id)
    }

    @Test
    fun supersetRunsOneATwoA() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        val counts = mutableMapOf<String, Int>()
        val order = mutableListOf<String>()
        repeat(6) { order += logNextSet(counts) }
        order += Order.labelOf(plan.day("A")!!, vm.openLift!!) // where the cursor went after the 6th set
        assertEquals(listOf("1a", "1b", "1a", "1b", "1a", "1b", "2a"), order)

        // Each Done started the rest timer, with the next set as "up next".
        val t = container.timer.state.value
        assertNotNull(t)
        assertEquals("Incline DB press · set 1", t!!.upNext)
        assertEquals(75, t.totalSec) // the calf raise's rest_after_sec
        compose.onNodeWithTag("rest-bar").assertExists()

        // All six sets are in the database, under Day A.
        waitFor { runBlocking { container.log.historyNow() }.sumOf { it.sets.size } == 6 }
        val saved = runBlocking { container.log.historyNow() }
        assertEquals(setOf("A"), saved.map { it.dayId }.toSet())
        compose.onNodeWithTag("sets-done").assertTextContains("6 of 22 sets done today", substring = true)
    }

    /** DECISIONS P73: skip a lift today; Up next and the rest bar move on; Undo or logging a set brings it back. */
    @Test
    fun skippingALiftMovesOnAndUndoBringsItBack() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        val counts = mutableMapOf<String, Int>()
        logNextSet(counts) // 1a, cursor on 1b (calf raise)
        assertEquals("standing-calf-raise", vm.openLift)
        assertEquals("Standing calf raise · set 1", container.timer.state.value!!.upNext)

        compose.onNodeWithTag("skip-standing-calf-raise").performScrollTo().performClick()
        compose.waitForIdle()
        // The superset carries on with the hack squat alone; the rest bar says so too.
        assertEquals("hack-squat", vm.openLift)
        assertEquals("Hack squat · set 2", container.timer.state.value!!.upNext)
        compose.onNodeWithText("Skipped today").assertExists()
        compose.onNodeWithTag("sets-done").assertTextContains("1 of 19 sets done today", substring = true)
        assertEquals(setOf("A|standing-calf-raise"), container.prefs.skipped("2026-12-01"))
        assertTrue(container.prefs.skipped("2026-12-02").isEmpty()) // gone the next day

        // Undo from the skipped lift's banner.
        compose.onNodeWithTag("lift-standing-calf-raise").performScrollTo().performClick()
        compose.onNodeWithTag("unskip-standing-calf-raise").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Skipped today").assertDoesNotExist()
        compose.onNodeWithTag("sets-done").assertTextContains("1 of 22 sets done today", substring = true)

        // Skip again, then log a set of it anyway: that un-skips it.
        compose.onNodeWithTag("skip-standing-calf-raise").performScrollTo().performClick()
        compose.waitForIdle()
        vm.openLift = "standing-calf-raise"
        compose.waitForIdle()
        logNextSet(counts)
        assertTrue(container.prefs.skipped("2026-12-01").isEmpty())
    }

    /** DECISIONS P75: after 6 workouts without a backup, a finished day offers one; "Not now" waits a week. */
    @Test
    fun aFinishedDayRemindsToBackUp() {
        val today = LocalDate(2026, 12, 1)
        runBlocking {
            (1..6).forEach { i ->
                container.log.saveSet(
                    "hack-squat",
                    LocalDate.fromEpochDays(today.toEpochDays() - 2 * i),
                    "A",
                    0,
                    50.0,
                    10,
                    null,
                    i.toLong(),
                    null,
                )
            }
            (0..2).forEach { container.log.saveSet("hack-squat", today, "A", it, 50.0, 10, null, 100L + it, null) }
        }
        // Everything else on day A skipped, so the day is finished.
        container.prefs.setSkipped("2026-12-01", plan.day("A")!!.lifts.map { "A|${it.exercise}" }.filter { it != "A|hack-squat" }.toSet())
        vm = WorkoutViewModel(container, todayProvider = { today }, now = ::tick)
        show()
        waitFor { vm.data.value?.history?.size == 7 }
        compose.onNodeWithTag("backup-reminder").assertExists()
        compose.onNodeWithText("Your last 7 workouts are only on this phone", substring = true).assertExists()
        compose.onNodeWithTag("backup-later").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup-reminder").assertDoesNotExist()
        assertEquals("2026-12-08", container.prefs.backupReminderSnoozedUntil)
    }

    @Test
    fun correctingASavedSetDoesNotRestartTheTimer() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        val counts = mutableMapOf<String, Int>()
        logNextSet(counts)
        val end = container.timer.state.value!!.endAtMs
        waitFor { runBlocking { container.log.historyNow() }.isNotEmpty() }
        // Back to the hack squat and tap its saved set.
        compose.onNodeWithTag("lift-hack-squat").performScrollTo().performClick()
        if (vm.openLift != "hack-squat") compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("done-hack-squat-0").performScrollTo().performClick()
        assertNotNull(vm.correction)
        vm.saveCorrection(vm.correction!!.copy(reps = "12"))
        waitFor { runBlocking { container.log.historyNow() }.firstOrNull { it.exerciseId == "hack-squat" }?.reps == listOf(12) }
        assertEquals(end, container.timer.state.value!!.endAtMs)
    }

    @Test
    fun missingWeightIsExplained() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("reps-hack-squat-0").performScrollTo().performTextReplacement("8")
        compose.onNodeWithTag("done-hack-squat-0").performScrollTo().performClick()
        compose.onNodeWithText("Enter the weight you used first.").assertExists()
        assertEquals(null, container.timer.state.value)
    }

    /** DECISIONS P64: reps start at the aim (first time: the bottom of the range), so Done alone logs it. */
    @Test
    fun oneTapLogsThePrefilledReps() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("weight-hack-squat").performScrollTo().performTextReplacement("50")
        compose.onNodeWithTag("reps-hack-squat-0").assertTextContains("6") // hack squat: 6–10 reps
        compose.onNodeWithTag("done-hack-squat-0").performScrollTo().performClick()
        waitFor { runBlocking { container.log.historyNow() }.isNotEmpty() }
        assertEquals(listOf(6), runBlocking { container.log.historyNow() }.single().reps)
        assertNotNull(container.timer.state.value)

        // Set 2 of the hack squat: the stepper adds a rep, Done saves 7.
        compose.onNodeWithTag("lift-hack-squat").performScrollTo().performClick()
        if (vm.openLift != "hack-squat") compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithContentDescription("One rep more").performScrollTo().performClick()
        compose.onNodeWithTag("reps-hack-squat-1").assertTextContains("7")
        compose.onNodeWithTag("done-hack-squat-1").performScrollTo().performClick()
        waitFor { runBlocking { container.log.historyNow() }.single().reps == listOf(6, 7) }
    }

    /** Reps spare (RIR) is asked for only with "Track effort" on, or once the history has some. */
    @Test
    fun repsSpareOnlyWhenTrackingEffort() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("reps-hack-squat-0").assertExists()
        compose.onNodeWithTag("rir-hack-squat-0").assertDoesNotExist()
        assertFalse(vm.trackEffort())
        container.prefs.trackEffort = true
        compose.onNodeWithTag("lift-hack-squat").performClick() // close and open again to re-read the setting
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("rir-hack-squat-0").assertExists()
        container.prefs.trackEffort = null
    }

    @Test
    fun darkThemeRenders() {
        show(dark = true)
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("weight-hack-squat").assertExists()
    }

    private fun allNodes(): List<SemanticsNode> =
        compose.onAllNodesCompat(SemanticsMatcher("any") { true })

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun nothingOverflowsAt320dp() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.waitForIdle()
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val wide = allNodes().filter { it.boundsInRoot.right > width + 1f || it.boundsInRoot.left < -1f }
        assertTrue("Nodes wider than 320 dp: ${wide.map { it.config }}", wide.isEmpty())
    }
}

/** Cold Robolectric sandboxes (first test, new qualifiers) take several seconds to start. */
private const val WAIT = 30_000L

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesCompat(m: SemanticsMatcher): List<SemanticsNode> =
    onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes()
