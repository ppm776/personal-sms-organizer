package com.personalsmsorganizer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF5946D2),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF24105F),
    secondary = Color(0xFF008B78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB7F2E6),
    onSecondaryContainer = Color(0xFF003B32),
    tertiary = Color(0xFFC54176),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9E7),
    onTertiaryContainer = Color(0xFF4D102C),
    background = Color(0xFFFAF8FF),
    surface = Color(0xFFFAF8FF),
    surfaceVariant = Color(0xFFEAE4F2),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC8BFFF),
    onPrimary = Color(0xFF2D1A8B),
    primaryContainer = Color(0xFF4430AF),
    onPrimaryContainer = Color(0xFFE9E2FF),
    secondary = Color(0xFF72DCC7),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF005145),
    onSecondaryContainer = Color(0xFFB7F2E6),
    tertiary = Color(0xFFFFAFCB),
    onTertiary = Color(0xFF65143A),
    tertiaryContainer = Color(0xFF842B52),
    onTertiaryContainer = Color(0xFFFFD9E7),
    background = Color(0xFF14121C),
    surface = Color(0xFF14121C),
    surfaceVariant = Color(0xFF494451),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun PersonalSmsOrganizerTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MaterialTheme.typography,
        content = content
    )
}
