package io.github.m3rcury02.liftlog.ui.rest

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.timer.RestTimer
import io.github.m3rcury02.liftlog.timer.RestTimerMath
import io.github.m3rcury02.liftlog.ui.common.isCompact
import io.github.m3rcury02.liftlog.ui.theme.ClockNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

/** The time now, four times a second while a rest is shown. */
@Composable
private fun rememberNow(timer: RestTimer?): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (timer != null) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    return now
}

/**
 * The rest on the main screens (SPEC 8 screen 3, DECISIONS P84): one floating row with the time,
 * what's next and Skip. Tapping it opens the next set, where all the controls are. Yellow at zero.
 */
@Composable
fun RestBar(timer: RestTimer, onSkip: () -> Unit, onOpen: () -> Unit) {
    val c = Lift.colors
    val now = rememberNow(timer)
    val over = timer.isOver(now)
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val bg by animateColorAsState(if (over) c.accent else c.restBg, effects, label = "rest-bg")
    val fg by animateColorAsState(if (over) c.onAccent else c.restFg, effects, label = "rest-fg")
    Surface(
        onClick = onOpen,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics {
                    paneTitle = "Rest timer"
                    onClick("Open the next set", null)
                }.testTag("rest-bar"),
        shape = MaterialTheme.shapes.large,
        color = bg,
        contentColor = fg,
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(
                Modifier.padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Clock(timer, now, fg, ClockNumber.copy(fontSize = 38.sp, lineHeight = 40.sp), 28.sp)
                Column(Modifier.weight(1f)) {
                    Text(if (over) "Rest over" else "Rest", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f))
                    Text(
                        timer.upNext ?: "Back to your workout",
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SkipButton(over, fg, onSkip)
            }
            if (!over) RestLine(timer, now, Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp))
        }
    }
}

/**
 * The logger's bottom panel: [action] (Done), with the rest above it while one runs: the time in
 * big figures, −15, +15 and Skip, all in reach of a thumb. [action] is told whether the panel is
 * yellow (the rest is over), so its button can stand out from it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestDock(timer: RestTimer?, onAdjust: (Int) -> Unit, onSkip: () -> Unit, action: @Composable (onYellow: Boolean) -> Unit) {
    val c = Lift.colors
    val now = rememberNow(timer)
    val over = timer?.isOver(now) == true
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val bg by animateColorAsState(
        when {
            over -> c.accent
            timer != null -> c.restBg
            else -> MaterialTheme.colorScheme.background
        },
        effects,
        label = "dock-bg",
    )
    val fg = if (over) c.onAccent else c.restFg
    // With the keyboard up there's only room for the button.
    val typing = WindowInsets.isImeVisible
    val gap = if (isCompact()) 8.dp else 12.dp
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = bg,
        shadowElevation = if (timer != null) 8.dp else 0.dp,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = if (timer != null) 10.dp else 4.dp, bottom = gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            if (timer != null && !typing) {
                Column(
                    Modifier.semantics { paneTitle = "Rest timer" }.testTag("rest-bar"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (over) "Rest over" else "Rest",
                                style = MaterialTheme.typography.labelMedium,
                                color = fg.copy(alpha = 0.8f),
                            )
                            Clock(timer, now, fg, ClockNumber, 34.sp)
                        }
                        if (!over) BarButton("−15s", "15 seconds less", fg) { onAdjust(-15) }
                        BarButton("+15s", "15 seconds more", fg) { onAdjust(15) }
                        SkipButton(over, fg, onSkip)
                    }
                    if (!over) RestLine(timer, now, Modifier.padding(horizontal = 6.dp))
                }
            }
            action(over)
        }
    }
}

@Composable
private fun Clock(timer: RestTimer, now: Long, color: Color, style: TextStyle, min: TextUnit) {
    val over = timer.isOver(now)
    val text = if (over) "+" + RestTimerMath.clock(timer.secondsOver(now)) else RestTimerMath.clock(timer.secondsLeft(now))
    Text(
        text,
        style = style,
        color = color,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = min, maxFontSize = style.fontSize),
        modifier =
            Modifier.semantics {
                // Spoken once, when the rest ends; reading out every second would talk over everything.
                if (over) liveRegion = LiveRegionMode.Polite
                contentDescription = if (over) "Rest over" else "Rest, $text left"
            },
    )
}

@Composable
private fun RestLine(timer: RestTimer, now: Long, modifier: Modifier) {
    val c = Lift.colors
    LinearProgressIndicator(
        progress = { timer.fractionLeft(now) },
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { },
        color = c.accent,
        trackColor = c.restTrack,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
private fun SkipButton(over: Boolean, fg: Color, onSkip: () -> Unit) =
    BarButton(if (over) "Close" else "Skip", if (over) "Close the rest timer" else "Skip the rest", fg, onSkip)

@Composable
private fun BarButton(text: String, label: String, fg: Color, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = fg.copy(alpha = 0.14f), contentColor = fg),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}
