package io.github.m3rcury02.liftlog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The prototype's colour tokens (reference/lift-log.html :root), light and dark. */
@Immutable
data class LiftColors(
    val bg: Color,
    val surface: Color,
    val sunken: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val lineStrong: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val good: Color,
    val goodBg: Color,
    val warn: Color,
    val warnBg: Color,
    val restBg: Color,
    val restFg: Color,
    val series: Color,
    val plateRed: Color = Color(0xFFC63A2F),
    val plateBlue: Color = Color(0xFF2A5DB8),
    val plateYellow: Color = Color(0xFFE2B21C),
    val plateGreen: Color = Color(0xFF2F8A4C),
    val plateWhite: Color,
    val plateSteel: Color = Color(0xFF8B9296),
)

val LightLift =
    LiftColors(
        bg = Color(0xFFECEEEB),
        surface = Color(0xFFFFFFFF),
        sunken = Color(0xFFF3F4F2),
        ink = Color(0xFF1A1E21),
        muted = Color(0xFF59626A),
        line = Color(0xFFD6DAD7),
        lineStrong = Color(0xFFB4BBB7),
        accent = Color(0xFFF6C22B),
        accentSoft = Color(0xFFFBEDB9),
        onAccent = Color(0xFF1A1E21),
        good = Color(0xFF136A43),
        goodBg = Color(0xFFDCEFE3),
        warn = Color(0xFFA3400B),
        warnBg = Color(0xFFF8E2D3),
        restBg = Color(0xFF1A1E21),
        restFg = Color(0xFFF4F5F2),
        series = Color(0xFF2A78D6),
        plateWhite = Color(0xFFF4F4F1),
    )

val DarkLift =
    LiftColors(
        bg = Color(0xFF101214),
        surface = Color(0xFF181B1E),
        sunken = Color(0xFF202428),
        ink = Color(0xFFECEEEA),
        muted = Color(0xFF9AA2A8),
        line = Color(0xFF2B3035),
        lineStrong = Color(0xFF454C52),
        accent = Color(0xFFF6C22B),
        accentSoft = Color(0xFF3B3114),
        onAccent = Color(0xFF15181A),
        good = Color(0xFF72D39F),
        goodBg = Color(0xFF15301F),
        warn = Color(0xFFF2A06A),
        warnBg = Color(0xFF3A2315),
        restBg = Color(0xFF272C31),
        restFg = Color(0xFFECEEEA),
        series = Color(0xFF3987E5),
        plateWhite = Color(0xFFE4E4DF),
    )

val LocalLiftColors = staticCompositionLocalOf { LightLift }

@Composable
fun LiftLogTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) DarkLift else LightLift
    val scheme =
        if (dark) {
            darkColorScheme(
                primary = c.accent,
                onPrimary = c.onAccent,
                primaryContainer = c.accentSoft,
                onPrimaryContainer = c.ink,
                secondary = c.ink,
                onSecondary = c.bg,
                tertiary = c.good,
                background = c.bg,
                onBackground = c.ink,
                surface = c.surface,
                onSurface = c.ink,
                surfaceVariant = c.sunken,
                onSurfaceVariant = c.muted,
                surfaceContainer = c.surface,
                surfaceContainerHigh = c.sunken,
                outline = c.lineStrong,
                outlineVariant = c.line,
                error = c.warn,
                errorContainer = c.warnBg,
            )
        } else {
            lightColorScheme(
                primary = c.accent,
                onPrimary = c.onAccent,
                primaryContainer = c.accentSoft,
                onPrimaryContainer = c.ink,
                secondary = c.ink,
                onSecondary = c.bg,
                tertiary = c.good,
                background = c.bg,
                onBackground = c.ink,
                surface = c.surface,
                onSurface = c.ink,
                surfaceVariant = c.sunken,
                onSurfaceVariant = c.muted,
                surfaceContainer = c.surface,
                surfaceContainerHigh = c.sunken,
                outline = c.lineStrong,
                outlineVariant = c.line,
                error = c.warn,
                errorContainer = c.warnBg,
            )
        }
    CompositionLocalProvider(LocalLiftColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = LiftTypography, content = content)
    }
}

object Lift {
    val colors: LiftColors
        @Composable get() = LocalLiftColors.current
}
