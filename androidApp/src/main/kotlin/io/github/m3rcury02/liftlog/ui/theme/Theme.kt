package io.github.m3rcury02.liftlog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The app's own colour roles on top of Material's scheme (DECISIONS P63). Most map straight to a
 * scheme role; the rest are the brand yellow, the rest panel and the plate colours.
 * Every text pair here is at least 4.5:1 (checked when the tokens were chosen).
 */
@Immutable
data class LiftColors(
    /** Page background. */
    val bg: Color,
    /** Cards. */
    val surface: Color,
    /** Fields and panels inside a card. */
    val sunken: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val lineStrong: Color,
    /** The brand yellow, as a fill (never as text on a light background). */
    val accent: Color,
    /** A pale yellow wash for "this week" banners and the next lift. */
    val accentSoft: Color,
    val onAccent: Color,
    /** Text that has to read as yellow: dark gold in light mode, the brand yellow in dark. */
    val accentText: Color,
    val good: Color,
    val goodBg: Color,
    val onGoodBg: Color,
    val warn: Color,
    val warnBg: Color,
    val onWarnBg: Color,
    val restBg: Color,
    val restFg: Color,
    val restTrack: Color,
    val series: Color,
    val plateRed: Color = Color(0xFFC63A2F),
    val plateBlue: Color = Color(0xFF2A5DB8),
    val plateYellow: Color = Color(0xFFE2B21C),
    val plateGreen: Color = Color(0xFF2F8A4C),
    val plateWhite: Color,
    val plateSteel: Color = Color(0xFF8B9296),
)

private val BrandYellow = Color(0xFFF6C22B)
private val OnBrandYellow = Color(0xFF261A00)

val LightScheme: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF6F5600),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = BrandYellow,
        onPrimaryContainer = OnBrandYellow,
        inversePrimary = BrandYellow,
        secondary = Color(0xFF5F5B50),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFECE9E1),
        onSecondaryContainer = Color(0xFF1B1A16),
        tertiary = Color(0xFF2D6A43),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD3F2DB),
        onTertiaryContainer = Color(0xFF07341B),
        background = Color(0xFFF5F4F0),
        onBackground = Color(0xFF1A1916),
        surface = Color(0xFFF5F4F0),
        onSurface = Color(0xFF1A1916),
        surfaceVariant = Color(0xFFE6E3DA),
        onSurfaceVariant = Color(0xFF58554B),
        surfaceTint = Color(0xFF6F5600),
        inverseSurface = Color(0xFF23221E),
        inverseOnSurface = Color(0xFFF5F3EC),
        error = Color(0xFFA63B12),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFE1D6),
        onErrorContainer = Color(0xFF3A0B00),
        outline = Color(0xFF7E7A6E),
        outlineVariant = Color(0xFFDAD7CD),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFDEDCD4),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAF9F6),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFEFEDE7),
        surfaceContainerHighest = Color(0xFFE6E3DB),
    )

val DarkScheme: ColorScheme =
    darkColorScheme(
        primary = BrandYellow,
        onPrimary = Color(0xFF3E2E00),
        primaryContainer = Color(0xFF5A4300),
        onPrimaryContainer = Color(0xFFFFDF93),
        inversePrimary = Color(0xFF6F5600),
        secondary = Color(0xFFCCC8BC),
        onSecondary = Color(0xFF393019),
        secondaryContainer = Color(0xFF34332D),
        onSecondaryContainer = Color(0xFFECE9E0),
        tertiary = Color(0xFF97D5A8),
        onTertiary = Color(0xFF00391D),
        tertiaryContainer = Color(0xFF173A25),
        onTertiaryContainer = Color(0xFFB4F1C3),
        background = Color(0xFF0F0F0D),
        onBackground = Color(0xFFF1EFE8),
        surface = Color(0xFF0F0F0D),
        onSurface = Color(0xFFF1EFE8),
        surfaceVariant = Color(0xFF45433B),
        onSurfaceVariant = Color(0xFFB9B5A9),
        surfaceTint = BrandYellow,
        inverseSurface = Color(0xFFF1EFE8),
        inverseOnSurface = Color(0xFF23221E),
        error = Color(0xFFFFB59B),
        onError = Color(0xFF5C1900),
        errorContainer = Color(0xFF4F2010),
        onErrorContainer = Color(0xFFFFDBCF),
        outline = Color(0xFF928E82),
        outlineVariant = Color(0xFF3C3A33),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3A3933),
        surfaceDim = Color(0xFF0F0F0D),
        surfaceContainerLowest = Color(0xFF090908),
        surfaceContainerLow = Color(0xFF151512),
        surfaceContainer = Color(0xFF1B1B18),
        surfaceContainerHigh = Color(0xFF282723),
        surfaceContainerHighest = Color(0xFF34332E),
    )

private fun liftColors(s: ColorScheme, dark: Boolean) =
    LiftColors(
        bg = s.background,
        surface = s.surfaceContainer,
        sunken = s.surfaceContainerHigh,
        ink = s.onSurface,
        muted = s.onSurfaceVariant,
        line = s.outlineVariant,
        lineStrong = s.outline,
        accent = BrandYellow,
        accentSoft = if (dark) Color(0xFF302A12) else Color(0xFFFFF2CC),
        onAccent = OnBrandYellow,
        accentText = s.primary,
        good = s.tertiary,
        goodBg = s.tertiaryContainer,
        onGoodBg = s.onTertiaryContainer,
        warn = s.error,
        warnBg = s.errorContainer,
        onWarnBg = s.onErrorContainer,
        restBg = if (dark) Color(0xFF282723) else Color(0xFF1C1B18),
        restFg = if (dark) Color(0xFFF1EFE8) else Color(0xFFF7F5EE),
        restTrack = Color(0xFF45433B),
        series = if (dark) Color(0xFF86B6FF) else Color(0xFF2C6BC4),
        plateWhite = if (dark) Color(0xFFE4E4DF) else Color(0xFFF4F4F1),
    )

val LightLift = liftColors(LightScheme, dark = false)
val DarkLift = liftColors(DarkScheme, dark = true)

/** Rounder than Material's defaults: cards at 24 dp, heroes and the bottom panel at 28. */
val LiftShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        largeIncreased = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(28.dp),
        extraLargeIncreased = RoundedCornerShape(32.dp),
        extraExtraLarge = RoundedCornerShape(48.dp),
    )

val LocalLiftColors = staticCompositionLocalOf { LightLift }

/**
 * Material 3 Expressive: the expressive motion scheme (springy, slightly overshooting), the
 * shapes above, the bundled fonts and the warm scheme. A root [Surface] gives every screen the
 * right text colour; without it, text on screens with no Scaffold came out black in dark mode.
 */
@Composable
fun LiftLogTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) DarkLift else LightLift
    val scheme = if (dark) DarkScheme else LightScheme
    CompositionLocalProvider(LocalLiftColors provides c) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = LiftShapes,
            typography = LiftTypography,
        ) {
            Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                content()
            }
        }
    }
}

object Lift {
    val colors: LiftColors
        @Composable get() = LocalLiftColors.current
}
