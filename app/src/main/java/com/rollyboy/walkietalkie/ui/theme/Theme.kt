package com.rollyboy.walkietalkie.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object WalkieColors {
    val Graphite = Color(0xFF171A1C)
    val GraphiteCard = Color(0xFF1E2226)
    val GraphiteChip = Color(0xFF23272B)
    val Orange = Color(0xFFFF6500)
    val OrangeDeep = Color(0xFFD63B00)
    val Highlight = Color(0xFFFFAA2B)
    val Cyan = Color(0xFFA5F3FC)
    val CyanAccent = Color(0xFF6EE7F9)
    val Connected = Color(0xFF20D842)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA7B1BA)
    val Divider = Color(0xFF31363B)
}

private val DarkPalette = darkColorScheme(
    primary = WalkieColors.Orange,
    secondary = WalkieColors.CyanAccent,
    background = WalkieColors.Graphite,
    surface = WalkieColors.GraphiteCard,
    onPrimary = Color.White,
    onBackground = WalkieColors.TextPrimary,
    onSurface = WalkieColors.TextPrimary
)

@Composable
fun WalkieTalkieTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
