package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val ViceColorScheme = darkColorScheme(
    primary = ViceCyan,
    onPrimary = ViceVoid,
    primaryContainer = ViceSurfaceElevated,
    onPrimaryContainer = ViceCyan,
    secondary = ViceMagenta,
    onSecondary = ViceTextPrimary,
    secondaryContainer = ViceObsidian,
    onSecondaryContainer = ViceMagenta,
    tertiary = ViceSunsetGold,
    onTertiary = ViceVoid,
    background = ViceVoid,
    onBackground = ViceTextPrimary,
    surface = ViceObsidian,
    onSurface = ViceTextPrimary,
    surfaceVariant = ViceSurfaceElevated,
    onSurfaceVariant = ViceTextMuted,
    outline = ViceOutline,
    error = ViceCoral,
    onError = ViceVoid
)

private val ViceShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun ViceCoastTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ViceColorScheme,
        typography = ViceTypography,
        shapes = ViceShapes,
        content = content
    )
}
