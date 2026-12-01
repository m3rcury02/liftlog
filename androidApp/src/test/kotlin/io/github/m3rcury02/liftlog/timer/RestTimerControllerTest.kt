package io.github.m3rcury02.liftlog.timer

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RestTimerControllerTest {
    private lateinit var context: Context
    private lateinit var am: AlarmManager
    private var now = 1_800_000_000_000L
    private lateinit var controller: RestTimerController

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        am = context.getSystemService(AlarmManager::class.java)
        controller = newController()
    }

    private fun newController() =
        RestTimerController(
            context,
            TimerStore(context),
            TimerPrefs(context),
            AlarmScheduler(context),
            TimerNotifications(context).also { it.createChannels() },
        ) { now }

    @Test
    fun startSchedulesAnAlarmClockAtTheEnd() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(90, "Leg press · set 2", "C")
        val alarm = shadowOf(am).peekNextScheduledAlarm()
        assertNotNull(alarm)
        assertEquals(now + 90_000, alarm!!.triggerAtMs)
        assertNotNull(alarm.alarmClockInfo)
        assertEquals(TimerMode.EXACT_ALARM, controller.mode.value)
    }

    @Test
    fun theEndSurvivesANewProcess() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(90, null, null)
        val end = controller.state.value!!.endAtMs
        now += 30_000
        val revived = newController() // as after the process was killed
        assertEquals(end, revived.state.value!!.endAtMs)
    }

    @Test
    fun skipCancelsEverything() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(90, null, null)
        controller.skip()
        assertNull(shadowOf(am).peekNextScheduledAlarm())
        assertNull(controller.state.value)
        assertNull(TimerStore(context).load())
    }

    @Test
    fun withoutExactAlarmsTheFallbackServiceRuns() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        controller.start(90, null, null)
        assertEquals(TimerMode.FALLBACK_SERVICE, controller.mode.value)
        val started = shadowOf(context as Application).nextStartedService
        assertEquals(FallbackCountdownService::class.java.name, started.component!!.className)
        // ...with an inexact backstop alarm in case the service is killed.
        val backstop = shadowOf(am).peekNextScheduledAlarm()
        assertNotNull(backstop)
        assertNull(backstop!!.alarmClockInfo)
    }

    @Test
    fun alarmStartsTheAlertServiceOnce() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(30, null, null)
        now += 30_000
        assertTrue(controller.onAlarm())
        val started = shadowOf(context as Application).nextStartedService
        assertEquals(RestAlertService::class.java.name, started.component!!.className)
        assertTrue(controller.state.value!!.alerted)
        assertEquals(false, controller.onAlarm()) // a second alarm for the same end doesn't ring again
    }

    @Test
    fun earlyAlarmReschedulesInsteadOfRinging() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(90, null, null)
        now += 60_000
        assertEquals(false, controller.onAlarm())
        assertEquals(now + 30_000, shadowOf(am).peekNextScheduledAlarm()!!.triggerAtMs)
    }

    @Test
    fun rebootBringsBackOnlyAFutureTimer() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(90, null, null)
        shadowOf(am).scheduledAlarms.clear()
        now += 30_000
        newController().reschedule()
        assertEquals(now + 60_000, shadowOf(am).peekNextScheduledAlarm()!!.triggerAtMs)

        shadowOf(am).scheduledAlarms.clear()
        now += 120_000 // phone was off past the end
        val c = newController()
        c.reschedule()
        assertNull(shadowOf(am).peekNextScheduledAlarm())
        assertNull(c.state.value)
    }

    @Test
    fun minusToZeroRingsNow() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        controller.start(30, null, null)
        now += 20_000
        controller.adjust(-15)
        assertTrue(controller.state.value!!.alerted)
    }
}
