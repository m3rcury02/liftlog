package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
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
import org.robolectric.annotation.GraphicsMode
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
        compose.setContent { LiftLogTheme(dark = dark) { AppRoot(container, vm = vm) } }
        waitFor { vm.data.value?.plan != null }
        compose.onNodeWithTag("tab-A").performClick()
    }

    /** Type weight and reps into the open lift's next set and tap Done. Returns the lift's label. */
    private fun logNextSet(counts: MutableMap<String, Int>): String {
        val id = vm.openLift!!
        val n = counts.getOrDefault(id, 0)
        compose.onNodeWithTag("weight-$id").performScrollTo().performTextReplacement("50")
        compose.onNodeWithTag("reps-$id-$n").performScrollTo().performTextReplacement("10")
        compose.onNodeWithTag("done-$id-$n").performClick() // always on screen: no scrolling to it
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
        compose.onNodeWithTag("lift-back").performClick()
        compose.onNodeWithTag("sets-done").assertTextContains("6 of 22 sets done today", substring = true)
    }

    @Test
    fun correctingASavedSetDoesNotRestartTheTimer() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        val counts = mutableMapOf<String, Int>()
        logNextSet(counts)
        val end = container.timer.state.value!!.endAtMs
        waitFor { runBlocking { container.log.historyNow() }.isNotEmpty() }
        // Done moved on to the calf raise: back to the hack squat, and tap its saved set.
        assertEquals("standing-calf-raise", vm.openLift)
        compose.onNodeWithTag("switch-hack-squat").performClick()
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
        compose.onNodeWithTag("done-hack-squat-0").performClick()
        compose.onNodeWithText("Enter the weight you used first.").assertExists()
        assertEquals(null, container.timer.state.value)
        // It goes away as soon as there's a weight.
        compose.onNodeWithTag("weight-hack-squat").performTextReplacement("5")
        compose.onNodeWithText("Enter the weight you used first.").assertDoesNotExist()
    }

    /** DECISIONS P64: reps start at the aim (first time: the bottom of the range), so Done alone logs it. */
    @Test
    fun oneTapLogsThePrefilledReps() {
        show()
        compose.onNodeWithTag("lift-hack-squat").performClick()
        compose.onNodeWithTag("weight-hack-squat").performScrollTo().performTextReplacement("50")
        compose.onNodeWithTag("reps-hack-squat-0").assertTextContains("6") // hack squat: 6–10 reps
        compose.onNodeWithTag("done-hack-squat-0").performClick()
        waitFor { runBlocking { container.log.historyNow() }.isNotEmpty() }
        assertEquals(listOf(6), runBlocking { container.log.historyNow() }.single().reps)
        assertNotNull(container.timer.state.value)

        // Set 2 of the hack squat: the stepper adds a rep, Done saves 7.
        compose.onNodeWithTag("switch-hack-squat").performClick()
        compose.onNodeWithContentDescription("One rep more").performScrollTo().performClick()
        compose.onNodeWithTag("reps-hack-squat-1").assertTextContains("7")
        compose.onNodeWithTag("done-hack-squat-1").performClick()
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
        compose.onNodeWithTag("lift-back").performClick() // close and open again to re-read the setting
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

    /** DECISIONS P84: the yellow button starts the workout, and Back returns to the day. */
    @Test
    fun theYellowButtonOpensTheNextSetAndBackReturns() {
        show()
        compose.onNodeWithTag("up-next").assertTextContains("Hack squat", substring = true).performClick()
        assertEquals("hack-squat", vm.openLift)
        compose.onNodeWithTag("nav-workout").assertDoesNotExist() // the logger has the whole window
        compose.onNodeWithTag("lift-back").performClick()
        compose.onNodeWithTag("nav-workout").assertExists()
        compose.onNodeWithTag("lift-hack-squat").assertExists()
    }

    /** DECISIONS P84: the rest stays in view on all four places; tapping it goes to the next set. */
    @Test
    fun theRestFollowsYouAround() {
        show()
        compose.onNodeWithTag("up-next").performClick()
        logNextSet(mutableMapOf())
        compose.onNodeWithTag("lift-back").performClick()
        for (place in listOf("progress", "plan", "settings", "workout")) {
            compose.onNodeWithTag("nav-$place").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("rest-bar").assertIsDisplayed()
        }
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithTag("rest-bar").performClick()
        compose.onNodeWithTag("lift-screen").assertExists()
        assertEquals("standing-calf-raise", vm.openLift)
        assertNotNull(container.timer.state.value) // still running: only a rest that's over is closed
    }

    /** SPEC 7.1: tapping "Rest over" opens the app on the next set, wherever it was. */
    @Test
    fun theNotificationOpensTheNextSet() {
        var tapped by mutableStateOf(false)
        compose.setContent {
            LiftLogTheme {
                AppRoot(container, startScreen = Screens.SETTINGS, vm = vm, openNext = tapped, onOpenNextUsed = { tapped = false })
            }
        }
        waitFor { vm.data.value?.plan != null }
        assertEquals(null, vm.openLift)
        tapped = true
        waitFor { !tapped }
        assertEquals("hack-squat", vm.openLift)
        compose.onNodeWithTag("lift-screen").assertExists()
    }

    /** Holding − or + keeps stepping, and letting go doesn't add one more. */
    @Test
    fun holdingAStepperKeepsGoing() {
        show()
        compose.onNodeWithTag("up-next").performClick()
        compose.onNodeWithTag("weight-hack-squat").performTextReplacement("50")
        val plus = compose.onNodeWithContentDescription("Raise by 2.5 kg")
        plus.performClick()
        compose.onNodeWithTag("weight-hack-squat").assertTextContains("52.5")
        compose.mainClock.autoAdvance = false
        plus.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(750) // 450 ms until it starts, then a step every 110 ms
        plus.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val kg = vm.drafts.values.single { it.weight.toDouble() > 52.5 }.weight.toDouble()
        assertTrue("$kg", kg in 57.5..62.5)
    }

    /** After the last set the logger closes, and the day says it's finished and what comes next. */
    @Test
    fun theLastSetFinishesTheDay() {
        show()
        compose.onNodeWithTag("up-next").performClick()
        val counts = mutableMapOf<String, Int>()
        repeat(21) { logNextSet(counts) }
        compose.onNodeWithText("finish workout", substring = true).assertExists()
        logNextSet(counts)
        assertEquals(null, vm.openLift)
        assertEquals(null, container.timer.state.value)
        compose.onNodeWithTag("day-finished").assertTextContains("Next time: Day B.", substring = true)
        compose.onNodeWithTag("up-next").assertDoesNotExist()
    }

    /** The point of the logger: on a small phone, mid-rest, weight, reps and Done are all there without scrolling. */
    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real fonts: without them text takes up the wrong space
    fun weightRepsAndDoneFitASmallPhoneMidRest() {
        show()
        compose.onNodeWithTag("up-next").performClick()
        val counts = mutableMapOf<String, Int>()
        repeat(6) { logNextSet(counts) }
        val id = vm.openLift!! // the Incline DB press: a superset, a first time, and a rest running
        compose.waitForIdle()
        compose.onNodeWithTag("rest-bar").assertIsDisplayed()
        val dock = compose.onNodeWithTag("rest-bar").fetchSemanticsNode().boundsInRoot.top
        for (tag in listOf("weight-$id", "reps-$id-0")) {
            compose.onNodeWithTag(tag).assertIsDisplayed()
            val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag is cut off: $b, dock at $dock", b.bottom <= dock && b.height >= 48)
        }
        compose.onNodeWithTag("done-$id-0").assertIsDisplayed()
    }

    /** Back goes to the screen you came from, not always to the workout. */
    @Test
    fun backFromALiftOpenedInThePlanEditor() {
        compose.setContent { LiftLogTheme { AppRoot(container, startScreen = Screens.PLAN, vm = vm) } }
        waitFor { vm.data.value?.plan != null }
        compose.onNodeWithTag("edit-plan").performScrollTo().performClick()
        waitFor { compose.onAllNodesWithTag("edit-A-hack-squat").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("edit-A-hack-squat").performScrollTo().performClick()
        compose.onNodeWithText("Edit lift").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Edit plan").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("My plan").assertExists()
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
