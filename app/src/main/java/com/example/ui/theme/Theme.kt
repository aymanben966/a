package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = CreamSurface,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = GoldWarm,
    onSecondary = CreamSurface,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = GoldOnContainerLight,
    tertiary = EmeraldSoft,
    onTertiary = CreamSurface,
    background = CreamBackground,
    onBackground = ForestInk,
    surface = CreamSurface,
    onSurface = ForestInk,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = ForestMuted,
    outline = OutlineLight,
    outlineVariant = SandTrack,
    error = ErrorSoftLight,
)

private val DarkColors = darkColorScheme(
    primary = JadeLuminous,
    onPrimary = NightBackground,
    primaryContainer = JadeContainerDark,
    onPrimaryContainer = JadeOnContainerDark,
    secondary = GoldLight,
    onSecondary = NightBackground,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldOnContainerDark,
    tertiary = ChartSage,
    onTertiary = NightBackground,
    background = NightBackground,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightMuted,
    outline = OutlineDark,
    outlineVariant = NightTrack,
    error = ErrorSoftDark,
)

val TasbihShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TasbihTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    // Always enforce serene Arabic RTL layout direction
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TasbihTypography,
            shapes = TasbihShapes,
            content = content,
        )
    }
}
