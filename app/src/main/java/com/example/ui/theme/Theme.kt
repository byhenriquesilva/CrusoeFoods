package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class TurnoLogSemanticColors(
    val saidaAccent: Color,
    val saidaContainer: Color,
    val onSaidaContainer: Color,
    val retornoAccent: Color,
    val retornoContainer: Color,
    val onRetornoContainer: Color,
    val floatingPillBackground: Color,
)

private val LightSemanticColors = TurnoLogSemanticColors(
    saidaAccent = SaidaAccentLight,
    saidaContainer = SaidaContainerLight,
    onSaidaContainer = OnSaidaContainerLight,
    retornoAccent = RetornoAccentLight,
    retornoContainer = RetornoContainerLight,
    onRetornoContainer = OnRetornoContainerLight,
    floatingPillBackground = FloatingPillLight,
)

private val DarkSemanticColors = TurnoLogSemanticColors(
    saidaAccent = SaidaAccentDark,
    saidaContainer = SaidaContainerDark,
    onSaidaContainer = OnSaidaContainerDark,
    retornoAccent = RetornoAccentDark,
    retornoContainer = RetornoContainerDark,
    onRetornoContainer = OnRetornoContainerDark,
    floatingPillBackground = FloatingPillDark,
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = BlueAccentDark,
    onPrimary = Color.White,
    primaryContainer = BlueSubtleContainerDark,
    onPrimaryContainer = Color(0xFFBFDBFE),
    secondary = SaidaAccentDark,
    onSecondary = Graphite950,
    secondaryContainer = SaidaContainerDark,
    onSecondaryContainer = OnSaidaContainerDark,
    tertiary = RetornoAccentDark,
    onTertiary = Graphite950,
    tertiaryContainer = RetornoContainerDark,
    onTertiaryContainer = OnRetornoContainerDark,
    background = Graphite950,
    onBackground = Ice50,
    surface = Graphite900,
    onSurface = Ice50,
    surfaceVariant = Graphite850,
    onSurfaceVariant = Graphite400,
    outline = Graphite800,
    outlineVariant = Graphite800,
    error = MinimalErrorDark,
    errorContainer = MinimalErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = BlueAccentLight,
    onPrimary = PureWhite,
    primaryContainer = BlueSubtleContainerLight,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = SaidaAccentLight,
    onSecondary = PureWhite,
    secondaryContainer = SaidaContainerLight,
    onSecondaryContainer = OnSaidaContainerLight,
    tertiary = RetornoAccentLight,
    onTertiary = PureWhite,
    tertiaryContainer = RetornoContainerLight,
    onTertiaryContainer = OnRetornoContainerLight,
    background = Ice50,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate200,
    outlineVariant = Slate200,
    error = MinimalErrorLight,
    errorContainer = MinimalErrorContainerLight,
)

val TurnoLogShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun TurnoLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = TurnoLogShapes,
            content = content,
        )
    }
}
