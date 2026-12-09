package com.figurou.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Fig {
    val Bg = Color(0xFF0A0614)
    val Card = Color(0x14FFFFFF)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFFF4D9D)
    val Orange = Color(0xFFFFB84D)
    val Teal = Color(0xFF14B8A6)
    val Sky = Color(0xFF3B82F6)
    val WaGreen1 = Color(0xFF2EE67A)
    val WaGreen2 = Color(0xFF0E9F6E)
    val TextDim = Color(0xB3FFFFFF)

    val Brand: Brush = Brush.linearGradient(listOf(Violet, Pink, Orange))
    val WhatsApp: Brush = Brush.linearGradient(listOf(WaGreen1, WaGreen2))
    val AudioBrand: Brush = Brush.linearGradient(listOf(Teal, Sky, Violet))
    val DownloadBrand: Brush = Brush.linearGradient(listOf(Orange, Pink, Violet))
}

@Composable
fun FigurouTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Fig.Violet,
            onPrimary = Color.White,
            secondary = Fig.Pink,
            background = Fig.Bg,
            surface = Color(0xFF17102B),
            onSurface = Color.White,
            onBackground = Color.White,
        ),
        content = content,
    )
}
