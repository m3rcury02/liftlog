package io.github.m3rcury02.liftlog.timer

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import io.github.m3rcury02.liftlog.LiftLogApp

/**
 * The fallback when exact alarms aren't allowed (SPEC 7.2): a foreground service that holds the
 * countdown and a wake lock, and plays the alert itself at zero. Less reliable than the alarm on
 * some phones, which is why the app shows a banner while it's in use.
 * Foreground service type `specialUse` (needs a Play Console declaration, see docs/release).
 */
class FallbackCountdownService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var player: AlertPlayer
    private var wakeLock: PowerManager.WakeLock? = null
    private val fire = Runnable { onEnd() }

    override fun onCreate() {
        super.onCreate()
        player = AlertPlayer(this)
        instance = this
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as LiftLogApp).container
        val t = container.timer.state.value
        if (t == null || t.alerted) {
            // Started with startForegroundService(): Android requires startForeground() before
            // stopping, or it crashes the app. Show the notification for an instant, then go.
            ServiceCompat.startForeground(
                this,
                TimerNotifications.ID_COUNTDOWN,
                container.notifications.restOver(t, ringing = false),
                fgsType(),
            )
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            TimerNotifications.ID_COUNTDOWN,
            container.notifications.countdown(t),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        val delay = (t.endAtMs - System.currentTimeMillis()).coerceAtLeast(0)
        holdWakeLock(delay + RestTimer.ALERT_MAX_MS + 10_000)
        main.removeCallbacks(fire)
        main.postDelayed(fire, delay)
        return START_REDELIVER_INTENT
    }

    private fun onEnd() {
        val container = (application as LiftLogApp).container
        if (!container.timer.onAlarm(fromFallbackService = true)) {
            stopSelf()
            return
        }
        val t = container.timer.state.value
        ServiceCompat.startForeground(
            this,
            TimerNotifications.ID_OVER,
            container.notifications.restOver(t, ringing = true),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        container.notifications.cancelCountdown() // was this service's notification until now
        player.start(container.prefs) { finishAlert() }
    }

    private fun finishAlert() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        val container = (application as LiftLogApp).container
        container.timer.state.value?.let { if (it.alerted) container.notifications.showRestOver(it) }
        stopSelf()
    }

    private fun holdWakeLock(ms: Long) {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "liftlog:rest-fallback")
                .apply { acquire(ms) }
    }

    override fun onDestroy() {
        main.removeCallbacks(fire)
        if (player.isPlaying) player.stop()
        wakeLock?.let { if (it.isHeld) it.release() }
        instance = null
        running = false
        super.onDestroy()
    }

    private fun fgsType() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var running = false
            private set

        private var instance: FallbackCountdownService? = null

        fun stopAlertIfPlaying() {
            instance?.let { if (it.player.isPlaying) it.player.stop() }
        }
    }
}
