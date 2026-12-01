package io.github.m3rcury02.liftlog.timer

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import io.github.m3rcury02.liftlog.LiftLogApp

/**
 * Plays the end-of-rest alert for up to 30 s. Started by the exact alarm, which is allowed to
 * start a foreground service from the background. Type `shortService`: it never runs longer than
 * the alert.
 */
class RestAlertService : Service() {
    private lateinit var player: AlertPlayer

    override fun onCreate() {
        super.onCreate()
        player = AlertPlayer(this)
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as LiftLogApp).container
        if (intent?.action == ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        val t = container.timer.state.value
        ServiceCompat.startForeground(
            this,
            TimerNotifications.ID_OVER,
            container.notifications.restOver(t, ringing = true),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            } else {
                0
            },
        )
        player.start(container.prefs) { finish() }
        return START_NOT_STICKY
    }

    /** shortService time limit reached (never expected: the alert stops after 30 s). */
    override fun onTimeout(startId: Int) {
        finish()
    }

    private fun finish() {
        if (player.isPlaying) {
            player.stop() // calls back into finish() once
            return
        }
        // Leave a quiet "Rest over" behind, so a tap still opens the next set.
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        val container = (application as LiftLogApp).container
        container.timer.state.value?.let { if (it.alerted) container.notifications.showRestOver(it) }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        if (player.isPlaying) player.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "io.github.m3rcury02.liftlog.action.ALERT_START"
        const val ACTION_STOP = "io.github.m3rcury02.liftlog.action.ALERT_STOP"

        @Volatile
        var running = false
            private set
    }
}
