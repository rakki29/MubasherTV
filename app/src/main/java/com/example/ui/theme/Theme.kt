package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MubasherDarkColorScheme =
  darkColorScheme(
    primary = BroadcastCrimson,
    onPrimary = BroadcastTextPrimary,
    primaryContainer = BroadcastCrimsonBright,
    onPrimaryContainer = BroadcastTextPrimary,
    secondary = BroadcastSurfaceElevated,
    onSecondary = BroadcastTextPrimary,
    background = BroadcastBackground,
    onBackground = BroadcastTextPrimary,
    surface = BroadcastSurface,
    onSurface = BroadcastTextPrimary,
    surfaceVariant = BroadcastSurfaceElevated,
    onSurfaceVariant = BroadcastTextSecondary,
    outline = BroadcastBorder,
  )

@Composable
fun MubasherTvTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = MubasherDarkColorScheme,
    typography = MubasherTypography,
    content = content,
  )
}
