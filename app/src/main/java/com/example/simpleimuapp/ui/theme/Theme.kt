package com.example.simpleimuapp.ui.theme

import androidx.compose.material.MaterialTheme
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable

private val LightColorPalette = lightColors(
    primary = Blue600,
    primaryVariant = Blue700,
    secondary = Green600,
    background = Gray50,
    surface = Gray100,
    onPrimary = Gray50,
    onSecondary = Gray50,
    onBackground = Gray900,
    onSurface = Gray800
)

@Composable
fun SimpleIMUAppTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colors = LightColorPalette,
        typography = Typography,
        content = content
    )
}



