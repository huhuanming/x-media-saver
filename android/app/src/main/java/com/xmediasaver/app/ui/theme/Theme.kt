package com.xmediasaver.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val XBlue = Color(0xFF1D9BF0)
val XGreen = Color(0xFF2EA043)
val XGreenLight = Color(0xFF1A7F37)
val XAmber = Color(0xFFD29922)
val XAmberLight = Color(0xFF9A6700)

private val DarkColorScheme = darkColorScheme(
    primary = XBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF12324A),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = Color(0xFF8B949E),
    onSecondary = Color(0xFF0D1117),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFF0F6FC),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFF0F6FC),
    surfaceVariant = Color(0xFF21262D),
    onSurfaceVariant = Color(0xFF8B949E),
    outline = Color(0xFF30363D),
    error = Color(0xFFF85149),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = XBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F3FD),
    onPrimaryContainer = Color(0xFF0A4975),
    secondary = Color(0xFF536471),
    onSecondary = Color.White,
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF0F1419),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1419),
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = Color(0xFF536471),
    outline = Color(0xFFDCE3EC),
    error = Color(0xFFCF222E),
    onError = Color.White
)

@Composable
fun XMediaSaverTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
