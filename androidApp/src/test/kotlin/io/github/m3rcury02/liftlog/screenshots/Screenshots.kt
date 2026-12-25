package io.github.m3rcury02.liftlog.screenshots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.TestPlans
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.sync.Access
import io.github.m3rcury02.liftlog.sync.FakeDrive
import io.github.m3rcury02.liftlog.sync.FakeGoogle
import io.github.m3rcury02.liftlog.sync.SyncException
import io.github.m3rcury02.liftlog.sync.SyncProblem
import io.github.m3rcury02.liftlog.ui.AppRoot
import io.github.m3rcury02.liftlog.ui.Screens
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
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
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
    private val drive = FakeDrive()
    private lateinit var vm: WorkoutViewModel
    private val out = File(System.getProperty("liftlog.screenshotDir") ?: "build/screenshots")
    private var dark by mutableStateOf(false)

    @Before
    fun setUp() {
        assumeTrue("screenshots are opt-in (-Pscreenshots)", System.getProperty("liftlog.screenshots") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db, FakeGoogle(), drive)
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

    /** The whole screen, or the menu or dialog on top of it (captureToImage only sees the main window). */
    private fun capture(name: String) {
        val roots = compose.onAllNodes(isRoot())
        val top = roots.fetchSemanticsNodes().last()
        val bmp =
            if (roots.fetchSemanticsNodes().size == 1) {
                roots[0].captureToImage().asAndroidBitmap()
            } else {
                val view = (top.root as ViewRootForTest).view.rootView
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
            }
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
    private fun App(start: String = Screens.WORKOUT) = AppRoot(container, startScreen = start, vm = vm)

    @Test
    fun day() = shots("day", between = { vm.selectTab("A") }) { App() }

    @Test
    fun logging() =
        shots("logging", between = {
            container.timer.start(90, "Incline DB press · set 1", "A")
            vm.selectTab("A")
            vm.openLift = "hack-squat"
        }) { App() }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun logging320() =
        shots("logging-320", between = {
            container.timer.start(600, "Romanian deadlift · set 2", "A")
            vm.selectTab("A")
            vm.openLift = "hack-squat"
        }) { App() }

    /** Three sets of a superset done: green pills, the switcher, a rest running. */
    private fun logThree() {
        vm.selectTab("A")
        repeat(3) {
            val d = DayModel.build(vm.data.value!!, "A")!!
            val l = d.lift(d.next!!.exerciseId)!!
            if (vm.draft("A", l).weight.isBlank()) vm.editWeight("A", l, "40")
            vm.setDone(d, l, l.logged)
            settle(10)
        }
    }

    /** The first time ever for a lift, on a small phone: advice, no weight yet, a rest running. */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun loggingFirst320() {
        db.clearAllTables()
        runBlocking {
            container.plans.accept(
                PlanValidator.validateJson(
                    File(System.getProperty("liftlog.repoRoot"), "examples/current-plan.liftplan.json").readText(),
                ).plan!!,
                "import",
                now = 1,
            )
        }
        shots("logging-first-320", between = {
            vm.selectTab("A")
            vm.openLift = "incline-db-press"
            container.timer.start(75, "Incline DB press · set 1", "A")
        }) { App() }
    }

    @Test
    fun loggingMid() = shots("logging-mid", between = { logThree() }) { App() }

    @Test
    fun loggingNoRest() =
        shots("logging-no-rest", between = {
            vm.selectTab("B")
            vm.goTo(DayModel.build(vm.data.value!!, "B")!!.next!!)
        }) { App() }

    /** The rest is over: the panel is yellow and its button dark. */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun loggingOver320() =
        shots("logging-over-320", between = {
            container.prefs.trackEffort = true
            logThree()
            container.timer.start(1, "Hack squat · set 3", "A")
            Thread.sleep(1200)
        }) { App() }

    @Test
    fun dayMid() =
        shots("day-mid", between = {
            logThree()
            vm.openLift = null
        }) { App() }

    @Test
    fun dayDone() =
        shots("day-done", between = {
            vm.selectTab("A")
            while (true) {
                val d = DayModel.build(vm.data.value!!, "A")!!
                val l = d.next?.let { d.lift(it.exerciseId) } ?: break
                if (vm.draft("A", l).weight.isBlank()) vm.editWeight("A", l, "20")
                vm.setDone(d, l, l.logged)
                settle(4)
            }
        }) { App() }

    @Test
    fun noPlan() {
        db.clearAllTables()
        shots("no-plan") { App() }
    }

    @Test
    fun allLifts() = shots("all-lifts") { App(Screens.LIFTS) }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun day320() = shots("day-320", between = { vm.selectTab("B") }) { App() }

    @Test
    fun settings() = shots("settings") { App(Screens.SETTINGS) }

    private fun signIn(problem: SyncProblem? = null) =
        runBlocking {
            container.sync.signIn(Access.Granted("t")).join()
            if (problem != null) {
                drive.before = { throw SyncException(problem) }
                container.sync.sync()
            }
        }

    @Test
    fun settingsSignedOut() =
        shots("settings-backup-out", between = { compose.onNodeWithTag("import-backup").performScrollTo() }) { App(Screens.SETTINGS) }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun settingsSignedOut320() =
        shots("settings-backup-out-320", between = { compose.onNodeWithTag("export-backup").performScrollTo() }) { App(Screens.SETTINGS) }

    @Test
    fun settingsSignedIn() {
        signIn()
        shots("settings-backup-in", between = { compose.onNodeWithTag("import-backup").performScrollTo() }) { App(Screens.SETTINGS) }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun settingsNotSynced320() {
        signIn(SyncProblem.DAMAGED)
        shots("settings-backup-problem-320", between = { compose.onNodeWithTag("delete-copy").performScrollTo() }) { App(Screens.SETTINGS) }
    }

    @Test
    fun settingsAbout() =
        shots("settings-about", between = { compose.onNodeWithTag("privacy-policy").performScrollTo() }) { App(Screens.SETTINGS) }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun setupReadyWithGoogle320() =
        shots("setup-5-ready-google-320", between = {
            tap("setup-next", 3)
            settle()
            compose.onNodeWithTag("google-sign-in").performScrollTo()
        }) { OnboardingScreen(container.permissions, container.timer, battery = false, sync = container.sync) {} }

    @Test
    fun plan() = shots("plan") { App(Screens.PLAN) }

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
    fun plan320() = shots("plan-320") { App(Screens.PLAN) }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun settings320() = shots("settings-320") { App(Screens.SETTINGS) }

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

    // ---------- Several plans (DECISIONS P72) ----------

    private fun addTravel(): Long =
        runBlocking {
            container.plans.addPlan(TestPlans.travel, "import", now = 1_795_165_200_000, use = false)
        }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun plansDay320() {
        addTravel()
        shots("plans-day-320", between = { vm.selectTab("B") }) { App() }
    }

    @Test
    fun plansMenu() {
        addTravel()
        shots("plans-menu", between = { compose.onNodeWithTag("plan-switcher").performClick() }) { App() }
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun plansList320() {
        val id = addTravel()
        val pvm = PlanViewModel(container, today = { LocalDate(2026, 11, 24) })
        shots("plans-list-320", between = { compose.onNodeWithTag("plan-$id").performScrollTo() }) {
            PlanScreen(pvm, onImport = {}, onEdit = {}, onBack = {})
        }
    }

    @Test
    fun plansOther() {
        val id = addTravel()
        val pvm = PlanViewModel(container, today = { LocalDate(2026, 11, 24) })
        shots("plans-other", between = {
            tap("plan-$id")
            tap("remove-plan")
        }) { PlanScreen(pvm, onImport = {}, onEdit = {}, onBack = {}) }
    }

    @Test
    fun plansCycleQuestion() {
        val id = addTravel()
        runBlocking { container.plans.switchTo(id) }
        val gym = runBlocking { container.plans.allNow() }.first { it.id != id }.id
        vm = WorkoutViewModel(container, todayProvider = { LocalDate(2027, 1, 6) })
        shots("plans-cycle", between = {
            compose.onNodeWithTag("plan-switcher").performClick()
            settle(4)
            compose.onNodeWithTag("use-plan-$gym").performClick()
        }) { App() }
    }

    private fun review(name: String) {
        val pvm = PlanViewModel(container, today = { LocalDate(2026, 11, 24) })
        shots(name, between = { pvm.startImport(PlanValidator.encode(TestPlans.travel)) }) { ImportScreen(pvm, onDone = {}, onBack = {}) }
    }

    @Test
    fun plansReview() = review("plans-review")

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun plansReview320() = review("plans-review-320")

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun helperSendApps320() {
        TestPlans.install("com.openai.chatgpt", takesText = true)
        TestPlans.install("com.google.android.apps.bard", takesText = false)
        helper("helper-7-send-apps-320") {
            tap("helper-next", 5)
            compose.onNodeWithTag("helper-com.openai.chatgpt").performScrollTo()
        }
    }

    /** What a free AI app's answer can do wrong, each with its next step (DECISIONS P82). */
    private fun trouble(name: String, text: String, then: () -> Unit = {}) {
        val pvm = PlanViewModel(container)
        TestPlans.install("com.openai.chatgpt", takesText = true)
        pvm.sentToAi("com.openai.chatgpt", null)
        shots(name, between = {
            pvm.startImport(text)
            settle()
            compose.onNodeWithTag("trouble-${pvm.trouble!!.name.lowercase()}").performScrollTo()
            then()
        }) { ImportScreen(pvm, onDone = {}, onBack = {}) }
    }

    private val travelJson = PlanValidator.encode(TestPlans.travel)

    @Test
    fun importLink() = trouble("import-link", "https://chatgpt.com/share/6741-abc")

    @Test
    @Config(qualifiers = "w320dp-h700dp-xxhdpi")
    fun importNoPlan320() = trouble("import-no-plan-320", "How many days a week can you train?")

    @Test
    fun importCutOff() = trouble("import-cut-off", travelJson.substring(0, travelJson.indexOf("\"days\"") + 200))

    @Test
    @Config(qualifiers = "w320dp-h1200dp-xxhdpi")
    fun importMistakes320() =
        trouble("import-mistakes-320", travelJson.replace("\"sets\": 3", "\"sets\": \"3\"")) {
            compose.onNodeWithTag("fix-new-chat").performScrollTo().performClick()
            settle()
            compose.onNodeWithTag("fix").performScrollTo()
        }

    @Test
    @Config(qualifiers = "w320dp-h1000dp-xxhdpi")
    fun helperChangeLong320() {
        val pvm = PlanViewModel(container)
        shots("helper-change-long-320", between = {
            tap("helper-change")
            compose.onNodeWithTag("helper-text").performTextReplacement("Swap leg press for lunges")
            tap("helper-next")
            compose.onNodeWithTag("helper-long").performScrollTo()
        }) { PlanHelperScreen(pvm, onReview = {}, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w320dp-h1000dp-xxhdpi")
    fun helperConvert320() {
        val pvm = PlanViewModel(container)
        shots("helper-convert-320", between = { tap("helper-convert") }) { PlanHelperScreen(pvm, onReview = {}, onBack = {}) }
    }
}
