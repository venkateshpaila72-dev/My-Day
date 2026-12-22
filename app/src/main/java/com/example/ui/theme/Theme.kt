package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = TerracottaOnPrimary,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = TerracottaOnContainer,
    secondary = SageSecondary,
    onSecondary = SageOnSecondary,
    secondaryContainer = SageContainer,
    onSecondaryContainer = SageOnContainer,
    tertiary = HoneyTertiary,
    onTertiary = HoneyOnTertiary,
    tertiaryContainer = HoneyContainer,
    onTertiaryContainer = HoneyOnContainer,
    background = WarmBackground,
    onBackground = EspressoInk,
    surface = WarmSurface,
    onSurface = EspressoInk,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = EspressoMuted,
    surfaceContainerLowest = WarmSurfaceContainerLowest,
    surfaceContainerLow = WarmSurfaceContainerLow,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    surfaceContainerHighest = WarmSurfaceContainerHighest,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = SoftError,
    errorContainer = SoftErrorContainer,
    onErrorContainer = SoftOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTerracottaPrimary,
    onPrimary = DarkTerracottaOnPrimary,
    primaryContainer = DarkTerracottaContainer,
    onPrimaryContainer = DarkTerracottaOnContainer,
    secondary = DarkSageSecondary,
    onSecondary = DarkSageOnSecondary,
    secondaryContainer = DarkSageContainer,
    onSecondaryContainer = DarkSageOnContainer,
    tertiary = DarkHoneyTertiary,
    onTertiary = DarkHoneyOnTertiary,
    tertiaryContainer = DarkHoneyContainer,
    onTertiaryContainer = DarkHoneyOnContainer,
    background = DarkEspressoBg,
    onBackground = DarkIvoryInk,
    surface = DarkEspressoSurface,
    onSurface = DarkIvoryInk,
    surfaceVariant = DarkEspressoContainerHigh,
    onSurfaceVariant = DarkMutedInk,
    surfaceContainerLowest = DarkEspressoBg,
    surfaceContainerLow = DarkEspressoContainerLow,
    surfaceContainer = DarkEspressoContainer,
    surfaceContainerHigh = DarkEspressoContainerHigh,
    surfaceContainerHighest = DarkEspressoContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = SoftError,
    errorContainer = SoftOnErrorContainer,
    onErrorContainer = SoftErrorContainer
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
