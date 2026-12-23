package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NothingColorScheme = darkColorScheme(
    primary = NothingWhite,
    onPrimary = NothingBlack,
    primaryContainer = NothingElevated,
    onPrimaryContainer = NothingWhite,
    secondary = NothingGreen,
    onSecondary = NothingBlack,
    secondaryContainer = NothingGreenDeep,
    onSecondaryContainer = NothingGreen,
    tertiary = NothingSilver,
    onTertiary = NothingBlack,
    background = NothingBlack,
    onBackground = NothingWhite,
    surface = NothingCharcoal,
    onSurface = NothingWhite,
    surfaceVariant = NothingSurface,
    onSurfaceVariant = NothingSilver,
    outline = NothingBorder,
    outlineVariant = NothingBorderBright,
    error = NothingRed,
    onError = NothingWhite
)

private val NothingSquircleShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(999.dp)
)

@Composable
fun EfpQuantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NothingColorScheme,
        typography = EfpTypography,
        shapes = NothingSquircleShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    EfpQuantTheme(content = content)
}
