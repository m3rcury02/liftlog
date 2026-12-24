package io.github.m3rcury02.liftlog.debug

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.permissions.TimerReliabilityBanner
import io.github.m3rcury02.liftlog.timer.RestTimerMath
import io.github.m3rcury02.liftlog.timer.TimerMode
import io.github.m3rcury02.liftlog.ui.theme.ClockNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Debug-only tools (DECISIONS P33). */
object DebugTools {
    const val ENABLED = true

    /** The store screenshots turn the menu off: people who install the app never see it. */
    var showMenu = true

    /** Debug menu items: load the lifter's real history (examples/, bundled as debug assets) and the timer test. */
    fun menu(
        container: AppContainer,
        scope: CoroutineScope,
        message: (String) -> Unit,
        openTimerTest: () -> Unit,
    ): List<Pair<String, () -> Unit>> {
        if (!showMenu) return emptyList()
        return listOf(
            "Load sample backup (debug)" to {
                scope.launch { message(loadSampleBackup(container)) }
                Unit
            },
            "Rest timer test (debug)" to openTimerTest,
        )
    }

    suspend fun loadSampleBackup(container: AppContainer): String =
        withContext(Dispatchers.IO) {
            val text = container.appContext.assets.open("history-backup.json").bufferedReader().use { it.readText() }
            val p = container.backups.preview(text)
            val b = p.check.backup ?: return@withContext "The sample backup has errors: ${p.check.errors.firstOrNull()}"
            val m = p.merge!!
            if (m.nothingToAdd) return@withContext "The sample backup is already loaded."
            container.backups.apply(b, m, System.currentTimeMillis())
            "Loaded ${m.addEntries.size} entries (${m.setsToAdd} sets)" + if (m.adoptPlan) " and the plan." else "."
        }

    /**
     * Milestone 1's bare timer screen: proves the rest timer rings with the screen off before
     * anything else is built. Run the protocol in docs/timer-tests.md with it.
     */
    @Composable
    fun TimerTestScreen(container: AppContainer) {
        val timer = container.timer
        val t by timer.state.collectAsStateWithLifecycle()
        val mode by timer.mode.collectAsStateWithLifecycle()
        val perms by container.permissions.state.collectAsStateWithLifecycle()
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                delay(250)
            }
        }
        val c = Lift.colors
        val context = LocalContext.current
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Rest timer test", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                "Start a timer, then lock the phone straight away. Record the result in docs/timer-tests.md.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
            )
            TimerReliabilityBanner(container.permissions)

            val timer0 = t
            val over = timer0 != null && timer0.isOver(now)
            val clock =
                when {
                    timer0 == null -> "–:––"
                    over -> "+" + RestTimerMath.clock(timer0.secondsOver(now))
                    else -> RestTimerMath.clock(timer0.secondsLeft(now))
                }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(if (over) c.accent else c.restBg, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val fg = if (over) c.onAccent else c.restFg
                Text(if (over) "REST OVER" else "REST", color = fg, fontWeight = FontWeight.Bold)
                Text(
                    clock,
                    style = ClockNumber,
                    color = fg,
                    modifier =
                        Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = if (timer0 == null) "No timer running" else "Rest $clock"
                        },
                )
                if (timer0 != null) {
                    LinearProgressIndicator(
                        progress = { timer0.fractionLeft(now) },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = fg.copy(alpha = 0.3f),
                    )
                    timer0.upNext?.let { Text("Up next: $it", color = fg) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 90, 180).forEach { s ->
                    Button(
                        onClick = { timer.start(s, "Leg press · set 2", null) },
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    ) { Text("$s s", fontWeight = FontWeight.Bold) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { timer.adjust(-15) },
                    enabled = timer0 != null && !over,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("−15 s") }
                OutlinedButton(
                    onClick = { timer.adjust(15) },
                    enabled = timer0 != null,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("+15 s") }
                OutlinedButton(
                    onClick = { timer.skip() },
                    enabled = timer0 != null,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(if (over) "Close" else "Skip") }
            }

            Text("Status", style = MaterialTheme.typography.titleMedium)
            Status("Timer mode", if (mode == TimerMode.EXACT_ALARM) "Exact alarm" else "Fallback service")
            Status("Alarms & reminders", if (perms.exactAlarms) "Allowed" else "Off")
            Status("Notifications", if (perms.notifications) "Allowed" else "Off")
            if (!perms.exactAlarms) {
                OutlinedButton(
                    onClick = { context.startActivity(container.permissions.exactAlarmSettingsIntent()) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Open Alarms & reminders") }
            }

            Text("Sound", style = MaterialTheme.typography.titleMedium)
            Toggle("Timer sound", container.prefs.soundOn) { container.prefs.soundOn = it }
            Toggle("Ring in silent mode", container.prefs.ringInSilent) { container.prefs.ringInSilent = it }
            Toggle("Vibration", container.prefs.vibrateOn) { container.prefs.vibrateOn = it }
        }
    }

    @Composable
    private fun Status(label: String, value: String) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Text(value, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun Toggle(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
        var on by remember { mutableStateOf(initial) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = {
                on = it
                onChange(it)
            })
        }
    }
}
