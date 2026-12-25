package io.github.m3rcury02.liftlog

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.m3rcury02.liftlog.data.PlanFile
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.ui.AppRoot
import io.github.m3rcury02.liftlog.ui.Screens
import io.github.m3rcury02.liftlog.ui.plan.CopiedAnswer
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as LiftLogApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.action == ACTION_OPEN_NEXT) {
            container.timer.dismissAlert()
            openNext = true
        }
        if (savedInstanceState == null) takeSharedText(intent)
        setContent {
            LiftLogTheme {
                var onboarded by rememberSaveable { mutableStateOf(container.prefs.onboardingDone) }
                // Where the app opens after the setup: the plan helper when the user chose "Make my plan".
                var start by rememberSaveable { mutableStateOf(Screens.WORKOUT) }
                if (!onboarded) {
                    val plan by container.plans.current.collectAsStateWithLifecycle(null)
                    OnboardingScreen(
                        container.permissions,
                        timer = container.timer,
                        hasPlan = plan != null,
                        rerun = container.prefs.onboardingDone,
                        battery = OemBatteryGuide.needsGuide,
                        sync = container.sync,
                        onBatteryShown = { container.prefs.batteryGuideShown = true },
                    ) { makePlan ->
                        container.prefs.onboardingDone = true
                        start = if (makePlan) Screens.HELPER else Screens.WORKOUT
                        onboarded = true
                    }
                } else {
                    AppRoot(
                        container,
                        startScreen = start,
                        onSetup = { onboarded = false },
                        sharedText = sharedText,
                        onSharedTextUsed = { sharedText = null },
                        openNext = openNext,
                        onOpenNextUsed = { openNext = false },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.sync.opened()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) container.sync.left()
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
        if (intent.action == ACTION_OPEN_NEXT) {
            container.timer.dismissAlert()
            openNext = true
        }
        takeSharedText(intent)
    }

    /** The clipboard can only be read by the window that has the focus (Android 10+). */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) CopiedAnswer(this, container.prefs).take()?.let { sharedText = it }
    }

    /** Text for the plan check: an AI's answer or a plan file, shared, opened or copied (DECISIONS P67, P77, P78). */
    private var sharedText by mutableStateOf<String?>(null)

    /** The "Rest over" notification was tapped: go to the next set. */
    private var openNext by mutableStateOf(false)

    private fun takeSharedText(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND && intent?.action != Intent.ACTION_VIEW) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
        if (text != null) {
            sharedText = text
            return
        }
        val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: intent.data ?: return
        lifecycleScope.launch {
            when (val f = PlanFile.read(contentResolver, file)) {
                is PlanFile.Text -> sharedText = f.text
                is PlanFile.Failed -> Toast.makeText(this@MainActivity, f.message, Toast.LENGTH_LONG).show()
            }
        }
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
