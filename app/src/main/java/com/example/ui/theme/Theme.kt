package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

val LocalIsDarkTheme = compositionLocalOf { true }

val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF5865F2),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFA1A1AA),
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    surfaceVariant = Color(0xFF1E1E1E),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    onSurfaceVariant = Color(0xFFD4D4D8),
    outline = Color(0xFF2E2E32)
)

val DarkHighContrastColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF3F3F46),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF7289DA),
    onSecondary = Color(0xFF000000),
    tertiary = Color(0xFFD4D4D8),
    background = Color(0xFF000000),
    surface = Color(0xFF0D0D0E),
    surfaceVariant = Color(0xFF18181B),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFE4E4E7),
    outline = Color(0xFF71717A)
)

val LightColorScheme = lightColorScheme(
    primary = Color(0xFF09090B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF5865F2),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF52525B),
    background = Color(0xFFF4F4F5),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE4E4E7),
    onBackground = Color(0xFF09090B),
    onSurface = Color(0xFF09090B),
    onSurfaceVariant = Color(0xFF3F3F46),
    outline = Color(0xFFD4D4D8)
)

val LightHighContrastColorScheme = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF4752C4),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF3F3F46),
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF4F4F5),
    onBackground = Color(0xFF000000),
    onSurface = Color(0xFF000000),
    onSurfaceVariant = Color(0xFF18181B),
    outline = Color(0xFF27272A)
)

@Composable
fun BizConnectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val targetColorScheme = when {
        darkTheme && highContrast -> DarkHighContrastColorScheme
        darkTheme -> DarkColorScheme
        !darkTheme && highContrast -> LightHighContrastColorScheme
        else -> LightColorScheme
    }

    // Snappy color transition so switching Day <-> Night feels immediate across the entire app
    val animSpec = tween<Color>(durationMillis = 140)
    val primary by animateColorAsState(targetColorScheme.primary, animationSpec = animSpec, label = "primary")
    val onPrimary by animateColorAsState(targetColorScheme.onPrimary, animationSpec = animSpec, label = "onPrimary")
    val primaryContainer by animateColorAsState(targetColorScheme.primaryContainer, animationSpec = animSpec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(targetColorScheme.onPrimaryContainer, animationSpec = animSpec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(targetColorScheme.secondary, animationSpec = animSpec, label = "secondary")
    val onSecondary by animateColorAsState(targetColorScheme.onSecondary, animationSpec = animSpec, label = "onSecondary")
    val tertiary by animateColorAsState(targetColorScheme.tertiary, animationSpec = animSpec, label = "tertiary")
    val background by animateColorAsState(targetColorScheme.background, animationSpec = animSpec, label = "background")
    val surface by animateColorAsState(targetColorScheme.surface, animationSpec = animSpec, label = "surface")
    val surfaceVariant by animateColorAsState(targetColorScheme.surfaceVariant, animationSpec = animSpec, label = "surfaceVariant")
    val onBackground by animateColorAsState(targetColorScheme.onBackground, animationSpec = animSpec, label = "onBackground")
    val onSurface by animateColorAsState(targetColorScheme.onSurface, animationSpec = animSpec, label = "onSurface")
    val onSurfaceVariant by animateColorAsState(targetColorScheme.onSurfaceVariant, animationSpec = animSpec, label = "onSurfaceVariant")
    val outline by animateColorAsState(targetColorScheme.outline, animationSpec = animSpec, label = "outline")

    val animatedColorScheme = targetColorScheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        tertiary = tertiary,
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        onBackground = onBackground,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline
    )

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = Typography,
            content = content
        )
    }
}
