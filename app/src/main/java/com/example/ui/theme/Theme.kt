package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

@Immutable
data class JvcExtraColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val surfaceElevated: Color,
    val success: Color,
    val successBg: Color,
    val warning: Color,
    val warningBg: Color,
    val telegramAccent: Color,
    val telegramBg: Color
)

val LocalJvcColors = staticCompositionLocalOf {
    JvcExtraColors(
        isDark = false,
        cardBorder = BorderLight,
        surfaceElevated = SurfaceVariantLight,
        success = SuccessGreenLight,
        successBg = SuccessBgLight,
        warning = StatusAmberLight,
        warningBg = StatusAmberBgLight,
        telegramAccent = TelegramBlue,
        telegramBg = TelegramBgLight
    )
}

private val JvcLightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = PureWhite,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = TelegramBlue,
    onTertiary = PureWhite,
    background = BgLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = BorderLight,
    outlineVariant = BorderLight,
    error = ErrorCrimsonLight,
    onError = PureWhite,
    errorContainer = ErrorBgLight,
    onErrorContainer = ErrorCrimsonLight
)

private val JvcDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF032318),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldOnContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = Color(0xFF032318),
    secondaryContainer = SurfaceVariantDark,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF062333),
    background = BgDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = BorderDark,
    outlineVariant = BorderDark,
    error = ErrorCrimsonDark,
    onError = Color(0xFF3B090C),
    errorContainer = ErrorBgDark,
    onErrorContainer = ErrorCrimsonDark
)

val JvcShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JvcTunnelTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) JvcDarkColorScheme else JvcLightColorScheme
    val extraColors = if (useDark) {
        JvcExtraColors(
            isDark = true,
            cardBorder = BorderDark,
            surfaceElevated = SurfaceVariantDark,
            success = SuccessGreenDark,
            successBg = SuccessBgDark,
            warning = StatusAmberDark,
            warningBg = StatusAmberBgDark,
            telegramAccent = Color(0xFF38BDF8),
            telegramBg = TelegramBgDark
        )
    } else {
        JvcExtraColors(
            isDark = false,
            cardBorder = BorderLight,
            surfaceElevated = SurfaceVariantLight,
            success = SuccessGreenLight,
            successBg = SuccessBgLight,
            warning = StatusAmberLight,
            warningBg = StatusAmberBgLight,
            telegramAccent = TelegramBlue,
            telegramBg = TelegramBgLight
        )
    }

    CompositionLocalProvider(LocalJvcColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JvcTypography,
            shapes = JvcShapes,
            content = content
        )
    }
}
