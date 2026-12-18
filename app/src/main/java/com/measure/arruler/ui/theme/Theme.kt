package com.measure.arruler.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RulerYellow = Color(0xFFFFD000)
val RulerYellowSoft = Color(0x55FFD000)
val RulerDarkText = Color(0xFF1E1B3A)
val RulerIndigo = Color(0xFF5F62E6)
val RulerDeepIndigo = Color(0xFF47438F)
val RulerModeButton = Color(0xBF5F5B96)
val GlassCardBg = Color(0x9C555091)
val GlassCardBorder = Color(0x38FFFFFF)
val GlassSurface = Color(0xD9262247)
val ArchiveBgTop = Color(0xFF3E3868)
val ArchiveBgMid = Color(0xFF282349)
val ArchiveBgBottom = Color(0xFF191632)
val SoftWhite = Color(0xFFF6F5FF)
val MutedLavender = Color(0xFFC7C3E8)

private val MeasureColorScheme = darkColorScheme(
    primary = RulerYellow,
    onPrimary = RulerDarkText,
    secondary = RulerIndigo,
    onSecondary = Color.White,
    background = ArchiveBgBottom,
    onBackground = SoftWhite,
    surface = ArchiveBgMid,
    onSurface = SoftWhite,
    surfaceVariant = RulerDeepIndigo,
    onSurfaceVariant = MutedLavender
)

@Composable
fun MeasureTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MeasureColorScheme,
        content = content
    )
}
