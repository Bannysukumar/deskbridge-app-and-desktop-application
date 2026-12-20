package com.desk.bridge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    secondary = TealPrimary,
    background = MistBackground,
    surface = Color.White,
    onBackground = Ink,
    onSurface = Ink,
    error = Danger
)

private val DarkColors = darkColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    background = TealDark,
    surface = Color(0xFF163040),
    onBackground = Color(0xFFE8F2F6),
    onSurface = Color(0xFFE8F2F6),
    error = Danger
)

@Composable
fun DeskBridgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
