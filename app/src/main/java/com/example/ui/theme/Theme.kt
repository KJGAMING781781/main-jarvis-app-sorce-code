package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.HudThemeColor

@Immutable
data class JarvisHudPalette(
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentTertiary: Color,
    val accentGlow: Color,
    val panelBorder: Color,
    val panelFillTop: Color,
    val panelFillBottom: Color,
    val subCardFill: Color,
    val voidBackground: Color,
    val deepBackground: Color,
    val navBackground: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerFill: Color
)

private val CyanHudPalette = JarvisHudPalette(
    accentPrimary = NeonCyan,
    accentSecondary = ElectricBlue,
    accentTertiary = ArcViolet,
    accentGlow = Color(0x5500F0FF),
    panelBorder = Color(0xCC00D8FF),
    panelFillTop = HudCardGlassTop,
    panelFillBottom = HudCardGlassBottom,
    subCardFill = HudSubCardBg,
    voidBackground = HudVoidBlack,
    deepBackground = HudDeepNavy,
    navBackground = HudNavBg,
    textPrimary = HudTextPrimary,
    textSecondary = HudTextSecondary,
    textMuted = HudTextMuted,
    divider = HudDivider,
    success = HudEmerald,
    warning = HudAmber,
    danger = HudCrimson,
    dangerFill = HudCrimsonDark
)

private val BlueHudPalette = JarvisHudPalette(
    accentPrimary = BlueBright,
    accentSecondary = NeonCyan,
    accentTertiary = ArcViolet,
    accentGlow = Color(0x553B82F6),
    panelBorder = Color(0xCC3B82F6),
    panelFillTop = Color(0xCC0C1D42),
    panelFillBottom = Color(0xB8040B1C),
    subCardFill = Color(0xAA071330),
    voidBackground = HudVoidBlack,
    deepBackground = Color(0xFF03091A),
    navBackground = HudNavBg,
    textPrimary = HudTextPrimary,
    textSecondary = HudTextSecondary,
    textMuted = HudTextMuted,
    divider = Color(0x3360A5FA),
    success = HudEmerald,
    warning = HudAmber,
    danger = HudCrimson,
    dangerFill = HudCrimsonDark
)

val LocalJarvisPalette = staticCompositionLocalOf { CyanHudPalette }

@Composable
fun JarvisTheme(
    themeColor: HudThemeColor = HudThemeColor.CYAN,
    content: @Composable () -> Unit
) {
    val hudPalette = when (themeColor) {
        HudThemeColor.CYAN -> CyanHudPalette
        HudThemeColor.BLUE -> BlueHudPalette
    }

    val colorScheme = darkColorScheme(
        primary = hudPalette.accentPrimary,
        onPrimary = HudVoidBlack,
        secondary = hudPalette.accentSecondary,
        onSecondary = HudTextPrimary,
        tertiary = hudPalette.accentTertiary,
        background = hudPalette.voidBackground,
        onBackground = hudPalette.textPrimary,
        surface = HudSurfaceDark,
        onSurface = hudPalette.textPrimary,
        surfaceVariant = hudPalette.subCardFill,
        onSurfaceVariant = hudPalette.textSecondary,
        error = hudPalette.danger,
        onError = HudTextPrimary,
        outline = hudPalette.panelBorder
    )

    CompositionLocalProvider(LocalJarvisPalette provides hudPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            content = content
        )
    }
}
