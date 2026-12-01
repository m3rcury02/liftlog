package io.github.m3rcury02.liftlog.permissions

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * First launch (SPEC 7.2, DECISIONS P25): explain why the timer needs notifications and
 * "Alarms & reminders", and send the user to each.
 */
@Composable
fun OnboardingScreen(permissions: PermissionState, onDone: () -> Unit) {
    val p by permissions.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissions.refresh()
            if (!it) context.startActivity(permissions.notificationSettingsIntent())
        }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Before your first rest",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Restbell rings when your rest is over, even with the screen off, the phone locked or on silent. " +
                "Android needs two permissions for that.",
            style = MaterialTheme.typography.bodyLarge,
        )
        PermissionStep(
            title = "Notifications",
            body =
                "Shows the countdown on your lock screen with −15 s, +15 s and Skip, " +
                    "and tells you when the rest is over.",
            granted = p.notifications,
            action = "Allow notifications",
            onAction = {
                if (PermissionState.needsRuntimeNotificationPermission) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startActivity(permissions.notificationSettingsIntent())
                }
            },
        )
        PermissionStep(
            title = "Alarms & reminders",
            body =
                "Lets the timer ring on time while the phone sleeps. " +
                    "Android 14 and later switch this off for new apps. " +
                    "Without it, Restbell falls back to a timer that some phones delay or stop.",
            granted = p.exactAlarms,
            action = "Open Alarms & reminders",
            onAction = { context.startActivity(permissions.exactAlarmSettingsIntent()) },
        )
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (p.allGood) "Continue" else "Continue anyway", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionStep(title: String, body: String, granted: Boolean, action: String, onAction: () -> Unit) {
    val c = Lift.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.surface, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (granted) Text("✓ Allowed", color = c.good, fontWeight = FontWeight.Bold)
        }
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        if (!granted) {
            OutlinedButton(onClick = onAction, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Shown while a permission is missing (SPEC 7.2: "a small banner that the timer may be less
 * reliable").
 */
@Composable
fun TimerReliabilityBanner(permissions: PermissionState, modifier: Modifier = Modifier) {
    val p by permissions.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = Lift.colors
    val (text, intent) =
        when {
            !p.exactAlarms ->
                "The rest timer may ring late: Alarms & reminders is off for Restbell." to
                    permissions.exactAlarmSettingsIntent()
            !p.notifications ->
                "Notifications are off: the countdown won't show on your lock screen." to
                    permissions.notificationSettingsIntent()
            else -> return
        }
    Row(
        modifier
            .fillMaxWidth()
            .background(c.warnBg, RoundedCornerShape(10.dp))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = c.warn,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        androidx.compose.material3.TextButton(onClick = {
            context.startActivity(intent)
        }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Turn on", color = c.warn, fontWeight = FontWeight.Bold)
        }
    }
}
