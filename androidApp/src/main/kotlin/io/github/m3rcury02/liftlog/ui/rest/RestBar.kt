package io.github.m3rcury02.liftlog.ui.rest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import io.github.m3rcury02.liftlog.timer.RestTimer
import io.github.m3rcury02.liftlog.timer.RestTimerMath
import io.github.m3rcury02.liftlog.ui.theme.ClockNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

/**
 * The rest bar (SPEC 8 screen 3): docked at the bottom while a timer runs, with time, progress,
 * −15/+15/Skip, up next and the sound toggle. Turns yellow at zero.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val bg = if (over) c.accent else c.restBg
    val fg = if (over) c.onAccent else c.restFg
    val clock = if (over) "+" + RestTimerMath.clock(timer.secondsOver(now)) else RestTimerMath.clock(timer.secondsLeft(now))
    var sound by remember { mutableStateOf(soundOn) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
            .semantics { paneTitle = "Rest timer" }
            .testTag("rest-bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (over) "REST OVER" else "REST", color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(
                    clock,
                    style = ClockNumber,
                    color = fg,
                    modifier =
                        Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = if (over) "Rest over" else "Rest, $clock left"
                        },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!over) BarButton("−15s", "15 seconds less", fg, onMinus)
                BarButton("+15s", "15 seconds more", fg, onPlus)
                BarButton(if (over) "Close" else "Skip", if (over) "Close the rest timer" else "Skip the rest", fg, onSkip)
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(Color.Gray.copy(alpha = 0.35f), RoundedCornerShape(2.dp))) {
            Box(
                Modifier.fillMaxWidth(
                    if (over) 1f else timer.fractionLeft(now),
                ).fillMaxHeight().background(if (over) fg else c.accent, RoundedCornerShape(2.dp)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val next = timer.upNext
            Text(
                buildAnnotatedString {
                    if (next != null) {
                        append("Up next: ")
                        val name = next.substringBeforeLast(" · ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(name) }
                        if (next.contains(" · ")) append(" · " + next.substringAfterLast(" · "))
                    }
                },
                color = fg,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .let { if (next != null) it.clickable(role = Role.Button, onClickLabel = "Go to it", onClick = onUpNext) else it }
                        .padding(top = 14.dp),
            )
            BarButton(
                if (sound) "Sound on" else "Sound off",
                "Timer sound",
                fg,
                onClick = {
                    sound = !sound
                    onSound(sound)
                },
                state = if (sound) "On" else "Off",
            )
        }
    }
}

@Composable
private fun BarButton(text: String, label: String, fg: Color, onClick: () -> Unit, state: String? = null) {
    Text(
        text,
        color = fg,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = label
                    if (state != null) stateDescription = state
                }
                .border(1.dp, fg, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 14.dp),
    )
}
