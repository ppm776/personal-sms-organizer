package com.personalsmsorganizer.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF485DCA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E4FF),
    onPrimaryContainer = Color(0xFF111C5A),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE9DEF8),
    tertiary = Color(0xFF81525A),
    tertiaryContainer = Color(0xFFFFD9DE),
    background = Color(0xFFF9F7FF),
    surface = Color(0xFFF9F7FF),
    surfaceVariant = Color(0xFFE8E5F0),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBAC3FF),
    onPrimary = Color(0xFF14277E),
    primaryContainer = Color(0xFF3043A0),
    onPrimaryContainer = Color(0xFFE0E4FF),
    secondary = Color(0xFFCEC3DC),
    tertiary = Color(0xFFF2B7C0),
    background = Color(0xFF121219),
    surface = Color(0xFF121219),
    surfaceVariant = Color(0xFF474650)
)

@Composable
fun PersonalSmsOrganizerTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme) {
        dynamicDarkColorScheme(context)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else if (darkTheme) {
        DarkColors
    } else {
        LightColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = MaterialTheme.typography,
        content = content
    )
}
