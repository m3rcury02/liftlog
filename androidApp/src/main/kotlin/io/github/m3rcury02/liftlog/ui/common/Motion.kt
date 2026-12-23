package io.github.m3rcury02.liftlog.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shows [content], and lets it fade and slide in each time [on] changes. Only the new content is
 * ever composed: a cross-fade would keep the old screen alive for a moment, with its effects and
 * its messages still running.
 */
@Composable
fun Arrive(on: Any?, modifier: Modifier = Modifier, fromX: Dp = 0.dp, fromY: Dp = 0.dp, content: @Composable () -> Unit) {
    val first = remember { booleanArrayOf(true) }
    key(on) {
        val shown = remember { Animatable(if (first[0]) 1f else 0f).also { first[0] = false } }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(ARRIVE_MS, easing = EaseOutCubic)) }
        Box(
            modifier.graphicsLayer {
                alpha = shown.value
                translationX = (1 - shown.value) * fromX.toPx()
                translationY = (1 - shown.value) * fromY.toPx()
            },
        ) { content() }
    }
}

/** Fades the top edge of a scrolling area into [color], so cards don't look cut off under the header. */
fun Modifier.softTop(color: Color, size: Dp = 12.dp): Modifier =
    drawWithContent {
        drawContent()
        val h = size.toPx()
        drawRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), endY = h), size = Size(this.size.width, h))
    }

private const val ARRIVE_MS = 240
