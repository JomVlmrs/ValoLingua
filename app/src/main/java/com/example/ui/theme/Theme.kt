package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ValoDarkColorScheme =
  darkColorScheme(
    primary = ValoCrimson,
    onPrimary = ValoTextPrimary,
    primaryContainer = ValoCrimsonDark,
    onPrimaryContainer = ValoTextPrimary,
    secondary = ValoCyan,
    onSecondary = ValoObsidian,
    secondaryContainer = ValoCyanDark,
    onSecondaryContainer = ValoCyan,
    tertiary = ValoEmerald,
    onTertiary = ValoObsidian,
    background = ValoObsidian,
    onBackground = ValoTextPrimary,
    surface = ValoSurface,
    onSurface = ValoTextPrimary,
    surfaceVariant = ValoSurfaceElevated,
    onSurfaceVariant = ValoTextSecondary,
    outline = ValoBorder,
    outlineVariant = ValoSurfaceBright,
  )

private val ValoShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
  )

@Composable
fun ValoLinguaTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ValoDarkColorScheme,
    typography = ValoTypography,
    shapes = ValoShapes,
    content = content,
  )
}
