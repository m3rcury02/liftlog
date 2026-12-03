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
        secondary = Color(0xFF685E47),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF0E2C3),
        onSecondaryContainer = Color(0xFF221B08),
        tertiary = Color(0xFF2D6A43),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFB4F1C3),
        onTertiaryContainer = Color(0xFF00210F),
        background = Color(0xFFF6EFE4),
        onBackground = Color(0xFF1F1B13),
        surface = Color(0xFFF6EFE4),
        onSurface = Color(0xFF1F1B13),
        surfaceVariant = Color(0xFFECE1CF),
        onSurfaceVariant = Color(0xFF4E4639),
        surfaceTint = Color(0xFF6F5600),
        inverseSurface = Color(0xFF353026),
        inverseOnSurface = Color(0xFFF9EFE2),
        error = Color(0xFFA63B12),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDBCF),
        onErrorContainer = Color(0xFF3A0B00),
        outline = Color(0xFF7F7667),
        outlineVariant = Color(0xFFD5C9B6),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFE3D9C9),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFCF7EF),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFF1E8DA),
        surfaceContainerHighest = Color(0xFFE9DFCF),
    )

val DarkScheme: ColorScheme =
    darkColorScheme(
        primary = BrandYellow,
        onPrimary = Color(0xFF3E2E00),
        primaryContainer = Color(0xFF5A4300),
        onPrimaryContainer = Color(0xFFFFDF93),
        inversePrimary = Color(0xFF6F5600),
        secondary = Color(0xFFD4C5A6),
        onSecondary = Color(0xFF393019),
        secondaryContainer = Color(0xFF50462F),
        onSecondaryContainer = Color(0xFFF0E2C3),
        tertiary = Color(0xFF97D5A8),
        onTertiary = Color(0xFF00391D),
        tertiaryContainer = Color(0xFF13512F),
        onTertiaryContainer = Color(0xFFB4F1C3),
        background = Color(0xFF15130E),
        onBackground = Color(0xFFEAE1D4),
        surface = Color(0xFF15130E),
        onSurface = Color(0xFFEAE1D4),
        surfaceVariant = Color(0xFF4E4639),
        onSurfaceVariant = Color(0xFFD1C5B4),
        surfaceTint = BrandYellow,
        inverseSurface = Color(0xFFEAE1D4),
        inverseOnSurface = Color(0xFF353026),
        error = Color(0xFFFFB59B),
        onError = Color(0xFF5C1900),
        errorContainer = Color(0xFF7E2B0C),
        onErrorContainer = Color(0xFFFFDBCF),
        outline = Color(0xFF9A8F80),
        outlineVariant = Color(0xFF4E4639),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3C382F),
        surfaceDim = Color(0xFF15130E),
        surfaceContainerLowest = Color(0xFF100E09),
        surfaceContainerLow = Color(0xFF1D1A14),
        surfaceContainer = Color(0xFF221F18),
        surfaceContainerHigh = Color(0xFF2D2A22),
        surfaceContainerHighest = Color(0xFF38342C),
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
        accentSoft = if (dark) Color(0xFF3A3012) else Color(0xFFFFEFC2),
        onAccent = OnBrandYellow,
        accentText = s.primary,
        good = s.tertiary,
        goodBg = s.tertiaryContainer,
        onGoodBg = s.onTertiaryContainer,
        warn = s.error,
        warnBg = s.errorContainer,
        onWarnBg = s.onErrorContainer,
        restBg = if (dark) Color(0xFF38342C) else Color(0xFF353026),
        restFg = if (dark) Color(0xFFF5EEDF) else Color(0xFFF9EFE2),
        restTrack = if (dark) Color(0xFF55503F) else Color(0xFF5A5243),
        series = if (dark) Color(0xFF86B6FF) else Color(0xFF2C6BC4),
        plateWhite = if (dark) Color(0xFFE4E4DF) else Color(0xFFF4F4F1),
    )

val LightLift = liftColors(LightScheme, dark = false)
val DarkLift = liftColors(DarkScheme, dark = true)

/** Rounder than Material's defaults: cards at 24 dp, sheets and heroes at 32. */
val LiftShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        largeIncreased = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(32.dp),
        extraLargeIncreased = RoundedCornerShape(36.dp),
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
