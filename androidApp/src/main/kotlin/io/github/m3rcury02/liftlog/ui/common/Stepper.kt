package io.github.m3rcury02.liftlog.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay

/** A short phone: tighter spacing in the logger, so weight, reps and Done still fit during a rest. */
@Composable
fun isCompact(): Boolean = LocalConfiguration.current.screenHeightDp < 720

/** What a [StepperField]'s two buttons are called for TalkBack. */
data class StepLabels(val lower: String, val raise: String)

/**
 * A big number with − and + either side: the logger's weight and reps. The number can also be
 * typed. [label] is what TalkBack reads; [caption] is the small line under the number.
 */
@Composable
fun StepperField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    caption: String,
    steps: StepLabels,
    onStep: (Int) -> Unit,
    onIme: () -> Unit,
    fieldModifier: Modifier = Modifier,
    placeholder: String = "",
    decimal: Boolean = false,
    focusRequester: FocusRequester? = null,
    compact: Boolean = false,
) {
    val size = if (compact) 56.dp else 64.dp
    Surface(shape = MaterialTheme.shapes.large, color = Lift.colors.surface) {
        Row(
            Modifier.fillMaxWidth().padding(if (compact) 5.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepButton(R.drawable.ms_remove, steps.lower, size) { onStep(-1) }
            NumberBox(
                value = value,
                onValueChange = onValueChange,
                label = label,
                placeholder = placeholder,
                modifier = Modifier.weight(1f).then(fieldModifier),
                height = size,
                textStyle =
                    if (compact) {
                        BigNumber.copy(
                            fontSize = 34.sp,
                            lineHeight = 34.sp,
                        )
                    } else {
                        BigNumber.copy(fontSize = 40.sp, lineHeight = 40.sp)
                    },
                decimal = decimal,
                onIme = onIme,
                focusRequester = focusRequester,
                container = Color.Transparent,
                shape = RoundedCornerShape(16.dp),
                caption = caption,
            )
            StepButton(R.drawable.ms_add, steps.raise, size) { onStep(1) }
        }
    }
}

/** A round − or + button. Each step ticks in the hand; holding it down keeps stepping. */
@Composable
fun StepButton(
    @DrawableRes icon: Int,
    label: String,
    size: Dp = 64.dp,
    onStep: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val step by rememberUpdatedState {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onStep()
    }
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        repeated = false
        if (!pressed) return@LaunchedEffect
        delay(HOLD_MS)
        while (true) {
            repeated = true
            step()
            delay(REPEAT_MS)
        }
    }
    FilledIconButton(
        // Letting go after a hold is also a click: it already stepped enough.
        onClick = { if (!repeated) step() },
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.size(size),
        interactionSource = source,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) { Sym(icon, label, size = if (size >= 56.dp) 28.dp else 24.dp) }
}

private const val HOLD_MS = 450L
private const val REPEAT_MS = 110L
