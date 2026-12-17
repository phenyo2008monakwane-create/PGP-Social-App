package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BotswanaSkyBlue,
    onPrimary = Color.White,
    primaryContainer = BotswanaSkyContainer,
    onPrimaryContainer = BotswanaSkyDeep,
    secondary = PgpBadgeYellow,
    onSecondary = PgpBadgeInk,
    secondaryContainer = PgpBadgeYellowContainer,
    onSecondaryContainer = PgpBadgeInk,
    tertiary = VerifiedEmerald,
    onTertiary = Color.White,
    tertiaryContainer = VerifiedEmeraldContainer,
    onTertiaryContainer = Color(0xFF052E16),
    background = DaylightCanvas,
    onBackground = KalahariInk,
    surface = DaylightSurface,
    onSurface = KalahariInk,
    surfaceVariant = DaylightSurfaceAlt,
    onSurfaceVariant = KalahariMuted,
    outline = DaylightOutline,
    error = SafetyCrimson,
    onError = Color.White,
    errorContainer = SafetyCrimsonContainer,
    onErrorContainer = Color(0xFF450A0A)
)

private val DarkColorScheme = darkColorScheme(
    primary = BotswanaSkyBright,
    onPrimary = KalahariInk,
    primaryContainer = BotswanaSkyDeep,
    onPrimaryContainer = BotswanaSkyContainer,
    secondary = PgpBadgeYellow,
    onSecondary = PgpBadgeInk,
    secondaryContainer = Color(0xFF4A3700),
    onSecondaryContainer = PgpBadgeYellowContainer,
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = VerifiedEmeraldContainer,
    background = StudioObsidian,
    onBackground = StudioOnSurface,
    surface = StudioCard,
    onSurface = StudioOnSurface,
    surfaceVariant = StudioCardAlt,
    onSurfaceVariant = StudioMuted,
    outline = StudioOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = SafetyCrimsonContainer
)

val PgpShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PgpSocialTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PgpTypography,
        shapes = PgpShapes
    ) {
        Surface(
            color = colorScheme.background,
            contentColor = colorScheme.onBackground,
            content = content
        )
    }
}
