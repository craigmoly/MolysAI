package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class MolysPalette(
    val background: Color = MolysBackground,
    val foreground: Color = MolysForeground,
    val card: Color = MolysCard,
    val card2: Color = MolysCard2,
    val muted: Color = MolysMuted,
    val faint: Color = MolysFaint,
    val line: Color = MolysLine,
    val accent: Color = MolysAccent,
    val accentForeground: Color = MolysAccentForeground,
    val limeGlow: Color = MolysLimeGlow,
    val danger: Color = MolysDanger,
    val composerSurface: Color = MolysComposerSurface
)

val LocalMolysPalette = staticCompositionLocalOf { MolysPalette() }

private val MolysDarkColorScheme = darkColorScheme(
    primary = MolysAccent,
    onPrimary = MolysAccentForeground,
    secondary = MolysCard2,
    onSecondary = MolysForeground,
    background = MolysBackground,
    onBackground = MolysForeground,
    surface = MolysCard,
    onSurface = MolysForeground,
    surfaceVariant = MolysCard2,
    onSurfaceVariant = MolysMuted,
    outline = MolysLine,
    error = MolysDanger,
    onError = Color.White
)

private val MolysShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MolysTheme(content: @Composable () -> Unit) {
    val palette = MolysPalette()
    CompositionLocalProvider(LocalMolysPalette provides palette) {
        MaterialTheme(
            colorScheme = MolysDarkColorScheme,
            typography = MolysTypography,
            shapes = MolysShapes,
            content = content
        )
    }
}
