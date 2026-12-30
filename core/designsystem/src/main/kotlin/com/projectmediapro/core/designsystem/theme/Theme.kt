package com.projectmediapro.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class StudioAccentPalette(
    val displayName: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
) {
    DEFAULT(
        displayName = "OLED Dark",
        primary = DarkPrimary,
        secondary = DarkSecondary,
        tertiary = DarkTertiary,
        background = DarkBackground,
        surface = DarkSurface,
        surfaceVariant = DarkSurfaceVariant,
    ),
    FANTOM_CYAN(
        displayName = "Fantom Cyan",
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFF7C4DFF),
        tertiary = Color(0xFFFFD54F),
        background = Color(0xFF060A0F),
        surface = Color(0xFF0D141C),
        surfaceVariant = Color(0xFF15202B),
    ),
    CRIMSON_PRO(
        displayName = "Crimson Pro",
        primary = Color(0xFFFF4D6D),
        secondary = Color(0xFFFF8FA3),
        tertiary = Color(0xFFFFC857),
        background = Color(0xFF0B0709),
        surface = Color(0xFF150E12),
        surfaceVariant = Color(0xFF21161C),
    ),
    EMERALD_CUT(
        displayName = "Emerald Cut",
        primary = Color(0xFF10B981),
        secondary = Color(0xFF38BDF8),
        tertiary = Color(0xFFFBBF24),
        background = Color(0xFF060B09),
        surface = Color(0xFF0E1714),
        surfaceVariant = Color(0xFF172520),
    ),
    AMBER_FILM(
        displayName = "Amber Film",
        primary = Color(0xFFF59E0B),
        secondary = Color(0xFFFB923C),
        tertiary = Color(0xFFF472B6),
        background = Color(0xFF0B0906),
        surface = Color(0xFF16120D),
        surfaceVariant = Color(0xFF231D15),
    ),
    VIOLET_FX(
        displayName = "Violet FX",
        primary = Color(0xFFA78BFA),
        secondary = Color(0xFFF472B6),
        tertiary = Color(0xFF34D399),
        background = Color(0xFF09070F),
        surface = Color(0xFF120F1C),
        surfaceVariant = Color(0xFF1D182B),
    ),
    ARCTIC_SLATE(
        displayName = "Arctic Slate",
        primary = Color(0xFF60A5FA),
        secondary = Color(0xFF93C5FD),
        tertiary = Color(0xFFFDE047),
        background = Color(0xFF080B10),
        surface = Color(0xFF111722),
        surfaceVariant = Color(0xFF1B2433),
    ),
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceDim = DarkBackground,
    surfaceBright = DarkSurfaceElevated,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceElevated,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkAccentRed,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    scrim = DarkScrim,
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceDim = LightSurfaceVariant,
    surfaceBright = LightSurface,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceElevated,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightAccentRed,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    scrim = LightScrim,
)

private fun buildDarkPaletteScheme(palette: StudioAccentPalette): ColorScheme {
    if (palette == StudioAccentPalette.DEFAULT) return DarkColorScheme
    return DarkColorScheme.copy(
        primary = palette.primary,
        onPrimary = Color(0xFF041016),
        primaryContainer = palette.primary.copy(alpha = 0.22f),
        onPrimaryContainer = Color.White,
        secondary = palette.secondary,
        onSecondary = Color(0xFF080814),
        secondaryContainer = palette.secondary.copy(alpha = 0.20f),
        onSecondaryContainer = Color.White,
        tertiary = palette.tertiary,
        onTertiary = Color(0xFF141000),
        tertiaryContainer = palette.tertiary.copy(alpha = 0.20f),
        onTertiaryContainer = Color.White,
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.surfaceVariant,
        surfaceDim = palette.background,
        surfaceBright = palette.surfaceVariant,
        surfaceContainerLowest = palette.background,
        surfaceContainerLow = palette.surface,
        surfaceContainer = palette.surfaceVariant,
    )
}

@Composable
fun MediaProTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentPalette: StudioAccentPalette = StudioAccentPalette.DEFAULT,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) buildDarkPaletteScheme(accentPalette) else LightColorScheme,
        typography = MediaProTypography,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = MediaProShapes.Small,
            small = MediaProShapes.Small,
            medium = MediaProShapes.Medium,
            large = MediaProShapes.Large,
            extraLarge = MediaProShapes.ExtraLarge,
        ),
        content = content,
    )
}
