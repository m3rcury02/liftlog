package io.github.m3rcury02.liftlog.permissions

import android.Manifest
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.sync.SyncManager
import io.github.m3rcury02.liftlog.timer.RestTimerController
import io.github.m3rcury02.liftlog.ui.common.Banner
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.settings.GoogleButton
import io.github.m3rcury02.liftlog.ui.settings.SignInOutcome
import io.github.m3rcury02.liftlog.ui.settings.rememberGoogleSignIn
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** The steps of the first-run setup (DECISIONS P69). */
enum class SetupStep { WELCOME, RING, BATTERY, TEST, READY }

/**
 * First launch (SPEC 7.2, DECISIONS P25, P69): one thing per screen. What Restbell does, the two
 * permissions the timer needs, the battery saver on phones known to stop it, a 10-second test
 * ring, then the way to a plan. Help → "Show the setup steps again" opens it again
 * ([rerun]: back on the first step closes it).
 */
@Composable
fun OnboardingScreen(
    permissions: PermissionState,
    timer: RestTimerController? = null,
    hasPlan: Boolean = false,
    rerun: Boolean = false,
    battery: Boolean = OemBatteryGuide.needsGuide,
    sync: SyncManager? = null,
    onBatteryShown: () -> Unit = {},
    onDone: (makePlan: Boolean) -> Unit,
) {
    val steps = remember(battery) { SetupStep.entries.filter { battery || it != SetupStep.BATTERY } }
    var at by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[at.coerceIn(0, steps.lastIndex)]
    val next = {
        if (step == SetupStep.BATTERY) onBatteryShown()
        at = (at + 1).coerceAtMost(steps.lastIndex)
    }
    BackHandler(enabled = at > 0 || rerun) { if (at > 0) at-- else onDone(false) }
    // Numbered steps are the ones between the welcome and the end.
    val numbered = steps.filter { it != SetupStep.WELCOME && it != SetupStep.READY }
    val number = numbered.indexOf(step)
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (number >= 0) {
            Text(
                "Step ${number + 1} of ${numbered.size}",
                style = MaterialTheme.typography.labelLarge,
                color = Lift.colors.muted,
                modifier = Modifier.testTag("setup-step"),
            )
        }
        when (step) {
            SetupStep.WELCOME -> Welcome(next)
            SetupStep.RING -> Ring(permissions, next)
            SetupStep.BATTERY -> Battery(next)
            SetupStep.TEST -> TestRing(timer, next)
            SetupStep.READY -> Ready(hasPlan, sync, onDone)
        }
    }
}

@Composable
private fun Hero(
    @DrawableRes icon: Int,
    title: String,
    body: String,
) {
    val c = Lift.colors
    Box(Modifier.size(88.dp).background(c.accent, ExpressiveShapes.sunny), contentAlignment = Alignment.Center) {
        Sym(icon, null, tint = c.onAccent, size = 40.dp)
    }
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    Text(body, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Welcome(onNext: () -> Unit) {
    Hero(
        R.drawable.ms_notifications_active_fill1,
        "Welcome to Restbell",
        "Your gym notebook and rest timer.",
    )
    Point(
        R.drawable.ms_list_alt,
        "Tells you what to lift",
        "Each day: which exercise, how heavy and how many reps. It adds weight when you’re ready.",
    )
    Point(R.drawable.ms_alarm, "Rings when your rest is over", "Even with your phone locked or on silent.")
    Point(R.drawable.ms_monitoring, "Remembers every set", "See how each lift is going, week by week.")
    Text(
        "No account needed, no ads. Your log stays on your phone, unless you choose to back it up.",
        style = MaterialTheme.typography.bodyMedium,
        color = Lift.colors.muted,
    )
    BrandButton("Set it up · 1 minute", onNext, Modifier.fillMaxWidth().testTag("setup-next"))
}

@Composable
private fun Point(
    @DrawableRes icon: Int,
    title: String,
    body: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconBadge(icon, tone = Tone.SECONDARY)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Lift.colors.muted)
        }
    }
}

@Composable
private fun Ring(permissions: PermissionState, onNext: () -> Unit) {
    val p by permissions.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissions.refresh()
            if (!it) context.startActivity(permissions.notificationSettingsIntent())
        }
    Hero(
        R.drawable.ms_alarm,
        "Let Restbell ring",
        "Restbell rings when your rest is over, even with the screen off, the phone locked or on silent. " +
            "Android needs two permissions for that. Tap each button, switch it on, and come back.",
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
    if (p.allGood) {
        BrandButton("Next", onNext, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("setup-next"), icon = R.drawable.ms_check)
    } else {
        OutlineButton("Skip for now", onNext, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("setup-next"))
    }
}

@Composable
private fun Battery(onNext: () -> Unit) {
    val context = LocalContext.current
    val m = OemBatteryGuide.maker()
    Hero(
        R.drawable.ms_battery_saver,
        "Keep the timer alive",
        (if (m == OemBatteryGuide.Maker.OTHER) "On many phones" else "On ${m.label} phones") +
            ", the battery saver can stop the rest timer when Restbell is in the background. " +
            "Allow Restbell to run in the background:",
    )
    LiftCard {
        Text(
            OemBatteryGuide.steps(m),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(18.dp),
        )
    }
    TonalButton(
        "Open battery settings",
        { OemBatteryGuide.open(context, m) },
        Modifier.fillMaxWidth().testTag("open-battery"),
        icon = R.drawable.ms_open_in_new,
    )
    Text(
        "The screens look a little different on every phone. Settings → Battery settings for this phone has these steps again.",
        style = MaterialTheme.typography.bodyMedium,
        color = Lift.colors.muted,
    )
    BrandButton("Next", onNext, Modifier.fillMaxWidth().testTag("setup-next"))
}

@Composable
private fun TestRing(timer: RestTimerController?, onNext: () -> Unit) {
    val t by (timer?.state ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    var started by rememberSaveable { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t) {
        if (t == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    Hero(
        R.drawable.ms_timer,
        "Try it",
        "Start a 10-second rest, then lock your phone and put it down. When it rings, unlock and come back here.",
    )
    val timer0 = t
    when {
        // A real rest from a workout (setup opened again from Help): leave it alone.
        !started && timer0 != null && !timer0.isOver(now) ->
            Banner("A rest timer is running. Try the test after your workout.", Tone.WARN, icon = R.drawable.ms_info)
        started && timer0 != null && !timer0.isOver(now) ->
            Banner(
                "Rings in ${timer0.secondsLeft(now)} s. Lock your phone now.",
                Tone.ACCENT,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("test-countdown"),
                icon = R.drawable.ms_timer,
            )
        else ->
            TonalButton(
                if (started) "Test again" else "Start a 10-second test",
                {
                    timer?.start(TEST_SEC, null, null)
                    started = true
                },
                Modifier.fillMaxWidth().testTag("test-ring"),
                icon = R.drawable.ms_play_circle,
            )
    }
    if (started) {
        Text(
            "Didn’t ring? Check that both permissions are on, your alarm volume is up, and the battery saver isn’t stopping " +
                "Restbell. Help has the steps.",
            style = MaterialTheme.typography.bodyMedium,
            color = Lift.colors.muted,
        )
    }
    BrandButton(
        if (started) "It rang · Next" else "Skip the test",
        {
            // Stop the test's sound and its "Rest over" notification.
            if (started) timer?.skip()
            onNext()
        },
        Modifier.fillMaxWidth().testTag("setup-next"),
    )
}

@Composable
private fun Ready(hasPlan: Boolean, sync: SyncManager?, onDone: (makePlan: Boolean) -> Unit) {
    if (hasPlan) {
        Hero(
            R.drawable.ms_check,
            "You’re all set",
            "Your plan is ready. Open today’s workout and tap the yellow “Up next” button to start.",
        )
        BrandButton("Start training", { onDone(false) }, Modifier.fillMaxWidth().testTag("setup-finish"), icon = R.drawable.ms_check)
        return
    }
    Hero(
        R.drawable.ms_auto_awesome,
        "Last step: your plan",
        "Restbell needs a training plan: which lifts on which days, with sets, reps and rest. " +
            "An AI app like ChatGPT or Gemini writes it for you from a few answers, or turns your trainer’s plan into one. " +
            "Restbell checks it before using it.",
    )
    BrandButton("Make my plan", { onDone(true) }, Modifier.fillMaxWidth().testTag("setup-plan"), icon = R.drawable.ms_auto_awesome)
    OutlineButton("Later", { onDone(false) }, Modifier.fillMaxWidth().testTag("setup-finish"))
    if (sync != null) UsedBefore(sync)
}

/** A new phone: the plan and the log can come back from Google Drive (DECISIONS P87). */
@Composable
private fun UsedBefore(sync: SyncManager) {
    val state by sync.state.collectAsStateWithLifecycle()
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Used Restbell before?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (state.account != null && !state.busy && state.problem == null) {
            Text(
                "There’s no plan in this Google account yet. Make one here, and it’s backed up from now on.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(
                "If you backed up to Google Drive, sign in to get your plan and log back.",
                style = MaterialTheme.typography.bodyMedium,
                color = Lift.colors.muted,
            )
            GoogleButton(rememberGoogleSignIn(sync), enabled = !state.busy)
            SignInOutcome(state)
        }
    }
}

private const val TEST_SEC = 10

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
                "The timer may ring late: Alarms & reminders is off." to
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
