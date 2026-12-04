package io.github.m3rcury02.liftlog

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.ui.AppRoot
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
                var onboarded by remember { mutableStateOf(container.prefs.onboardingDone) }
                if (!onboarded) {
                    OnboardingScreen(container.permissions) {
                        container.prefs.onboardingDone = true
                        onboarded = true
                    }
                } else {
                    AppRoot(
                        container,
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
