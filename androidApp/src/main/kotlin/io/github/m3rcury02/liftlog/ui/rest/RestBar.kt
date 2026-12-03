package io.github.m3rcury02.liftlog.ui.rest

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.timer.RestTimer
import io.github.m3rcury02.liftlog.timer.RestTimerMath
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.theme.ClockNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

/**
 * The rest bar (SPEC 8 screen 3): a floating panel at the bottom while a timer runs, with the
 * time, a wavy progress line, −15/+15/Skip, up next and the sound toggle. Turns yellow at zero.
 */
@Composable
fun RestBar(
    timer: RestTimer,
    soundOn: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onSkip: () -> Unit,
    onUpNext: () -> Unit,
    onSound: (Boolean) -> Unit,
) {
    val c = Lift.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val over = timer.isOver(now)
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val bg by animateColorAsState(if (over) c.accent else c.restBg, effects, label = "rest-bg")
    val fg by animateColorAsState(if (over) c.onAccent else c.restFg, effects, label = "rest-fg")
    val clock = if (over) "+" + RestTimerMath.clock(timer.secondsOver(now)) else RestTimerMath.clock(timer.secondsLeft(now))
    var sound by remember { mutableStateOf(soundOn) }

    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth().semantics { paneTitle = "Rest timer" }.testTag("rest-bar"),
            shape = MaterialTheme.shapes.extraLarge,
            color = bg,
            contentColor = fg,
            shadowElevation = 8.dp,
        ) {
            Column(
                Modifier.padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (over) "Rest over" else "Rest", style = MaterialTheme.typography.labelLarge, color = fg)
                        Text(
                            clock,
                            style = ClockNumber,
                            color = fg,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 30.sp, maxFontSize = ClockNumber.fontSize),
                            modifier =
                                Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = if (over) "Rest over" else "Rest, $clock left"
                                },
                        )
                    }
                    if (!over) BarButton("−15s", "15 seconds less", fg, onMinus)
                    BarButton("+15s", "15 seconds more", fg, onPlus)
                    BarButton(if (over) "Close" else "Skip", if (over) "Close the rest timer" else "Skip the rest", fg, onSkip)
                }
                if (!over) {
                    LinearWavyProgressIndicator(
                        progress = { timer.fractionLeft(now) },
                        modifier = Modifier.fillMaxWidth().padding(end = 10.dp, top = 2.dp).clearAndSetSemantics { },
                        color = c.accent,
                        trackColor = c.restTrack,
                        // A still wave: a constantly moving one would pull the eye for the whole rest.
                        waveSpeed = 0.dp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val next = timer.upNext
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .let {
                                if (next !=
                                    null
                                ) {
                                    it.clickable(role = Role.Button, onClickLabel = "Go to it", onClick = onUpNext)
                                } else {
                                    it
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (next != null) {
                            Text(
                                buildAnnotatedString {
                                    append("Up next: ")
                                    val name = next.substringBeforeLast(" · ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(name) }
                                    if (next.contains(" · ")) append(" · " + next.substringAfterLast(" · "))
                                },
                                color = fg,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Sym(R.drawable.ms_chevron_right, null, tint = fg, size = 20.dp)
                        }
                    }
                    IconToggleButton(
                        checked = sound,
                        onCheckedChange = {
                            sound = it
                            onSound(it)
                        },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors =
                            IconButtonDefaults.iconToggleButtonColors(
                                contentColor = fg,
                                checkedContainerColor = fg.copy(alpha = 0.14f),
                                checkedContentColor = fg,
                            ),
                        modifier = Modifier.semantics { stateDescription = if (sound) "On" else "Off" },
                    ) {
                        Sym(if (sound) R.drawable.ms_volume_up else R.drawable.ms_volume_off, "Timer sound")
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(text: String, label: String, fg: Color, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = fg.copy(alpha = 0.14f), contentColor = fg),
        contentPadding = PaddingValues(horizontal = 11.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}
