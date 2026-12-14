package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KoraLightColorScheme = lightColorScheme(
    primary = KoraPurplePrimary,
    onPrimary = KoraWhite,
    primaryContainer = KoraPurpleLight,
    onPrimaryContainer = KoraPurpleDark,
    secondary = KoraPurpleAccent,
    onSecondary = KoraWhite,
    secondaryContainer = KoraPurpleSoft,
    onSecondaryContainer = KoraPurplePrimary,
    tertiary = KoraEmerald,
    onTertiary = KoraWhite,
    tertiaryContainer = KoraEmeraldSoft,
    onTertiaryContainer = KoraEmerald,
    background = KoraWhite,
    onBackground = KoraInk,
    surface = KoraWhite,
    onSurface = KoraInk,
    surfaceVariant = KoraSurfaceVariant,
    onSurfaceVariant = KoraMutedInk,
    surfaceContainerLowest = KoraWhite,
    surfaceContainerLow = KoraSurface,
    surfaceContainer = KoraPurpleSoft,
    surfaceContainerHigh = KoraSurfaceVariant,
    outline = KoraOutline,
    outlineVariant = KoraOutline,
    error = KoraRed,
    onError = KoraWhite,
    errorContainer = KoraRedSoft,
    onErrorContainer = KoraRed,
)

private val KoraDarkColorScheme = darkColorScheme(
    primary = KoraDarkPrimary,
    onPrimary = Color(0xFF1E0B4A),
    primaryContainer = KoraPurpleDark,
    onPrimaryContainer = KoraPurpleLight,
    secondary = KoraPurpleAccent,
    onSecondary = KoraWhite,
    secondaryContainer = KoraDarkSurfaceVariant,
    onSecondaryContainer = KoraPurpleLight,
    tertiary = KoraEmerald,
    onTertiary = KoraWhite,
    background = KoraDarkBg,
    onBackground = Color(0xFFF8FAFC),
    surface = KoraDarkSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = KoraDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainerLow = KoraDarkSurface,
    surfaceContainer = KoraDarkSurfaceVariant,
    outline = KoraDarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

val KoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KoraTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme && isSystemInDarkTheme()) {
        KoraDarkColorScheme
    } else {
        KoraLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KoraTypography,
        shapes = KoraShapes,
        content = content,
    )
}
