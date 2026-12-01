package io.github.m3rcury02.liftlog.timer

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.LiftLogApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** The timer's services, driven directly (the parts a phone test can't easily force). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerServicesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>() as LiftLogApp

    @Test
    fun fallbackServiceWithNothingToDoStillCallsStartForegroundBeforeStopping() {
        // Android crashes an app whose service, started with startForegroundService(), stops
        // without calling startForeground() first (the final-pass bug fixed in milestone 9).
        app.container.timer.skip()
        val controller = Robolectric.buildService(FallbackCountdownService::class.java, Intent()).create()
        val service = controller.get()
        controller.startCommand(0, 1)
        val shadow = shadowOf(service)
        // It went into the foreground (the id stays after the notification is removed)…
        assertEquals(TimerNotifications.ID_COUNTDOWN, shadow.lastForegroundNotificationId)
        // …then left it and stopped.
        assertTrue(shadow.isForegroundStopped)
        assertTrue(shadow.isStoppedBySelf)
    }

    @Test
    fun fallbackServiceHoldsARunningCountdownInTheForeground() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        app.container.timer.start(90, "Leg press · set 2", "C")
        val controller = Robolectric.buildService(FallbackCountdownService::class.java, Intent()).create()
        controller.startCommand(0, 1)
        val shadow = shadowOf(controller.get())
        assertNotNull(shadow.lastForegroundNotification)
        assertTrue(!shadow.isStoppedBySelf)
        app.container.timer.skip()
        controller.destroy()
    }

    @Test
    fun alertServiceGoesForegroundAndStopsOnRequest() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.container.timer.start(30, null, null)
        val controller = Robolectric.buildService(RestAlertService::class.java, Intent().setAction(RestAlertService.ACTION_START)).create()
        controller.startCommand(0, 1)
        val shadow = shadowOf(controller.get())
        assertNotNull(shadow.lastForegroundNotification)
        controller.withIntent(Intent().setAction(RestAlertService.ACTION_STOP)).startCommand(0, 2)
        assertTrue(shadow.isStoppedBySelf)
        app.container.timer.skip()
    }
}
