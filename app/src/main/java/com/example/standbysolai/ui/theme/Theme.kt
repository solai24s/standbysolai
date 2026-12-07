package com.example.standbysolai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Always dark, on pure black (OLED pixels are off). The accent comes from the
 * wallpaper (Material You).
 */
@Composable
fun StandbysolaiTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colorScheme = remember(context) {
        dynamicDarkColorScheme(context).copy(background = Color.Black, surface = Color.Black)
    }
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
