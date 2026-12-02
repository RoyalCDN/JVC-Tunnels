package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JvcLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = PureWhite,
    primaryContainer = MintContainer,
    onPrimaryContainer = EmeraldDeep,
    secondary = EmeraldBright,
    onSecondary = PureWhite,
    secondaryContainer = MintCard,
    onSecondaryContainer = TextDark,
    tertiary = TelegramBlue,
    onTertiary = PureWhite,
    background = MintSurface,
    onBackground = TextDark,
    surface = PureWhite,
    onSurface = TextDark,
    surfaceVariant = MintCard,
    onSurfaceVariant = TextMuted,
    outline = SoftBorder,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorBg,
    onErrorContainer = ErrorCrimson
)

val JvcShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JvcTunnelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JvcLightColorScheme,
        typography = JvcTypography,
        shapes = JvcShapes,
        content = content
    )
}
