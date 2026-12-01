package io.github.m3rcury02.liftlog.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.m3rcury02.liftlog.timer.AlarmScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Permissions(val notifications: Boolean, val exactAlarms: Boolean) {
    val allGood: Boolean get() = notifications && exactAlarms
}

/**
 * The two permissions the timer needs (SPEC 7.2, DECISIONS P25). Re-checked whenever the app
 * comes to the front, since both can be changed in system settings at any time.
 */
class PermissionState(private val context: Context, private val scheduler: AlarmScheduler) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<Permissions> = _state.asStateFlow()

    fun refresh() {
        _state.value = read()
    }

    private fun read() = Permissions(notifications = notificationsAllowed(), exactAlarms = scheduler.canScheduleExact())

    private fun notificationsAllowed(): Boolean {
        val runtime =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        return runtime && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** "Alarms & reminders" for this app. */
    fun exactAlarmSettingsIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
        } else {
            appDetailsIntent()
        }

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun appDetailsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

    companion object {
        val needsRuntimeNotificationPermission: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}
