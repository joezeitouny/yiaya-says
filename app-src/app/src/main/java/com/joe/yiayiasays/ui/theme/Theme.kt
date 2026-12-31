package com.joe.yiayiasays.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

// Greek flag-inspired brand colours (blue #0D5EAF / white), used as the static
// fallback when dynamic colour is unavailable (pre-Android 12).
private val GreekBlue = Color(0xFF0D5EAF)
private val GreekBlueDark = Color(0xFF0A4A8A)
private val AegeanTeal = Color(0xFF1B9AAA)

private val LightColors = lightColorScheme(
    primary = GreekBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = AegeanTeal,
    onSecondary = Color.White,
    tertiary = Color(0xFF6C5B7B),
    background = Color(0xFFFCFCFF),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFCFCFF),
    onSurface = Color(0xFF1A1C1E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9EC5FF),
    onPrimary = Color(0xFF00305F),
    primaryContainer = GreekBlueDark,
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFF7FD9E2),
    onSecondary = Color(0xFF00363B),
    tertiary = Color(0xFFD8C2E8),
    background = Color(0xFF1A1C1E),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF1A1C1E),
    onSurface = Color(0xFFE2E2E6),
)

@Composable
fun YiayiaSaysTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}