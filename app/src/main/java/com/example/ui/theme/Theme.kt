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

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

data class SemanticColors(
    val graded: Color,
    val submitted: Color,
    val pending: Color,
    val overdue: Color
)

val LocalSemanticColors = staticCompositionLocalOf {
    SemanticColors(
        graded = StatusGradedLight,
        submitted = StatusSubmittedLight,
        pending = StatusPendingLight,
        overdue = StatusOverdueLight
    )
}

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = NavyOnPrimary,
    primaryContainer = NavyContainer,
    onPrimaryContainer = NavyOnContainer,
    secondary = TealSecondary,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealContainer,
    onSecondaryContainer = TealOnContainer,
    tertiary = CoralTertiary,
    onTertiary = CoralOnTertiary,
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = CoralOnContainer,
    background = AlabasterBackground,
    onBackground = InkOnSurface,
    surface = CrispSurface,
    onSurface = InkOnSurface,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = MutedOnSurfaceVariant,
    outline = HairlineOutline,
    outlineVariant = SubtleOutlineVariant,
    error = StatusOverdueLight,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = SkyPrimaryDark,
    onPrimary = SkyOnPrimaryDark,
    primaryContainer = SkyContainerDark,
    onPrimaryContainer = SkyOnContainerDark,
    secondary = MintSecondaryDark,
    onSecondary = MintOnSecondaryDark,
    secondaryContainer = MintContainerDark,
    onSecondaryContainer = MintOnContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = AmberOnTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberOnContainerDark,
    background = ObsidianBackground,
    onBackground = CrispTextDark,
    surface = SlateSurfaceDark,
    onSurface = CrispTextDark,
    surfaceVariant = ElevatedSlateDark,
    onSurfaceVariant = MutedTextDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusOverdueDark,
    onError = ObsidianBackground
)

private val ClassPulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ClassPulseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColors else LightColors
    val semanticColors = if (isDark) {
        SemanticColors(
            graded = StatusGradedDark,
            submitted = StatusSubmittedDark,
            pending = StatusPendingDark,
            overdue = StatusOverdueDark
        )
    } else {
        SemanticColors(
            graded = StatusGradedLight,
            submitted = StatusSubmittedLight,
            pending = StatusPendingLight,
            overdue = StatusOverdueLight
        )
    }

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClassPulseTypography,
            shapes = ClassPulseShapes,
            content = content
        )
    }
}
