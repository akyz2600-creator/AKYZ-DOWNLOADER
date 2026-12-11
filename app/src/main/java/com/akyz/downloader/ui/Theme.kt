package com.akyz.downloader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val ElectricBlue = Color(0xFF2E9BFF)
val Violet = Color(0xFF9B5CFF)
val Night = Color(0xFF07080F)
val AccentBrush = Brush.linearGradient(listOf(ElectricBlue, Violet))

private val colors = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF00101F),
    primaryContainer = Color(0xFF12335C),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = Violet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2C1F52),
    onSecondaryContainer = Color(0xFFE9DEFF),
    background = Night,
    onBackground = Color(0xFFE8EAF6),
    surface = Night,
    onSurface = Color(0xFFE8EAF6),
    surfaceVariant = Color(0xFF171A2B),
    onSurfaceVariant = Color(0xFFA9AECB),
    surfaceContainer = Color(0xFF0F1120),
    surfaceContainerHigh = Color(0xFF171A2B),
    surfaceContainerHighest = Color(0xFF1E2237),
    outline = Color(0xFF3A3F5C),
    outlineVariant = Color(0xFF252940),
    error = Color(0xFFFF6B8A),
)

@Composable
fun AkyzTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
