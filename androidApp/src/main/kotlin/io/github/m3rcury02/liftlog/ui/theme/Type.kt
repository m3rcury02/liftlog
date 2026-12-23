package io.github.m3rcury02.liftlog.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.R

/**
 * The prototype's three faces (DECISIONS P32), bundled because the app has no internet
 * permission. All three are variable fonts under the SIL Open Font License (assets/licenses).
 */
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Body text: Atkinson Hyperlegible Next, designed for legibility. */
val BodyFamily: FontFamily =
    FontFamily(
        variable(R.font.atkinson_next, 400),
        variable(R.font.atkinson_next, 600),
        variable(R.font.atkinson_next, 700),
        variable(R.font.atkinson_next, 800),
    )

/** Big numbers (weights, the rest clock) and headings: Big Shoulders Display, condensed and heavy. */
val DisplayFamily: FontFamily =
    FontFamily(
        variable(R.font.big_shoulders, 700),
        variable(R.font.big_shoulders, 800),
    )

/** The pasted plan and its field paths, which are code: Atkinson Hyperlegible Mono. */
val DataFamily: FontFamily =
    FontFamily(
        variable(R.font.atkinson_mono, 500),
        variable(R.font.atkinson_mono, 700),
    )

val LiftTypography =
    Typography().let { t ->
        // Material adds space between letters; Atkinson is wide enough without it.
        fun TextStyle.body() = copy(fontFamily = BodyFamily, letterSpacing = 0.sp)

        fun TextStyle.display() = copy(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold)
        t.copy(
            displayLarge = t.displayLarge.display(),
            displayMedium = t.displayMedium.display(),
            displaySmall = t.displaySmall.display(),
            headlineLarge = t.headlineLarge.display().copy(letterSpacing = 0.3.sp),
            headlineMedium = t.headlineMedium.display().copy(fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = 0.3.sp),
            headlineSmall = t.headlineSmall.display().copy(fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = 0.3.sp),
            titleLarge = t.titleLarge.body().copy(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
            titleMedium = t.titleMedium.body().copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 23.sp),
            titleSmall = t.titleSmall.body().copy(fontWeight = FontWeight.Bold),
            bodyLarge = t.bodyLarge.body().copy(fontSize = 16.sp, lineHeight = 23.sp),
            bodyMedium = t.bodyMedium.body().copy(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = t.bodySmall.body().copy(fontSize = 13.sp, lineHeight = 18.sp),
            labelLarge = t.labelLarge.body().copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
            labelMedium = t.labelMedium.body().copy(fontWeight = FontWeight.Bold),
            labelSmall = t.labelSmall.body().copy(fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp),
        )
    }

val BigNumber = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 30.sp)
val ClockNumber = TextStyle(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 52.sp)
val CapsLabel = TextStyle(fontFamily = BodyFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.5.sp)

/** Reps and weights in a line of text: figures of one width, so they don't jump as they change. */
val DataText =
    TextStyle(fontFamily = BodyFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum")
