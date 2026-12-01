package io.github.m3rcury02.liftlog.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Big numbers (weights, the rest clock): condensed and heavy, like the prototype's display face. */
val DisplayFamily: FontFamily = FontFamily.SansSerif

/** Reps and plate numbers: tabular figures. */
val DataFamily: FontFamily = FontFamily.Monospace

val LiftTypography =
    Typography().let { t ->
        t.copy(
            bodyLarge = t.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp),
            bodyMedium = t.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
            labelSmall = t.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
        )
    }

val BigNumber =
    TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 30.sp)
val ClockNumber =
    TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 40.sp)
val CapsLabel = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.8.sp)
