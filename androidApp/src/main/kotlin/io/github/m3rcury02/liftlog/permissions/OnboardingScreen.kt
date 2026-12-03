package io.github.m3rcury02.liftlog.permissions

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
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
    val c = Lift.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(96.dp).background(c.accent, ExpressiveShapes.sunny), contentAlignment = Alignment.Center) {
            Sym(R.drawable.ms_notifications_active_fill1, null, tint = c.onAccent, size = 44.dp)
        }
        Text(
            "Before your first rest",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Restbell rings when your rest is over, even with the screen off, the phone locked or on silent. " +
                "Android needs two permissions for that.",
            style = MaterialTheme.typography.bodyLarge,
        )
        PermissionStep(
            icon = R.drawable.ms_notifications,
            title = "Notifications",
            body =
                "Shows the countdown on your lock screen with −15\u00A0s, +15\u00A0s and Skip, " +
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
            icon = R.drawable.ms_alarm,
            title = "Alarms & reminders",
            body =
                "Lets the timer ring on time while the phone sleeps. " +
                    "Android 14 and later switch this off for new apps. " +
                    "Without it, Restbell falls back to a timer that some phones delay or stop.",
            granted = p.exactAlarms,
            action = "Open Alarms & reminders",
            onAction = { context.startActivity(permissions.exactAlarmSettingsIntent()) },
        )
        BrandButton(
            if (p.allGood) "Continue" else "Continue anyway",
            onDone,
            Modifier.fillMaxWidth().padding(top = 8.dp),
            icon = if (p.allGood) R.drawable.ms_check else null,
        )
    }
}

@Composable
private fun PermissionStep(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    granted: Boolean,
    action: String,
    onAction: () -> Unit,
) {
    val c = Lift.colors
    LiftCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(icon, tone = if (granted) Tone.GOOD else Tone.SECONDARY)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                if (granted) Tag("Allowed", Tone.GOOD, icon = R.drawable.ms_check)
            }
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            if (!granted) TonalButton(action, onAction, Modifier.fillMaxWidth())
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
    Banner(text, Tone.WARN, modifier, icon = R.drawable.ms_warning) {
        TextButton(onClick = { context.startActivity(intent) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Turn on", color = c.onWarnBg, style = MaterialTheme.typography.labelLarge)
        }
    }
}
