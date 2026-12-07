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

    /**
     * Lifts skipped today (DECISIONS P73) as "dayId|exerciseId" keys. Stored with the date, so a
     * skip lasts through Android closing the app mid-workout and is gone the next day.
     */
    fun skipped(today: String): Set<String> {
        val lines = prefs.getString("skipped_today", null)?.lines().orEmpty()
        return if (lines.firstOrNull() == today) lines.drop(1).filter { it.isNotBlank() }.toSet() else emptySet()
    }

    fun setSkipped(today: String, keys: Set<String>) =
        prefs.edit {
            if (keys.isEmpty()) remove("skipped_today") else putString("skipped_today", (listOf(today) + keys.sorted()).joinToString("\n"))
        }

    /** When the user last saved a backup file (epoch ms), or 0 for never (DECISIONS P75). */
    var lastBackupAt: Long
        get() = prefs.getLong("last_backup_at", 0L)
        set(v) = prefs.edit { putLong("last_backup_at", v) }

    /** "Not now" on the backup reminder: no reminder before this date (ISO "2026-12-14"), or null. */
    var backupReminderSnoozedUntil: String?
        get() = prefs.getString("backup_snoozed_until", null)
        set(v) = prefs.edit { if (v == null) remove("backup_snoozed_until") else putString("backup_snoozed_until", v) }

    /** The plan helper's answers, as JSON (`LifterProfile.encode`), so they're there next time (DECISIONS P70). */
    var lifterProfile: String?
        get() = prefs.getString("lifter_profile", null)
        set(v) = prefs.edit { if (v == null) remove("lifter_profile") else putString("lifter_profile", v) }
}
