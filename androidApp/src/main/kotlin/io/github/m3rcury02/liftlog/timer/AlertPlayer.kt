package io.github.m3rcury02.liftlog.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * The end-of-rest alert: the beep on a loop plus vibration, for up to 30 s or until stopped
 * (SPEC 7.1). With "Ring in silent mode" on it uses alarm audio, which silent mode doesn't mute.
 */
class AlertPlayer(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focus: AudioFocusRequest? = null
    private var onDone: (() -> Unit)? = null
    private val timeout = Runnable { stop() }

    val isPlaying: Boolean get() = onDone != null

    fun start(prefs: TimerPrefs, maxMs: Long = RestTimer.ALERT_MAX_MS, onDone: () -> Unit) {
        stop()
        this.onDone = onDone
        val audio = context.getSystemService(AudioManager::class.java)
        val ringerQuiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        val ringerSilent = audio.ringerMode == AudioManager.RINGER_MODE_SILENT
        val ringAnyway = prefs.ringInSilent
        val attrs =
            AudioAttributes.Builder()
                .setUsage(if (ringAnyway) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

        if (prefs.soundOn && (ringAnyway || !ringerQuiet)) playSound(audio, attrs)
        if (prefs.vibrateOn && (ringAnyway || !ringerSilent)) vibrate()
        main.postDelayed(timeout, maxMs)
    }

    fun stop() {
        main.removeCallbacks(timeout)
        player?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        focus?.let { context.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        val done = onDone
        onDone = null
        done?.invoke()
    }

    private fun playSound(audio: AudioManager, attrs: AudioAttributes) {
        try {
            focus =
                AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                    .also { audio.requestAudioFocus(it) }
            player =
                MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                    setDataSource(context, TimerNotifications.beepUri(context))
                    isLooping = true
                    prepare()
                    start()
                }
        } catch (_: Exception) {
            // Sound is best effort; vibration and the notification still go.
            player?.release()
            player = null
        }
    }

    private fun vibrate() {
        val v =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
        if (!v.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
        vibrator = v
    }

    companion object {
        /** The prototype's pattern (250, 120, 250, 120, 400) with a pause, repeated. */
        val VIBRATION_PATTERN = longArrayOf(0, 250, 120, 250, 120, 400, 1100)
    }
}
