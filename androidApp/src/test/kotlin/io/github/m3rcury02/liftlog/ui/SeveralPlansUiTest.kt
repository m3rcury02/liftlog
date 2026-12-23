package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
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
import io.github.m3rcury02.liftlog.data.TestPlans
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.plan.PlanScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The real plan and history (last session 2026-11-17), and a travel plan next to it (DECISIONS P72). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class SeveralPlansUiTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: WorkoutViewModel
    private lateinit var planVm: PlanViewModel
    private var today = LocalDate(2026, 11, 18)
    private var gym = 0L
    private var travel = 0L
    private var clock = 1_800_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
        runBlocking {
            val p = container.backups.preview(TestPlans.realBackup)
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1)
            gym = container.plans.currentPlan()!!.id
            travel = container.plans.addPlan(TestPlans.travel, "import", now = 2, use = false)
        }
        vm =
            WorkoutViewModel(container, todayProvider = { today }, now = {
                clock += 1000
                clock
            })
        planVm = PlanViewModel(container, today = { today })
    }

    @After
    fun tearDown() {
        container.timer.skip()
        db.close()
    }

    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting" }
            compose.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            Thread.sleep(10)
        }
    }

    private fun inUse() = vm.data.value?.plan?.id

    private fun showWorkout() {
        compose.setContent { LiftLogTheme { AppRoot(container, vm = vm) } }
        waitFor { inUse() == gym && vm.data.value!!.history.isNotEmpty() }
    }

    private fun showPlans(onUsed: (String) -> Unit = {}) {
        compose.setContent { LiftLogTheme { PlanScreen(planVm, onImport = {}, onEdit = {}, onBack = {}, onUsed = onUsed) } }
        waitFor { planVm.plans.value.size == 2 && planVm.lastUsed.value.isNotEmpty() }
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun switchTo(id: Long) {
        compose.onNodeWithTag("plan-switcher").performClick()
        compose.onNodeWithTag("use-plan-$id").performClick()
    }

    @Test
    fun switchFromTheHomeScreenAndBack() {
        showWorkout()
        vm.selectTab("C")
        switchTo(travel)
        waitFor { inUse() == travel }
        // The other plan's own days; its next day goes by its own (empty) history.
        compose.onNodeWithTag("tab-C").assertDoesNotExist()
        waitFor { vm.selectedTab == null }
        assertEquals("A", vm.currentDayId(vm.data.value!!))
        compose.onNodeWithText("no sessions on this plan yet", substring = true).assertExists()

        // Its squat carries on from the gym's weight, but aims at this plan's own reps.
        val squat = DayModel.build(vm.data.value!!, "A")!!.lift("hack-squat")!!
        val gymWeight = vm.data.value!!.history.last { it.exerciseId == "hack-squat" }.workingWeight
        assertEquals(gymWeight, squat.suggestion.last!!.workingWeight, 0.0)
        assertEquals(12, squat.eff.repMin)

        // Back at the gym plan the next day continues where it was. Used yesterday, so nothing to ask.
        switchTo(gym)
        waitFor { inUse() == gym }
        assertEquals("2026-09-28", vm.data.value!!.settings.blockStart.toString())
    }

    @Test
    fun aPlanThatWasAwayAsksAboutItsCycle() {
        today = LocalDate(2027, 1, 6)
        vm.refreshToday()
        runBlocking { container.plans.switchTo(travel) }
        compose.setContent { LiftLogTheme { AppRoot(container, vm = vm) } }
        waitFor { inUse() == travel && vm.data.value!!.history.isNotEmpty() }
        switchTo(gym)
        compose.onNodeWithText("Start its training cycle again?").assertExists()
        assertEquals(travel, inUse())
        compose.onNodeWithTag("cycle-again").performClick()
        waitFor { inUse() == gym }
        assertEquals(LocalDate(2027, 1, 4), vm.data.value!!.settings.blockStart)
        assertNull(vm.data.value!!.settings.earlyDeloadWeek)
    }

    @Test
    fun onlyOnePlanShowsNoSwitcher() {
        runBlocking { container.plans.setRemoved(travel, true) }
        showWorkout()
        compose.onNodeWithTag("plan-switcher").assertDoesNotExist()
    }

    @Test
    fun aLiftStartedOnOnePlanIsFinishedInTheSameSession() {
        showWorkout()

        fun squat(day: String) = DayModel.build(vm.data.value!!, day)!!.let { it to it.lift("hack-squat")!! }
        vm.selectTab("A")
        squat("A").let { (d, l) ->
            vm.editWeight("A", l, "80")
            vm.setDone(d, l, 0)
        }
        waitFor { runBlocking { db.log().setCount() } == 143 }
        compose.onNodeWithTag("lift-back").performClick() // Done opened the logger on the next set
        switchTo(travel)
        waitFor { inUse() == travel }
        // One set is done already; the second goes to the same session, not a new one that starts at set 2.
        squat("A").let { (d, l) ->
            assertEquals(1, l.logged)
            vm.setDone(d, l, 1)
        }
        waitFor { runBlocking { db.log().setCount() } == 144 }
        val s = runBlocking { container.log.historyNow() }.single { it.date == today }
        assertEquals(gym to 2, s.planId to s.sets.size)
        waitFor { squat("A").second.logged == 2 }

        // Correcting it from here changes that same session.
        vm.startCorrection(squat("A").second, 0)
        assertNull(vm.saveCorrection(vm.correction!!.copy(weight = "77.5")))
        waitFor { runBlocking { container.log.historyNow() }.single { it.date == today }.workingWeight == 77.5 }
        assertEquals(144, runBlocking { db.log().setCount() })
    }

    @Test
    fun liftsOfOtherPlansAreNotPastLifts() {
        runBlocking { container.plans.switchTo(travel) }
        compose.setContent { LiftLogTheme { AppRoot(container, vm = vm) } }
        waitFor { inUse() == travel && vm.data.value!!.history.isNotEmpty() }
        compose.onNodeWithTag("nav-progress").performClick()
        compose.onNodeWithText("On your other plans").performScrollTo().assertExists()
        compose.onNodeWithTag("record-rdl").performScrollTo().assertExists()
        compose.onNodeWithText("Past lifts").performScrollTo().assertExists()
        assertEquals(
            setOf("cable-curl", "hammer-curl"),
            vm.data.value!!.exercises.filter { it.archived }.map { it.id }.toSet(),
        )
        // History says which plan it was on, when it isn't this one.
        val data = vm.data.value!!
        assertTrue(data.placeOf(data.history.first()).endsWith(", 3-day full body with antagonist supersets"))
    }

    /** On a small screen: at 360 x 800 dp even a bare Material dialog with a text field never goes idle under Robolectric. */
    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h470dp")
    fun renameUseAndRemoveOnMyPlan() {
        var said: String? = null
        showPlans { said = it }
        tap("plan-$travel")
        compose.onNodeWithText("not used yet", substring = true).assertExists()
        tap("rename-plan")
        // Two plans with one name can't be told apart.
        compose.onNodeWithTag("plan-name").performTextReplacement("3-day full body with antagonist supersets")
        compose.onNodeWithTag("save-name").performClick()
        compose.onNodeWithText("You already have a plan with this name.", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("plan-name").performTextReplacement("Hotel")
        compose.onNodeWithTag("save-name").performClick()
        waitFor { planVm.plans.value.any { it.plan.name == "Hotel" } }

        // First tap asks, second removes; it can be put back.
        tap("remove-plan")
        assertFalse(planVm.plans.value.any { it.removed })
        compose.onNodeWithTag("remove-plan").performClick()
        waitFor { planVm.plans.value.any { it.removed } }
        compose.onNodeWithTag("plan-$travel").assertDoesNotExist()
        tap("restore-plan-$travel")
        waitFor { planVm.plans.value.none { it.removed } }

        tap("plan-$travel")
        tap("use-plan")
        waitFor { said != null }
        assertEquals("Now using “Hotel”.", said)
        waitFor { planVm.current.value?.id == travel }
    }

    @Test
    fun aMessageFromAnotherScreenWaitsForTheHomeScreen() {
        vm.message("Plan accepted: version 2.") // sent while the import screen is still showing
        compose.setContent { LiftLogTheme { AppRoot(container, vm = vm) } }
        waitFor { inUse() == gym }
        compose.onNodeWithText("Plan accepted: version 2.").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun nothingOverflowsAt320dp() {
        runBlocking { container.plans.rename(gym, container.plans.currentPlan()!!.plan.copy(name = "x".repeat(79) + "y"), now = 9) }
        showWorkout()

        fun check() {
            compose.waitForIdle()
            val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
            val nodes: List<SemanticsNode> =
                compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            val wide = nodes.filter { it.boundsInRoot.right > width + 1f || it.boundsInRoot.left < -1f }
            assertTrue("Nodes wider than 320 dp: ${wide.map { it.config }}", wide.isEmpty())
        }
        check()
    }
}
