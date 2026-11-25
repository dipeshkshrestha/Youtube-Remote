package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RemoteDarkColorScheme =
  darkColorScheme(
    primary = YouTubeCrimson,
    onPrimary = Color.White,
    primaryContainer = YouTubeCrimsonContainer,
    onPrimaryContainer = YouTubeCrimsonLight,
    secondary = StatusSky,
    onSecondary = ObsidianBackground,
    secondaryContainer = ObsidianSurfaceHighest,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusEmerald,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    error = StatusRose,
    onError = ObsidianBackground,
  )

private val RemoteLightColorScheme =
  lightColorScheme(
    primary = YouTubeCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDADE),
    onPrimaryContainer = Color(0xFF410008),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White,
  )

val RemoteShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

@Composable
fun YouTubeRemoteTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) RemoteDarkColorScheme else RemoteLightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = RemoteTypography,
    shapes = RemoteShapes,
    content = content,
  )
}
