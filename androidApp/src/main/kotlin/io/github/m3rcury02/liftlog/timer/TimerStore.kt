package io.github.m3rcury02.liftlog.timer

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * The running timer, kept in SharedPreferences: receivers and services read it synchronously,
 * and it survives the process being killed.
 */
class TimerStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)

    fun load(): RestTimer? {
        val end = prefs.getLong(K_END, 0L)
        val total = prefs.getInt(K_TOTAL, 0)
        if (end <= 0L || total !in 1..RestTimer.MAX_SEC) return null
        return RestTimer(
            endAtMs = end,
            totalSec = total,
            upNext = prefs.getString(K_NEXT, null),
            dayId = prefs.getString(K_DAY, null),
            alerted = prefs.getBoolean(K_ALERTED, false),
        )
    }

    fun save(t: RestTimer?) {
        prefs.edit(commit = true) {
            if (t == null) {
                clear()
            } else {
                putLong(K_END, t.endAtMs)
                putInt(K_TOTAL, t.totalSec)
                putString(K_NEXT, t.upNext)
                putString(K_DAY, t.dayId)
                putBoolean(K_ALERTED, t.alerted)
            }
        }
    }

    private companion object {
        const val K_END = "end_at_ms"
        const val K_TOTAL = "total_sec"
        const val K_NEXT = "up_next"
        const val K_DAY = "day_id"
        const val K_ALERTED = "alerted"
    }
}

/**
 * Timer sound settings (SPEC 7.2, 8.8). They belong to this phone, so they live here rather
 * than in the database or the backup file (DECISIONS P11, P36).
 */
class TimerPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("timer_prefs", Context.MODE_PRIVATE)

    var soundOn: Boolean
        get() = prefs.getBoolean("sound_on", true)
        set(v) = prefs.edit { putBoolean("sound_on", v) }

    var vibrateOn: Boolean
        get() = prefs.getBoolean("vibrate_on", true)
        set(v) = prefs.edit { putBoolean("vibrate_on", v) }

    /** "Ring in silent mode", default on: plays on the alarm stream, which silent mode doesn't mute. */
    var ringInSilent: Boolean
        get() = prefs.getBoolean("ring_in_silent", true)
        set(v) = prefs.edit { putBoolean("ring_in_silent", v) }

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(v) = prefs.edit { putBoolean("onboarding_done", v) }

    var batteryGuideShown: Boolean
        get() = prefs.getBoolean("battery_guide_shown", false)
        set(v) = prefs.edit { putBoolean("battery_guide_shown", v) }

    /**
     * "Track effort": whether the logger asks how many reps were left (RIR). Null until the
     * user chooses in Settings; the app then decides from the history (DECISIONS P64).
     */
    var trackEffort: Boolean?
        get() = if (prefs.contains("track_effort")) prefs.getBoolean("track_effort", false) else null
        set(v) = prefs.edit { if (v == null) remove("track_effort") else putBoolean("track_effort", v) }

    /** The plan helper's answers, as JSON (`LifterProfile.encode`), so they're there next time (DECISIONS P70). */
    var lifterProfile: String?
        get() = prefs.getString("lifter_profile", null)
        set(v) = prefs.edit { if (v == null) remove("lifter_profile") else putString("lifter_profile", v) }

    /** When a message for the AI was last sent or copied, epoch ms; 0 when no answer is expected (DECISIONS P77). */
    var aiSentAt: Long
        get() = prefs.getLong("ai_sent_at", 0L)
        set(v) = prefs.edit { putLong("ai_sent_at", v) }

    /** The time stamp of the last copied text that was looked at, so each is read once. */
    var aiClipSeen: Long
        get() = prefs.getLong("ai_clip_seen", 0L)
        set(v) = prefs.edit { putLong("ai_clip_seen", v) }

    /** What the message asked for (`PlanRequest.Mode`), until its plan is accepted. */
    var aiMode: String?
        get() = prefs.getString("ai_mode", null)
        set(v) = prefs.edit { if (v == null) remove("ai_mode") else putString("ai_mode", v) }

    /** The AI app used last, by package name. */
    var aiApp: String?
        get() = prefs.getString("ai_app", null)
        set(v) = prefs.edit { if (v == null) remove("ai_app") else putString("ai_app", v) }
}
