package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class AllLiftsTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: WorkoutViewModel
    private val today = LocalDate(2026, 11, 18) // block 1 week 8, Full targets

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
        runBlocking {
            val p = container.backups.preview(File(System.getProperty("liftlog.repoRoot"), "examples/history-backup.json").readText())
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1)
        }
        vm = WorkoutViewModel(container, todayProvider = { today })
    }

    @After
    fun tearDown() = db.close()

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

    private fun showAll() {
        compose.setContent { LiftLogTheme { AppRoot(container, vm = vm) } }
        waitFor { vm.data.value?.plan != null && vm.data.value!!.history.isNotEmpty() }
        compose.onNodeWithTag("nav-progress").performClick()
        compose.waitForIdle()
    }

    @Test
    fun headerBlockCardAndPastLifts() {
        showAll()
        compose.onNodeWithText("sessions logged since 29\u00A0Sep", substring = true).assertExists()
        compose.onNodeWithText("Week 8 · Full targets", substring = true).assertExists()
        compose.onNodeWithText("Easy week next week.", substring = true).assertExists()
        compose.onNodeWithText("Next easy week: week of 23 Nov.").assertExists()
        compose.onNodeWithText("Past lifts").performScrollTo().assertExists()
        listOf("bench-press", "cable-curl", "hammer-curl").forEach { compose.onNodeWithTag("record-$it").performScrollTo().assertExists() }
        assertEquals(3, compose.onAllNodesWithText("Last logged", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun deloadThisWeekNeedsASecondTapAndCanBeUndone() {
        showAll()
        compose.onNodeWithTag("deload-now").performScrollTo().performClick()
        compose.onNodeWithText("Tap again to start it").assertExists()
        assertNull(runBlocking { container.settings.now() }.earlyDeloadWeek)
        compose.onNodeWithTag("deload-now").performClick()
        waitFor { runBlocking { container.settings.now() }.earlyDeloadWeek != null }
        assertEquals(LocalDate(2026, 11, 16), runBlocking { container.settings.now() }.earlyDeloadWeek)
        waitFor { vm.data.value?.settings?.earlyDeloadWeek != null }
        compose.onNodeWithText("Deload week · An easy week to recover: half the sets", substring = true).assertExists()
        compose.onNodeWithText("Undo the easy week").performScrollTo().performClick()
        waitFor { runBlocking { container.settings.now() }.earlyDeloadWeek == null }
    }

    @Test
    fun liftGraphAndHistoryWithDelete() {
        showAll()
        compose.onNodeWithTag("record-hack-squat").performScrollTo().performClick()
        compose.onNodeWithTag("lift-chart").performScrollTo().assertExists()
        compose.onNodeWithText("Log it on", substring = true).assertExists()
        // Delete the 13 Oct session: first tap asks, second deletes.
        compose.onNodeWithTag("delete-2026-10-13").performScrollTo().performClick()
        compose.onNodeWithText("Tap again to delete").assertExists()
        assertEquals(142, runBlocking { db.log().setCount() })
        compose.onNodeWithTag("delete-2026-10-13").performClick()
        waitFor { runBlocking { db.log().setCount() } == 139 }
    }

    @Test
    fun editAnEntry() {
        val e =
            vm.data.value ?: run {
                waitFor { vm.data.value?.history?.isNotEmpty() == true }
                vm.data.value!!
            }
        val entry = e.history.first { it.exerciseId == "hack-squat" && it.date == LocalDate(2026, 10, 13) }
        vm.editEntry(entry, listOf(Triple(50.0, 12, 1), Triple(50.0, 11, null), Triple(50.0, 10, null)))
        waitFor {
            runBlocking { container.log.historyNow() }.first { it.exerciseId == "hack-squat" && it.date == entry.date }.reps ==
                listOf(12, 11, 10)
        }
        val after = runBlocking { container.log.historyNow() }.first { it.exerciseId == "hack-squat" && it.date == entry.date }
        assertEquals(1, after.sets[0].rir)
        assertEquals(entry.t, after.t) // the entry keeps its time
    }

    @Test
    fun progressScreenForAPastLift() {
        compose.setContent { LiftLogTheme { ProgressScreen(vm, "bench-press", onBack = {}) } }
        waitFor { vm.data.value?.history?.isNotEmpty() == true }
        compose.onNodeWithText("Bench press").assertExists()
        compose.onNodeWithTag("lift-chart").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h640dp")
    fun nothingOverflowsAt320dp() {
        showAll()
        compose.onNodeWithTag("record-hack-squat").performScrollTo().performClick()
        compose.waitForIdle()
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val nodes: List<SemanticsNode> = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        val wide = nodes.filter { it.boundsInRoot.right > width + 1f || it.boundsInRoot.left < -1f }
        assertTrue("Nodes wider than 320 dp: ${wide.map { it.config }}", wide.isEmpty())
    }
}
