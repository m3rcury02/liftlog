package io.github.m3rcury02.liftlog

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.permissions.SetupNext
import io.github.m3rcury02.liftlog.ui.AppRoot
import io.github.m3rcury02.liftlog.ui.Screens
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme

class MainActivity : ComponentActivity() {
    private val container get() = (application as LiftLogApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.action == ACTION_OPEN_NEXT) container.timer.dismissAlert()
        if (savedInstanceState == null) takeSharedText(intent)
        setContent {
            LiftLogTheme {
                var onboarded by rememberSaveable { mutableStateOf(container.prefs.onboardingDone) }
                // Where the app opens after the setup: the plan helper or the ready-made plans when the user chose one.
                var start by rememberSaveable { mutableStateOf(Screens.WORKOUT) }
                if (!onboarded) {
                    val plan by container.plans.current.collectAsStateWithLifecycle(null)
                    OnboardingScreen(
                        container.permissions,
                        timer = container.timer,
                        hasPlan = plan != null,
                        rerun = container.prefs.onboardingDone,
                        battery = OemBatteryGuide.needsGuide,
                        onBatteryShown = { container.prefs.batteryGuideShown = true },
                    ) { next ->
                        container.prefs.onboardingDone = true
                        start =
                            when (next) {
                                SetupNext.HELPER -> Screens.HELPER
                                SetupNext.STARTERS -> Screens.STARTERS
                                SetupNext.WORKOUT -> Screens.WORKOUT
                            }
                        onboarded = true
                    }
                } else {
                    AppRoot(
                        container,
                        startScreen = start,
                        onSetup = { onboarded = false },
                        sharedText = sharedText,
                        onSharedTextUsed = { sharedText = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions can change in system settings at any time (SPEC 7.2: re-check in onResume).
        container.permissions.refresh()
        container.timer.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Tapping "Rest over" counts as dismissing the alert.
        if (intent.action == ACTION_OPEN_NEXT) container.timer.dismissAlert()
        takeSharedText(intent)
    }

    /** Text shared to Restbell (an AI's answer), waiting to be checked as a plan (DECISIONS P67). */
    private var sharedText by mutableStateOf<String?>(null)

    private fun takeSharedText(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { sharedText = it }
    }

    companion object {
        const val ACTION_OPEN_NEXT = "io.github.m3rcury02.liftlog.action.OPEN_NEXT_SET"

        /** Opens the app on the next set (SPEC 7.1: tapping the alert). */
        fun openNextSetIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_NEXT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
