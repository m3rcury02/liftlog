package io.github.m3rcury02.liftlog.ui.common

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.BuildConfig
import io.github.m3rcury02.liftlog.timer.TimerMode

/**
 * "Report a problem" and "Check for updates" (DECISIONS P74). Restbell has no internet
 * permission, so both open a page in the browser, and only when the user taps. A report carries
 * the phone and timer details below and whatever the user types; nothing is sent unless they
 * submit it on GitHub. No plan, lift or log ever goes in it.
 */
object Support {
    const val REPO = "https://github.com/m3rcury02/liftlog"
    private const val PLAY_STORE = "com.android.vending"

    /** What a timer problem depends on: the app, the phone, and the timer's permissions and settings. */
    data class Details(
        val app: String,
        val android: String,
        val phone: String,
        val timerMode: TimerMode,
        val exactAlarms: Boolean,
        val notifications: Boolean,
        val batteryUnrestricted: Boolean?,
        val sound: Boolean,
        val ringInSilent: Boolean,
        val vibrate: Boolean,
    ) {
        fun lines(): List<String> =
            listOf(
                "Restbell $app",
                "Android $android",
                "Phone: $phone",
                "Timer: " + (if (timerMode == TimerMode.EXACT_ALARM) "exact alarm" else "backup mode") +
                    " · Alarms & reminders: ${onOff(exactAlarms, "allowed", "off")}" +
                    " · Notifications: ${onOff(notifications, "allowed", "off")}" +
                    " · Battery: " +
                    when (batteryUnrestricted) {
                        true -> "unrestricted"
                        false -> "optimised"
                        null -> "unknown"
                    },
                "Sound: ${onOff(sound)} · Ring in silent mode: ${onOff(ringInSilent)} · Vibration: ${onOff(vibrate)}",
            )

        private fun onOff(b: Boolean, on: String = "on", off: String = "off") = if (b) on else off
    }

    fun details(c: AppContainer): Details {
        val perms = c.permissions.state.value
        val power = c.appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return Details(
            app = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}${if (BuildConfig.DEBUG) ", debug" else ""})",
            android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            phone = "${Build.MANUFACTURER} ${Build.MODEL}",
            timerMode = c.timer.mode.value,
            exactAlarms = perms.exactAlarms,
            notifications = perms.notifications,
            batteryUnrestricted = power?.isIgnoringBatteryOptimizations(c.appContext.packageName),
            sound = c.prefs.soundOn,
            ringInSilent = c.prefs.ringInSilent,
            vibrate = c.prefs.vibrateOn,
        )
    }

    /** The text of a new GitHub issue: three questions to answer, then the details. */
    fun issueBody(d: Details): String =
        buildString {
            append("**What happened?**\n\n\n")
            append("**What did you expect instead?**\n\n\n")
            append("**How can it be made to happen again?** (if you know)\n\n\n")
            append("---\n")
            append("Phone details, filled in by Restbell. Nothing else from your phone is included:\n")
            d.lines().forEach { append("- ").append(it).append('\n') }
        }

    fun issueUri(d: Details): Uri =
        Uri.parse("$REPO/issues/new?body=" + Uri.encode(issueBody(d)))

    /** Opens a new GitHub issue with the details filled in. Returns a message to show when that can't be done. */
    fun report(context: Context, c: AppContainer): String? {
        val d = details(c)
        if (Links.open(context, issueUri(d))) return null
        return if (copyToClipboard(context, "Restbell phone details", issueBody(d))) {
            "No browser on this phone. The phone details are copied, ready to paste into a report."
        } else {
            "No browser on this phone."
        }
    }

    /** Opens where updates come from. Returns a message to show when that can't be done. */
    fun checkForUpdates(context: Context): String? =
        if (Links.open(context, updatesUri(context))) null else "No browser on this phone. New versions are on $REPO/releases"

    /** Where updates come from: the Play Store listing if Play installed the app, else the GitHub releases page. */
    fun updatesUri(context: Context): Uri =
        if (installer(context) == PLAY_STORE) {
            Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
        } else {
            Uri.parse("$REPO/releases")
        }

    private fun installer(context: Context): String? =
        runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()
}
