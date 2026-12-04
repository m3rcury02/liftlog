package io.github.m3rcury02.liftlog.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanHelperScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
@Config(sdk = [35])
class PlanImportTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: PlanViewModel
    private val root = File(System.getProperty("liftlog.repoRoot"))
    private val planJson = File(root, "examples/current-plan.liftplan.json").readText()
    private val reply = "Here's your plan converted to liftplan/1:\n\n```json\n$planJson\n```\n\nLet me know if anything needs changing."

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        vm = PlanViewModel(container)
    }

    @After
    fun tearDown() = db.close()

    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting" }
            ShadowLooper.idleMainLooper()
            Thread.sleep(10)
        }
    }

    private fun loadHistory() =
        runBlocking {
            val p = container.backups.preview(File(root, "examples/history-backup.json").readText())
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1)
        }

    private fun accept(): String {
        var msg: String? = null
        vm.accept { msg = it }
        waitFor { msg != null }
        return msg!!
    }

    @Test
    fun firstImportFromAChattyReply() {
        vm.startImport(reply)
        val r = vm.review
        assertNotNull(r)
        assertEquals(listOf(22, 20, 23), r!!.summary.days.map { it.sets })
        assertEquals(65, r.summary.setsPerWeek)
        assertEquals(25, r.diff.new.size)
        assertTrue(accept().startsWith("Plan accepted: version 1"))
        assertEquals("3-day full body with antagonist supersets", runBlocking { container.plans.currentPlan() }!!.plan.name)
    }

    @Test
    fun everyProblemIsListedAndNothingIsImported() {
        val broken = planJson.replace("\"rir\": \"1-2\"", "\"rir\": \"1–2\"").replace("\"load\": \"total\"", "\"load\": \"machine\"")
        vm.startImport(broken)
        assertNull(vm.review)
        assertTrue(vm.problems.size > 5)
        assertTrue(vm.problems.any { it.path.endsWith(".rir") && it.message.contains("plain hyphen") })
        assertTrue(vm.problems.any { it.path.endsWith(".load") })
        assertEquals(0, runBlocking { db.plans().count() })
    }

    @Test
    fun treatAsTheSameLiftKeepsTheHistory() {
        loadHistory()
        waitFor { vm.current.value != null }
        // The LLM renamed lying-leg-curl's id: a "new" lift whose name matches the old one.
        val renamed = planJson.replace("\"lying-leg-curl\"", "\"prone-leg-curl\"").replace("\"Lying leg curl\"", "\"Lying Leg-Curl\"")
        vm.startImport(renamed)
        val r = vm.review!!
        val dupe = r.duplicates.single()
        assertEquals("prone-leg-curl", dupe.id)
        assertEquals("lying-leg-curl", dupe.possibleDuplicates.single().id)
        assertEquals(listOf("lying-leg-curl"), r.diff.retired.map { it.id }) // before choosing

        vm.choose("prone-leg-curl", "lying-leg-curl")
        assertTrue(vm.review!!.diff.retired.isEmpty())
        assertNotNull(vm.review!!.plan.exercise("lying-leg-curl"))
        accept()
        val current = runBlocking { container.plans.currentPlan() }!!.plan
        assertNotNull(current.exercise("lying-leg-curl"))
        assertNull(current.exercise("prone-leg-curl"))
        assertEquals("Lying Leg-Curl", current.exercise("lying-leg-curl")!!.name)
        assertEquals(142, runBlocking { db.log().setCount() })
        assertEquals(2, runBlocking { db.plans().count() })
    }

    @Test
    fun keepSeparateRetiresTheOldLiftAndKeepsItsHistory() {
        loadHistory()
        waitFor { vm.current.value != null }
        vm.startImport(planJson.replace("\"lying-leg-curl\"", "\"prone-leg-curl\""))
        accept()
        assertTrue(runBlocking { db.exercises().get("lying-leg-curl") }!!.archived)
        assertFalse(runBlocking { db.exercises().get("prone-leg-curl") }!!.archived)
        assertEquals(142, runBlocking { db.log().setCount() })
    }

    @Test
    fun conversionPromptCarriesTheCurrentPlan() {
        assertFalse(vm.conversionPrompt().contains("## CURRENT PLAN")) // no plan yet: section removed
        loadHistory()
        waitFor { vm.current.value != null }
        val prompt = vm.conversionPrompt()
        assertTrue(prompt.contains("## CURRENT PLAN"))
        assertTrue(prompt.contains("\"id\": \"hack-squat\""))
        assertTrue(prompt.contains("<paste the training plan here>"))
        assertEquals(PlanValidator.encode(vm.current.value!!.plan), vm.exportJson())
    }

    @Test
    fun importScreenFlow() {
        var done: String? = null
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = { done = it }, onBack = {}) } }
        compose.onNodeWithTag("paste-box").performTextReplacement(reply)
        compose.onNodeWithTag("check-plan").performScrollTo().performClick()
        compose.waitForIdle()
        assertNotNull("problems: ${vm.problems}", vm.review)
        compose.onNodeWithText("Day A: 22 sets · about 47 min (estimate)").assertExists()
        compose.onNodeWithText("Notes from the AI").performScrollTo().assertExists()
        compose.onNodeWithTag("accept-plan").performScrollTo().performClick()
        waitFor { done != null }
        assertEquals(1, runBlocking { db.plans().count() })
    }

    /** DECISIONS P67: answers → message for the AI → its answer from the clipboard → the review. */
    @Test
    fun planHelperFlow() {
        var reviewed = false
        compose.setContent { LiftLogTheme { PlanHelperScreen(vm, onReview = { reviewed = true }, onBack = {}) } }
        compose.onNodeWithTag("helper-change").assertDoesNotExist() // no plan to change yet
        compose.onNodeWithTag("helper-design").performClick()
        compose.onNodeWithTag("days-3").performScrollTo().performClick()
        compose.onNodeWithTag("goal-muscle").performScrollTo().performClick()
        compose.onNodeWithTag("helper-notes").performScrollTo().performTextReplacement("Bad lower back")
        compose.onNodeWithTag("helper-next").performScrollTo().performClick()
        compose.onNodeWithTag("helper-send").assertExists()

        val prompt =
            vm.helperPrompt(
                PlanRequest(PlanRequest.Mode.DESIGN, daysPerWeek = 3, goal = PlanRequest.Goal.MUSCLE, notes = "Bad lower back"),
            )
        assertTrue(prompt.contains(ConversionPrompt.DESIGN_HEADING))
        assertTrue(prompt.contains("- Days a week: 3"))
        assertTrue(prompt.contains("- Notes from the lifter: Bad lower back"))

        // Nothing copied yet: says so, stays here.
        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("", " "))
        compose.onNodeWithTag("helper-paste").performScrollTo().performClick()
        assertFalse(reviewed)
        // The AI's answer copied: checked and off to the review.
        clipboard.setPrimaryClip(ClipData.newPlainText("", reply))
        compose.onNodeWithTag("helper-paste").performScrollTo().performClick()
        assertTrue(reviewed)
        assertNotNull("problems: ${vm.problems}", vm.review)
    }

    @Test
    fun mistakesCanBeSentBackToTheAi() {
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = {}, onBack = {}) } }
        compose.onNodeWithTag("paste-box").performTextReplacement(reply.replace("\"rir\": \"1-2\"", "\"rir\": \"1–2\""))
        compose.onNodeWithTag("check-plan").performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(vm.review)
        assertTrue(vm.problems.isNotEmpty())
        compose.onNodeWithTag("send-fix").performScrollTo().assertExists()
        val m = vm.fixMessage()
        assertTrue(m, m.contains(".rir: ") && m.contains("ONE ```json code block"))
    }
}
