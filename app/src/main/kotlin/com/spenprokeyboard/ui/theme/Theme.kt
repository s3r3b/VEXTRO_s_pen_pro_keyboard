package com.spenprokeyboard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Application Compose theme — uses Material You Dynamic Color (API 31+).
 * Since minSdk=36, dynamic colors are always available.
 */
@Composable
fun SPenProKeyboardTheme(
    darkTheme: Boolean = true, // Default dark theme — premium aesthetic
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // Dynamic color: Material You palette derived from device wallpaper
    val colorScheme = if (darkTheme) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
