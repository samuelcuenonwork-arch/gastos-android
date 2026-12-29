package com.cosas.gastos.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Cada tema son 2 colores principales: una base (oscura o clara) y un acento de contraste.
 * Todo lo demás (superficies, textos, bordes) se deriva de esa base.
 * Los íconos usan un color alterno (secondary) que contrasta con el acento.
 */
object Palette {
    // Tema oscuro
    val Ink = Color(0xFF111317)
    val Lime = Color(0xFFC8F169)
    val Violet = Color(0xFFB69CFF)   // alterno de Lima

    // Tema claro
    val Bone = Color(0xFFF5F3EE)
    val Indigo = Color(0xFF4B3BD6)
    val Coral = Color(0xFFE2683A)    // alterno de Índigo
}

private val DarkColors = darkColorScheme(
    primary = Palette.Lime,
    onPrimary = Palette.Ink,
    primaryContainer = Color(0xFF283220),
    onPrimaryContainer = Palette.Lime,
    secondary = Palette.Violet,
    onSecondary = Palette.Ink,
    secondaryContainer = Color(0xFF2A2540),
    onSecondaryContainer = Color(0xFFDCD0FF),
    background = Palette.Ink,
    onBackground = Color(0xFFEDEEF0),
    surface = Palette.Ink,
    onSurface = Color(0xFFEDEEF0),
    surfaceVariant = Color(0xFF22262C),
    onSurfaceVariant = Color(0xFF9BA1AA),
    surfaceContainerLowest = Color(0xFF0C0D10),
    surfaceContainerLow = Color(0xFF16181C),
    surfaceContainer = Color(0xFF1B1E23),
    surfaceContainerHigh = Color(0xFF24282E),
    surfaceContainerHighest = Color(0xFF2C3037),
    outline = Color(0xFF3A3F47),
    outlineVariant = Color(0xFF262A30),
    error = Color(0xFFFF6B6B),
    onError = Palette.Ink,
)

private val LightColors = lightColorScheme(
    primary = Palette.Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E1FF),
    onPrimaryContainer = Color(0xFF2A1E8F),
    secondary = Palette.Coral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFCE4D8),
    onSecondaryContainer = Color(0xFF7A2E10),
    background = Palette.Bone,
    onBackground = Color(0xFF16171B),
    surface = Palette.Bone,
    onSurface = Color(0xFF16171B),
    surfaceVariant = Color(0xFFECE9E2),
    onSurfaceVariant = Color(0xFF6B6F76),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF7),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEFECE5),
    surfaceContainerHighest = Color(0xFFE7E3DA),
    outline = Color(0xFFCFCAC0),
    outlineVariant = Color(0xFFE6E2D9),
    error = Color(0xFFD64545),
    onError = Color.White,
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GastosTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
