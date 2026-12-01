package io.github.m3rcury02.liftlog.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import io.github.m3rcury02.liftlog.MainActivity
import io.github.m3rcury02.liftlog.R

/** Notification channels and the two timer notifications: the live countdown and "Rest over". */
class TimerNotifications(private val context: Context) {
    private val nm = NotificationManagerCompat.from(context)

    fun createChannels() {
        val sys = context.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannel(
            NotificationChannel(CH_COUNTDOWN, "Rest countdown", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The live countdown between sets, with −15 s, +15 s and Skip."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
        sys.createNotificationChannel(
            // The app plays the sound and vibration itself (alarm audio, 30 s), so this channel is quiet;
            // its high importance makes "Rest over" pop up on screen.
            NotificationChannel(CH_OVER, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown when a rest ends. The sound and vibration follow the app's timer settings."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            },
        )
        sys.createNotificationChannel(
            // Last resort, used only if the alert service can't start: the channel itself rings.
            NotificationChannel(CH_OVER_SOUND, "Rest over (backup alert)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Used only when the normal alert can't start."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(
                    beepUri(context),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
                vibrationPattern = AlertPlayer.VIBRATION_PATTERN
            },
        )
    }

    fun countdown(t: RestTimer): Notification =
        NotificationCompat.Builder(context, CH_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Rest")
            .setContentText(t.upNext?.let { "Up next: $it" } ?: "Rest between sets")
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(t.endAtMs)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .addAction(0, "−15 s", action(TimerActionReceiver.ACTION_MINUS))
            .addAction(0, "+15 s", action(TimerActionReceiver.ACTION_PLUS))
            .addAction(0, "Skip", action(TimerActionReceiver.ACTION_SKIP))
            .build()

    fun restOver(t: RestTimer?, ringing: Boolean, channel: String = CH_OVER): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Rest over")
            .setContentText(t?.upNext?.let { "Up next: $it" } ?: "Time for your next set")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!ringing)
            .setContentIntent(openApp())
            .setDeleteIntent(action(TimerActionReceiver.ACTION_DISMISS))
            .apply {
                if (ringing) addAction(0, "Stop", action(TimerActionReceiver.ACTION_DISMISS))
                addAction(0, "+15 s", action(TimerActionReceiver.ACTION_PLUS))
            }
            .build()

    fun showCountdown(t: RestTimer) = post(ID_COUNTDOWN, countdown(t))

    fun showRestOver(t: RestTimer?) = post(ID_OVER, restOver(t, ringing = false))

    /** Used only when the alert service can't start: the notification channel rings instead. */
    fun showRestOverWithChannelSound(t: RestTimer?) =
        post(ID_OVER, restOver(t, ringing = true, channel = CH_OVER_SOUND))

    fun cancelCountdown() = nm.cancel(ID_COUNTDOWN)

    fun cancelAll() {
        nm.cancel(ID_COUNTDOWN)
        nm.cancel(ID_OVER)
    }

    private fun post(id: Int, n: Notification) {
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS was revoked between the check and the call.
        }
    }

    private fun openApp(): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQ_OPEN,
            MainActivity.openNextSetIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(name: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            name.hashCode(),
            Intent(context, TimerActionReceiver::class.java).setAction(name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val CH_COUNTDOWN = "rest_countdown"
        const val CH_OVER = "rest_over"
        const val CH_OVER_SOUND = "rest_over_sound"
        const val ID_COUNTDOWN = 1
        const val ID_OVER = 2
        private const val REQ_OPEN = 200

        fun beepUri(context: Context): Uri = "android.resource://${context.packageName}/${R.raw.rest_beep}".toUri()
    }
}
