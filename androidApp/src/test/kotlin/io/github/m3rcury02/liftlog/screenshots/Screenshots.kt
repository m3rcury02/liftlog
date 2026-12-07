package io.github.m3rcury02.liftlog.screenshots

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.StarterPlans
import io.github.m3rcury02.liftlog.ui.WorkoutShell
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.editor.EditLiftScreen
import io.github.m3rcury02.liftlog.ui.editor.EditorViewModel
import io.github.m3rcury02.liftlog.ui.editor.PlanEditorScreen
import io.github.m3rcury02.liftlog.ui.help.HelpScreen
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanHelperScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.plan.StarterPlansScreen
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
import io.github.m3rcury02.liftlog.ui.settings.SettingsScreen
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Renders screens to PNG (light and dark) with Robolectric's native graphics, so the design can
 * be checked without a phone. Opt-in: `./gradlew :androidApp:testDebugUnitTest -Pscreenshots
 * --tests '*Screenshots*'`; the files land in androidApp/build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class Screenshots {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: WorkoutViewModel
    private val out = File(System.getProperty("liftlog.screenshotDir") ?: "build/screenshots")
    private var dark by mutableStateOf(false)

    @Before
    fun setUp() {
        assumeTrue("screenshots are opt-in (-Pscreenshots)", System.getProperty("liftlog.screenshots") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
        container.prefs.batteryGuideShown = true
        runBlocking {
            val p = container.backups.preview(File(System.getProperty("liftlog.repoRoot"), "examples/history-backup.json").readText())
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1_795_165_200_000)
        }
        vm = WorkoutViewModel(container, todayProvider = { LocalDate(2026, 11, 24) })
        out.mkdirs()
    }

    @After
    fun tearDown() {
        if (::container.isInitialized) container.timer.skip()
        if (::db.isInitialized) db.close()
    }

    private fun settle(rounds: Int = 40) {
        repeat(rounds) {
            compose.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(5)
        }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name-${if (dark) "dark" else "light"}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Renders [content] light, captures, switches to dark, captures; [between] runs before each capture. */
    private fun shots(name: String, between: () -> Unit = {}, content: @Composable () -> Unit) {
        dark = false
        compose.setContent { LiftLogTheme(dark = dark) { content() } }
        settle()
        between()
        settle()
        capture(name)
        dark = true
        settle()
        capture(name)
    }

    @Composable
    private fun Workout() = WorkoutShell(container, vm) {}

    @Test
    fun day() = shots("day", between = { vm.selectTab("A") }) { Workout() }

    @Test
    fun logging() =
        shots("logging", between = {
            container.timer.start(90, "Incline DB press · set 1", "A")
            vm.selectTab("A")
            vm.openLift = "hack-squat"
            settle()
            compose.onNodeWithTag("weight-hack-squat").performScrollTo()
        }) { Workout() }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun logging320() =
        shots("logging-320", between = {
            container.timer.start(600, "Romanian deadlift · set 2", "A")
            vm.selectTab("A")
            vm.openLift = "hack-squat"
            settle()
            compose.onNodeWithTag("reps-hack-squat-0").performScrollTo()
        }) { Workout() }

    @Test
    fun allLifts() = shots("all-lifts", between = { vm.selectTab(WorkoutViewModel.ALL) }) { Workout() }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun day320() = shots("day-320", between = { vm.selectTab("B") }) { Workout() }

    @Test
    fun settings() = shots("settings") { SettingsScreen(container, onReviewBackupPlan = {}, onBack = {}) }

    @Test
    fun plan() {
        val pvm = PlanViewModel(container)
        shots("plan") { PlanScreen(pvm, onImport = {}, onEdit = {}, onBack = {}) }
    }

    @Test
    fun importPaste() {
        val pvm = PlanViewModel(container)
        shots("import", between = {
            pvm.startImport()
            compose.onNodeWithTag("paste-box").performTextReplacement("{ \"format\": \"liftplan/1\", \"name\": 3 }")
            pvm.check()
        }) { ImportScreen(pvm, onDone = {}, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun plan320() {
        val pvm = PlanViewModel(container)
        shots("plan-320") { PlanScreen(pvm, onImport = {}, onEdit = {}, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun settings320() = shots("settings-320") { SettingsScreen(container, onReviewBackupPlan = {}, onBack = {}) }

    @Test
    fun progress() = shots("progress") { ProgressScreen(vm, "hack-squat", onBack = {}) }

    @Test
    fun editor() {
        val evm = EditorViewModel(container)
        shots("editor") { PlanEditorScreen(evm, onEditLift = { _, _ -> }, onBack = {}) }
    }

    @Test
    fun editLift() {
        val evm = EditorViewModel(container)
        shots("edit-lift") { EditLiftScreen(evm, "A", "hack-squat", onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun onboarding() = shots("setup-1-welcome-320") { OnboardingScreen(container.permissions, container.timer) {} }

    private fun tap(tag: String, times: Int = 1) =
        repeat(times) {
            compose.onNodeWithTag(tag).performScrollTo().performClick()
            settle(4)
        }

    @Test
    fun setupRing() = shots("setup-2-ring", between = { tap("setup-next") }) { OnboardingScreen(container.permissions, container.timer) {} }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun setupBattery() =
        shots("setup-3-battery-320", between = { tap("setup-next", 2) }) {
            OnboardingScreen(container.permissions, container.timer, battery = true) {}
        }

    @Test
    fun setupTest() =
        shots("setup-4-test", between = {
            tap("setup-next", 2)
            tap("test-ring")
        }) { OnboardingScreen(container.permissions, container.timer, battery = false) {} }

    @Test
    fun setupReady() =
        shots("setup-5-ready", between = { tap("setup-next", 3) }) {
            OnboardingScreen(container.permissions, container.timer, battery = false) {}
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperChoose() {
        val pvm = PlanViewModel(container)
        shots("helper-1-choose-320") { PlanHelperScreen(pvm, onReview = {}, onBack = {}) }
    }

    /** The helper from the start: "Make me a plan", then [steps]. */
    private fun helper(name: String, steps: () -> Unit) {
        val pvm = PlanViewModel(container)
        shots(name, between = {
            tap("helper-design")
            steps()
        }) { PlanHelperScreen(pvm, onReview = {}, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperGoal() =
        helper("helper-2-goal-320") {
            tap("goal-muscle")
            tap("focus-chest")
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperWeek() =
        helper("helper-3-week-320") {
            tap("helper-next")
            listOf("day-1", "day-3", "day-5", "minutes-60").forEach { tap(it) }
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperGym() =
        helper("helper-4-gym-320") {
            tap("helper-next", 2)
            listOf("place-small_gym", "equipment-dumbbells", "equipment-bench").forEach { tap(it) }
            compose.onNodeWithTag("place-small_gym").performScrollTo()
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperYou() =
        helper("helper-5-you-320") {
            tap("helper-next", 3)
            listOf("experience-some", "age-age_30", "pain-knees").forEach { tap(it) }
            compose.onNodeWithTag("experience-some").performScrollTo()
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperMore() =
        helper("helper-6-more-320") {
            tap("helper-next", 3)
            tap("experience-long")
            tap("helper-next")
            tap("activity-desk")
            compose.onNodeWithTag("activity-desk").performScrollTo()
        }

    @Test
    fun helperSend() =
        helper("helper-7-send") {
            tap("goal-muscle")
            tap("helper-next")
            listOf("day-1", "day-3", "day-5", "minutes-60").forEach { tap(it) }
            tap("helper-next", 2)
            tap("pain-knees")
            tap("helper-next", 2)
            compose.onNodeWithTag("helper-edit").performScrollTo()
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun help() = shots("help-320") { HelpScreen(onSetup = {}, onPlan = {}, onBack = {}) }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun starters320() = shots("starters-320") { StarterPlansScreen(hasPlan = true, onPick = {}, onBack = {}) }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun starterReview320() {
        val pvm = PlanViewModel(container)
        shots("starter-review-320", between = { pvm.startStarter(StarterPlans.fullBody3) }) { ImportScreen(pvm, onDone = {}, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun setupReady320() =
        shots("setup-5-ready-320", between = { tap("setup-next", 3) }) {
            OnboardingScreen(container.permissions, container.timer, battery = false) {}
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun skipped320() =
        shots("skipped-320", between = {
            vm.selectTab("A")
            vm.openLift = "hack-squat"
            settle()
            DayModel.build(vm.data.value!!, "A")?.let { m -> vm.skipLift(m, m.lift("standing-calf-raise")!!) }
            vm.openLift = "standing-calf-raise"
            settle()
            compose.onNodeWithTag("lift-standing-calf-raise").performScrollTo()
        }) { Workout() }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun backupReminder320() {
        // Today: the first lift done, everything else skipped, so the day is finished.
        val today = LocalDate(2026, 11, 24)
        runBlocking {
            (0..2).forEach { container.log.saveSet("hack-squat", today, "A", it, 80.0, 10, null, 1_795_500_000_000 + it, null) }
        }
        val plan =
            PlanValidator.validateJson(
                File(System.getProperty("liftlog.repoRoot"), "examples/current-plan.liftplan.json").readText(),
            ).plan!!
        val lifts = plan.day("A")!!.lifts
        container.prefs.setSkipped(today.toString(), lifts.map { "A|${it.exercise}" }.filter { it != "A|hack-squat" }.toSet())
        vm = WorkoutViewModel(container, todayProvider = { today })
        shots("backup-reminder-320", between = { vm.selectTab("A") }) { Workout() }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun noPlan320() {
        runBlocking { db.clearAllTables() }
        val empty = WorkoutViewModel(container, todayProvider = { LocalDate(2026, 11, 24) })
        shots("no-plan-320") { WorkoutShell(container, empty) {} }
    }
}
