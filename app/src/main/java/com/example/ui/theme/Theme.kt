package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OnEmeraldPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = AmberSecondary,
    onSecondary = OnAmberSecondary,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = TealTertiary,
    onTertiary = OnTealTertiary,
    tertiaryContainer = TealContainer,
    onTertiaryContainer = OnTealContainer,
    background = CreamBackground,
    onBackground = InkOnSurface,
    surface = WarmSurface,
    onSurface = InkOnSurface,
    surfaceVariant = WarmSurfaceContainer,
    onSurfaceVariant = InkOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = WarmSurfaceContainerLow,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    surfaceContainerHighest = WarmSurfaceContainerHighest,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = OnAmberSecondaryDark,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    tertiary = TealTertiaryDark,
    onTertiary = OnTealTertiaryDark,
    tertiaryContainer = TealContainerDark,
    onTertiaryContainer = OnTealContainerDark,
    background = ForestBackgroundDark,
    onBackground = LightInkDark,
    surface = ForestSurfaceDark,
    onSurface = LightInkDark,
    surfaceVariant = ForestContainerDark,
    onSurfaceVariant = MutedInkDark,
    surfaceContainerLowest = Color(0xFF0A100D),
    surfaceContainerLow = ForestContainerLowDark,
    surfaceContainer = ForestContainerDark,
    surfaceContainerHigh = ForestContainerHighDark,
    surfaceContainerHighest = ForestContainerHighestDark,
    outline = ForestOutlineDark,
    outlineVariant = ForestOutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

@Immutable
data class SemanticLevelColors(
    val mamNon: Color,
    val mamNonContainer: Color,
    val tieuHoc: Color,
    val tieuHocContainer: Color,
    val thcs: Color,
    val thcsContainer: Color,
    val thpt: Color,
    val thptContainer: Color,
    val isDark: Boolean,
)

val LocalLevelColors = staticCompositionLocalOf {
    SemanticLevelColors(
        mamNon = MamNonLight,
        mamNonContainer = MamNonContainerLight,
        tieuHoc = TieuHocLight,
        tieuHocContainer = TieuHocContainerLight,
        thcs = ThcsLight,
        thcsContainer = ThcsContainerLight,
        thpt = ThptLight,
        thptContainer = ThptContainerLight,
        isDark = false,
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BanSamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val levelColors = if (darkTheme) {
        SemanticLevelColors(
            mamNon = MamNonDark,
            mamNonContainer = MamNonContainerDark,
            tieuHoc = TieuHocDark,
            tieuHocContainer = TieuHocContainerDark,
            thcs = ThcsDark,
            thcsContainer = ThcsContainerDark,
            thpt = ThptDark,
            thptContainer = ThptContainerDark,
            isDark = true,
        )
    } else {
        SemanticLevelColors(
            mamNon = MamNonLight,
            mamNonContainer = MamNonContainerLight,
            tieuHoc = TieuHocLight,
            tieuHocContainer = TieuHocContainerLight,
            thcs = ThcsLight,
            thcsContainer = ThcsContainerLight,
            thpt = ThptLight,
            thptContainer = ThptContainerLight,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalLevelColors provides levelColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
