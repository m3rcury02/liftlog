package io.github.m3rcury02.liftlog.screenshots

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.res.ResourcesCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.debug.DebugTools
import io.github.m3rcury02.liftlog.ui.AppRoot
import io.github.m3rcury02.liftlog.ui.Screens
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * The Play store's phone screenshots, finished: the real app with [StoreSample]'s training, under a
 * short headline. `./gradlew :androidApp:testDebugUnitTest -Pscreenshots --tests '*StoreScreenshots*'`
 * writes them to androidApp/build/screenshots/store; copy the good ones to docs/release/store/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h680dp-xxhdpi")
class StoreScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: WorkoutViewModel

    @Before
    fun setUp() {
        assumeTrue("screenshots are opt-in (-Pscreenshots)", System.getProperty("liftlog.screenshots") == "true")
        DebugTools.showMenu = false
        // A phone that is set up: both timer permissions allowed.
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
        container.prefs.batteryGuideShown = true
        container.prefs.trackEffort = false
        container.permissions.refresh()
        runBlocking {
            val p = container.backups.preview(BackupCodec.encode(StoreSample.backup))
            container.backups.apply(checkNotNull(p.check.backup) { "${p.check.errors}" }, p.merge!!, now = 1_789_214_400_000)
        }
        // The plan came from an AI's answer, not from a backup, as it does for most people.
        db.openHelper.writableDatabase.execSQL("UPDATE plan_version SET source = 'import'")
        vm = WorkoutViewModel(container, todayProvider = { StoreSample.today })
    }

    @After
    fun tearDown() {
        DebugTools.showMenu = true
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

    private fun shot(
        name: String,
        headline: String,
        dark: Boolean = false,
        between: () -> Unit = {},
        content: @Composable () -> Unit = { AppRoot(container, vm = vm) },
    ) {
        compose.setContent { LiftLogTheme(dark = dark) { content() } }
        settle()
        between()
        settle()
        val out = File(System.getProperty("liftlog.screenshotDir") ?: "build/screenshots", "store").apply { mkdirs() }
        val done = framed(compose.onRoot().captureToImage().asAndroidBitmap(), headline, dark)
        File(out, "$name.png").outputStream().use { done.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** [app] under [headline], 1080 × 1920 without transparency (Play refuses it). The headline stays within the top fifth. */
    private fun framed(app: Bitmap, headline: String, dark: Boolean): Bitmap {
        val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(if (dark) INK else YELLOW)
        val text =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ResourcesCompat.getFont(context, R.font.big_shoulders)
                fontVariationSettings = "'wght' 800"
                textSize = 104f
                textAlign = Paint.Align.CENTER
                color = if (dark) YELLOW else INK
            }
        val lines = headline.lines()
        lines.forEachIndexed { i, line ->
            check(text.measureText(line) <= 960) { "Too wide: $line" }
            canvas.drawText(line, 540f, 158f + i * 112f + (2 - lines.size) * 56f, text)
        }
        val height = 1500f
        val width = height * app.width / app.height
        val box = RectF((1080 - width) / 2, 352f, (1080 + width) / 2, 352f + height)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) EDGE else INK }
        canvas.drawRoundRect(RectF(box).apply { inset(-12f, -12f) }, 68f, 68f, edge)
        canvas.clipPath(Path().apply { addRoundRect(box, 56f, 56f, Path.Direction.CW) })
        canvas.drawBitmap(app, null, box, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out.apply { setHasAlpha(false) }
    }

    /** Logs the next [n] sets of the day, as the plan suggests them. */
    private fun log(n: Int) {
        vm.selectTab("A")
        repeat(n) {
            val d = DayModel.build(vm.data.value!!, "A")!!
            val l = d.lift(d.next!!.exerciseId)!!
            vm.setDone(d, l, l.logged)
            settle(10)
        }
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        settle(5)
    }

    @Test
    fun logging() = shot("1-logging", "Tap Done. Your rest\nstarts on its own.", between = { log(4) })

    @Test
    fun restOver() =
        shot("2-rest-over", "Rings even on silent,\nwith the screen off.", dark = true, between = {
            log(9)
            container.timer.start(1, null, "A")
            Thread.sleep(4500)
        })

    @Test
    fun day() = shot("3-day", "Tells you when\nto add weight.")

    @Test
    fun progress() =
        shot("4-progress", "See your progress,\nlift by lift.") {
            AppRoot(container, startScreen = Screens.progress("bench-press"), vm = vm)
        }

    @Test
    fun planWithAi() =
        shot("5-plan-with-ai", "No plan yet?\nLet an AI app write one.", between = {
            tap("helper-design")
            tap("goal-muscle")
            tap("focus-chest")
        }) { AppRoot(container, startScreen = Screens.HELPER, vm = vm) }

    @Test
    fun severalPlans() {
        runBlocking {
            StoreSample.others.forEachIndexed {
                i,
                p,
                ->
                container.plans.addPlan(p, "import", now = 1_789_214_401_000 + i, use = false)
            }
        }
        shot("6-several-plans", "Gym, home, travel:\nkeep several plans.") { AppRoot(container, startScreen = Screens.PLAN, vm = vm) }
    }

    @Test
    fun backup() =
        shot("7-your-data", "No account. Your log\nstays on your phone.", between = {
            compose.onNodeWithText("No account and no internet", substring = true).performScrollTo()
            // A little further, past the end of the group above.
            compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 48f) }
        }) { AppRoot(container, startScreen = Screens.SETTINGS, vm = vm) }

    private companion object {
        val YELLOW = Color.rgb(0xF6, 0xC2, 0x2B)
        val INK = Color.rgb(0x17, 0x16, 0x13)
        val EDGE = Color.rgb(0x45, 0x43, 0x3D)
    }
}
