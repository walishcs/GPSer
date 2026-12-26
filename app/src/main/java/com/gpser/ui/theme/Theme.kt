package com.gpser.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object GpserColors {
    val InkBlack = Color(0xFF1C1C1E)
    val Graphite = Color(0xFF3A3A3C)
    val SecondaryGray = Color(0xFF6E6E73)
    val TertiaryGray = Color(0xFF8E8E93)
    val BorderGray = Color(0xFFD1D1D6)
    val DividerGray = Color(0xFFE5E5EA)
    val SoftSurface = Color(0xFFF2F2F7)
    val PureWhite = Color(0xFFFFFFFF)

    // Minimal semantic status accents (used sparingly on status dots & warnings)
    val StatusActive = Color(0xFF28A745)
    val StatusPaused = Color(0xFFD97706)
    val StatusError = Color(0xFFD93025)
    val StatusIdle = Color(0xFF8E8E93)
}

private val AppleGrayscaleColorScheme = lightColorScheme(
    primary = GpserColors.InkBlack,
    onPrimary = GpserColors.PureWhite,
    primaryContainer = GpserColors.DividerGray,
    onPrimaryContainer = GpserColors.InkBlack,
    secondary = GpserColors.Graphite,
    onSecondary = GpserColors.PureWhite,
    secondaryContainer = GpserColors.SoftSurface,
    onSecondaryContainer = GpserColors.InkBlack,
    tertiary = Color(0xFF48484A),
    onTertiary = GpserColors.PureWhite,
    tertiaryContainer = GpserColors.SoftSurface,
    onTertiaryContainer = GpserColors.InkBlack,
    background = GpserColors.SoftSurface,
    onBackground = GpserColors.InkBlack,
    surface = GpserColors.PureWhite,
    onSurface = GpserColors.InkBlack,
    surfaceVariant = GpserColors.DividerGray,
    onSurfaceVariant = GpserColors.SecondaryGray,
    surfaceContainerLowest = GpserColors.PureWhite,
    surfaceContainerLow = Color(0xFFF9F9FB),
    surfaceContainer = GpserColors.SoftSurface,
    surfaceContainerHigh = Color(0xFFEAEAEF),
    surfaceContainerHighest = GpserColors.DividerGray,
    outline = GpserColors.BorderGray,
    outlineVariant = GpserColors.DividerGray,
    error = GpserColors.StatusError,
    onError = GpserColors.PureWhite,
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF8C1D18),
)

private val GpserShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val GpserTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GPSerTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = AppleGrayscaleColorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = GpserShapes,
        typography = GpserTypography,
        content = content,
    )
}
