package io.github.m3rcury02.liftlog.permissions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

/**
 * Phone makers' battery savers can stop the rest timer when the app is swiped away (SPEC 7.2,
 * DECISIONS P28). Detect the common ones and send the user to the right settings screen, with a
 * fallback that always exists.
 */
object OemBatteryGuide {
    enum class Maker(val label: String) {
        XIAOMI("Xiaomi, Redmi or POCO"),
        SAMSUNG("Samsung"),
        ONEPLUS("OnePlus"),
        OPPO("Oppo or Realme"),
        VIVO("Vivo"),
        OTHER("your phone"),
    }

    fun maker(manufacturer: String = Build.MANUFACTURER): Maker =
        when (manufacturer.lowercase()) {
            "xiaomi", "redmi", "poco" -> Maker.XIAOMI
            "samsung" -> Maker.SAMSUNG
            "oneplus" -> Maker.ONEPLUS
            "oppo", "realme" -> Maker.OPPO
            "vivo", "iqoo" -> Maker.VIVO
            else -> Maker.OTHER
        }

    /** Makers whose battery savers are known to kill alarms: show the guide once (SPEC 7.2). */
    val needsGuide: Boolean get() = maker() != Maker.OTHER

    fun steps(m: Maker): String =
        when (m) {
            Maker.XIAOMI ->
                "Settings → Apps → Manage apps → Lift Log → Battery saver → No restrictions. Then turn on Autostart for Lift Log."
            Maker.SAMSUNG ->
                "Settings → Apps → Lift Log → Battery → Unrestricted. Also check Settings → Battery → Background usage limits: " +
                    "Lift Log must not be in Sleeping or Deep sleeping apps."
            Maker.ONEPLUS ->
                "Settings → Apps → Lift Log → Battery usage → Allow background activity, and turn on Auto launch."
            Maker.OPPO ->
                "Settings → Apps → Lift Log → Battery usage → Allow background activity, and turn on Auto launch."
            Maker.VIVO ->
                "Settings → Battery → Background power consumption management → Lift Log → Allow. Also allow Autostart for Lift Log."
            Maker.OTHER ->
                "Settings → Apps → Lift Log → Battery → Unrestricted (or Not optimised)."
        }

    /** Screens to try, most specific first. The last one always exists. */
    fun intents(context: Context, m: Maker): List<Intent> {
        val pkg = context.packageName
        val specific =
            when (m) {
                Maker.XIAOMI ->
                    listOf(
                        Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                            .putExtra("package_name", pkg).putExtra("package_label", "Lift Log"),
                        Intent().setComponent(
                            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                        ),
                    )
                Maker.SAMSUNG ->
                    listOf(
                        Intent().setComponent(
                            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
                        ),
                    )
                Maker.ONEPLUS ->
                    listOf(
                        Intent().setComponent(
                            ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
                        ),
                    )
                Maker.OPPO ->
                    listOf(
                        Intent().setComponent(
                            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                        ),
                    )
                Maker.VIVO ->
                    listOf(
                        Intent().setComponent(
                            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                        ),
                        Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
                    )
                Maker.OTHER -> emptyList()
            }
        return specific +
            listOf(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri()),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
    }

    /** Opens the first screen that exists. Makers rename these screens, so every attempt is guarded. */
    fun open(context: Context, m: Maker = maker()) {
        for (i in intents(context, m)) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
                // Not on this phone: try the next one.
            }
        }
    }
}

@Composable
fun BatteryGuideDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val m = OemBatteryGuide.maker()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keep the timer alive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "On ${m.label}, the battery saver can stop the rest timer when you swipe Lift Log away. " +
                        "Let it run in the background:",
                )
                Text(OemBatteryGuide.steps(m), fontWeight = FontWeight.SemiBold)
                Text("Then run timer test 2 (swipe away) again to check.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                OemBatteryGuide.open(context, m)
                onDismiss()
            }) { Text("Open settings", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
