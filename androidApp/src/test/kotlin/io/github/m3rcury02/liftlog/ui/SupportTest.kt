package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.plan.StarterPlans
import io.github.m3rcury02.liftlog.timer.TimerMode
import io.github.m3rcury02.liftlog.ui.common.Support
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** "Report a problem" and "Check for updates" (DECISIONS P74). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SupportTest {
    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aReportCarriesThePhoneAndTimerButNothingFromTheLog() {
        runBlocking { container.plans.accept(StarterPlans.fullBody3.plan, "import", now = 1) }
        container.prefs.ringInSilent = false
        val body = Support.issueBody(Support.details(container))
        assertTrue(body.startsWith("**What happened?**"))
        assertTrue(body, body.contains("- Restbell "))
        assertTrue(body, body.contains("- Android "))
        assertTrue(body, body.contains("- Phone: "))
        assertTrue(body, body.contains("Ring in silent mode: off"))
        // No plan, lift or history.
        assertFalse(body.contains("Leg press"))
        assertFalse(body.contains("full body", ignoreCase = true))

        val uri = Support.issueUri(Support.details(container))
        assertEquals("github.com", uri.host)
        assertEquals("/m3rcury02/liftlog/issues/new", uri.path)
        assertEquals(body, uri.getQueryParameter("body"))
    }

    @Test
    fun detailsSayWhichTimerModeIsUsed() {
        val d = Support.details(container).copy(timerMode = TimerMode.FALLBACK_SERVICE, exactAlarms = false, batteryUnrestricted = null)
        assertTrue(d.lines().any { it.startsWith("Timer: backup mode · Alarms & reminders: off") && it.endsWith("Battery: unknown") })
    }

    @Test
    fun updatesComeFromGitHubUnlessPlayInstalledTheApp() {
        assertEquals("https://github.com/m3rcury02/liftlog/releases", Support.updatesUri(context).toString())
        org.robolectric.Shadows.shadowOf(
            context.packageManager,
        ).setInstallSourceInfo(context.packageName, "com.android.vending", "com.android.vending")
        assertEquals(
            "https://play.google.com/store/apps/details?id=${context.packageName}",
            Support.updatesUri(context).toString(),
        )
    }
}
