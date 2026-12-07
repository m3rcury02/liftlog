package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.permissions.SetupNext
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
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

/** The first-run setup, one step per screen (DECISIONS P69). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp")
class SetupTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.timer.skip()
    }

    @After
    fun tearDown() {
        container.timer.skip()
        db.close()
    }

    private fun next() = compose.onNodeWithTag("setup-next").performScrollTo().performClick()

    @Test
    fun everyStepThenThePlanHelper() {
        var done: SetupNext? = null
        var batteryShown = false
        compose.setContent {
            LiftLogTheme {
                OnboardingScreen(
                    container.permissions,
                    timer = container.timer,
                    hasPlan = false,
                    battery = true,
                    onBatteryShown = { batteryShown = true },
                ) { done = it }
            }
        }
        compose.onNodeWithText("Welcome to Restbell").assertExists()
        compose.onNodeWithTag("setup-step").assertDoesNotExist()
        next()
        compose.onNodeWithText("Step 1 of 3").assertExists()
        compose.onNodeWithText("Let Restbell ring").assertExists()
        next()
        compose.onNodeWithText("Step 2 of 3").assertExists()
        compose.onNodeWithText("Keep the timer alive").assertExists()
        compose.onNodeWithTag("open-battery").assertExists()
        assertFalse(batteryShown)
        next()
        assertTrue(batteryShown)
        compose.onNodeWithText("Step 3 of 3").assertExists()

        // The test ring is a real 10-second rest; "It rang · Next" stops it.
        compose.onNodeWithTag("test-ring").performScrollTo().performClick()
        val t = container.timer.state.value
        assertNotNull(t)
        assertEquals(10, t!!.totalSec)
        compose.onNodeWithTag("test-countdown").assertExists()
        compose.onNodeWithText("It rang · Next").assertExists()
        next()
        assertNull(container.timer.state.value)

        compose.onNodeWithText("Last step: your plan").assertExists()
        compose.onNodeWithTag("setup-starters").assertExists() // no AI app? ready-made plans (DECISIONS P72)
        compose.onNodeWithTag("setup-plan").performScrollTo().performClick()
        assertEquals(SetupNext.HELPER, done)
    }

    @Test
    fun otherPhonesSkipTheBatteryStepAndARunningRestIsLeftAlone() {
        var done: SetupNext? = null
        container.timer.start(90, "Squat · set 2", null)
        val running = container.timer.state.value
        compose.setContent {
            LiftLogTheme {
                OnboardingScreen(container.permissions, timer = container.timer, hasPlan = true, battery = false) { done = it }
            }
        }
        next()
        compose.onNodeWithText("Step 1 of 2").assertExists()
        next()
        compose.onNodeWithText("Step 2 of 2").assertExists()
        compose.onNodeWithText("A rest timer is running. Try the test after your workout.").assertExists()
        compose.onNodeWithTag("test-ring").assertDoesNotExist()
        next() // "Skip the test"
        assertEquals(running, container.timer.state.value)
        compose.onNodeWithText("You’re all set").assertExists()
        compose.onNodeWithTag("setup-plan").assertDoesNotExist()
        compose.onNodeWithTag("setup-starters").assertDoesNotExist()
        compose.onNodeWithTag("setup-finish").performScrollTo().performClick()
        assertEquals(SetupNext.WORKOUT, done)
    }
}
