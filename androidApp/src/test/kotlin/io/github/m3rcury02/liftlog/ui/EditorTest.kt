package io.github.m3rcury02.liftlog.ui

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
import io.github.m3rcury02.liftlog.data.Mappers
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.ui.editor.EditLiftScreen
import io.github.m3rcury02.liftlog.ui.editor.EditorViewModel
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [35])
class EditorTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var editor: EditorViewModel
    private val root = File(System.getProperty("liftlog.repoRoot"))
    private val planJson = File(root, "examples/current-plan.liftplan.json").readText()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        runBlocking {
            val p = container.backups.preview(File(root, "examples/history-backup.json").readText())
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1)
        }
        editor = EditorViewModel(container)
        waitFor { editor.current.value != null && editor.exercises.value.isNotEmpty() }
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

    private fun versions() = runBlocking { db.plans().count() }

    private fun editSetsTo(n: String) {
        editor.startEdit("A", "hack-squat")
        editor.form = editor.form!!.copy(sets = n)
        var done = false
        editor.saveForm("A", "hack-squat") { done = true }
        waitFor { done }
    }

    @Test
    fun anEditIsANewVersionAndRemembersTheField() {
        editSetsTo("4")
        assertEquals(2, versions())
        val current = runBlocking { container.plans.currentPlan() }!!
        assertEquals("edit", current.source)
        assertEquals(4, current.plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }.sets)
        val flags = Mappers.decodeList(runBlocking { db.exercises().get("hack-squat") }!!.userEditedFields)
        assertEquals(listOf("A.sets"), flags)
        assertEquals(142, runBlocking { db.log().setCount() })
    }

    @Test
    fun theFormExplainsWhatsWrong() {
        editor.startEdit("A", "hack-squat")
        editor.form = editor.form!!.copy(repMin = "12", repMax = "8")
        editor.saveForm("A", "hack-squat") {}
        assertEquals("Enter a rep range like 8 to 12.", editor.error)
        editor.form = editor.form!!.copy(repMin = "6", repMax = "10", rest = "5")
        editor.saveForm("A", "hack-squat") {}
        assertEquals("Rest timer must be between 10 and 900 seconds.", editor.error)
        editor.form = editor.form!!.copy(rest = "60", rir = "1–2") // an en dash is fine in our own form
        var done = false
        editor.saveForm("A", "hack-squat") { done = true }
        waitFor { done }
        assertEquals(1, versions() - 1)
    }

    @Test
    fun nextImportAsksKeepMineOrTakeTheirs() {
        editSetsTo("4")
        val planVm = PlanViewModel(container)
        waitFor { planVm.current.value?.source == "edit" && planVm.editedFlags()["hack-squat"]?.contains("A.sets") == true }
        // The LLM's plan still says 3 sets.
        planVm.startImport(planJson)
        val r = planVm.review!!
        val c = r.conflicts.single()
        assertEquals("A.sets", c.field)
        assertEquals("4" to "3", c.mine to c.theirs)
        assertEquals(4, r.plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }.sets) // keep mine is the default

        planVm.takeTheirs(c, true)
        assertEquals(3, planVm.review!!.plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }.sets)
        var msg: String? = null
        planVm.accept { msg = it }
        waitFor { msg != null }
        assertEquals(3, runBlocking { container.plans.currentPlan() }!!.plan.day("A")!!.lifts.first { it.exercise == "hack-squat" }.sets)
        assertTrue(Mappers.decodeList(runBlocking { db.exercises().get("hack-squat") }!!.userEditedFields).isEmpty())
    }

    @Test
    fun removeAndAdd() {
        var done = false
        editor.remove("B", "rdl") { done = true }
        waitFor { done }
        assertTrue(runBlocking { db.exercises().get("rdl") }!!.archived)
        assertEquals(142, runBlocking { db.log().setCount() })

        done = false
        waitFor { editor.current.value?.plan?.exercise("rdl") == null }
        editor.add("B", null, "Romanian Deadlift (DB)", Load.PER_DUMBBELL, "2.5", "3", "8", "12", "2", "120") { done = true }
        waitFor { done }
        val plan = runBlocking { container.plans.currentPlan() }!!.plan
        assertNotNull(plan.exercise("romanian-deadlift-db"))
        assertTrue(PlanValidator.validateJson(PlanValidator.encode(plan)).ok)

        // A past lift comes back with its history.
        done = false
        waitFor { editor.current.value?.plan?.exercise("romanian-deadlift-db") != null }
        editor.add("B", "rdl", "", Load.TOTAL, "", "3", "6", "10", "2", "150") { done = true }
        waitFor { done }
        assertFalse(runBlocking { db.exercises().get("rdl") }!!.archived)
    }

    @Test
    fun newIdsNeverReuseAnOldOne() {
        assertEquals("hack-squat-2", editor.newId("Hack squat"))
        assertEquals("bench-press-2", editor.newId("Bench Press")) // a past lift still owns "bench-press"
        assertEquals("cable-crunch", editor.newId("Cable crunch!"))
    }

    @Test
    fun editLiftScreenSaves() {
        var back = false
        compose.setContent { LiftLogTheme { EditLiftScreen(editor, "C", "leg-press", onBack = { back = true }) } }
        compose.waitForIdle()
        compose.onNodeWithTag("edit-sets").performTextReplacement("4")
        compose.onNodeWithText("Drop set").performScrollTo().performClick()
        compose.onNodeWithTag("save-lift").performScrollTo().performClick()
        waitFor { back }
        val l = runBlocking { container.plans.currentPlan() }!!.plan.day("C")!!.lifts.first { it.exercise == "leg-press" }
        assertEquals(4, l.sets)
        assertEquals("DROP", l.technique.name)
    }

    @Test
    fun batteryGuideKnowsTheMakers() {
        assertEquals(OemBatteryGuide.Maker.XIAOMI, OemBatteryGuide.maker("Xiaomi"))
        assertEquals(OemBatteryGuide.Maker.OPPO, OemBatteryGuide.maker("realme"))
        assertEquals(OemBatteryGuide.Maker.SAMSUNG, OemBatteryGuide.maker("samsung"))
        assertEquals(OemBatteryGuide.Maker.OTHER, OemBatteryGuide.maker("Google"))
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // Every maker ends with screens that always exist.
        OemBatteryGuide.Maker.entries.forEach { m ->
            assertEquals(
                android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                OemBatteryGuide.intents(ctx, m).last().action,
            )
        }
    }
}
