package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val AurumVoxColorScheme = darkColorScheme(
    primary = Gold24k,
    onPrimary = CarbonVoid,
    primaryContainer = GoldDeepBronze,
    onPrimaryContainer = GoldHighlight,
    secondary = GoldChampagne,
    onSecondary = CarbonVoid,
    secondaryContainer = CarbonSurfaceElevated,
    onSecondaryContainer = GoldChampagne,
    tertiary = VuAmberGlow,
    onTertiary = CarbonVoid,
    background = CarbonVoid,
    onBackground = IvoryText,
    surface = CarbonChassis,
    onSurface = IvoryText,
    surfaceVariant = CarbonPanel,
    onSurfaceVariant = PewterText,
    outline = GoldBurnished,
    outlineVariant = GoldHairline,
    error = LedCrimson,
    onError = IvoryText
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp)
)

@Composable
fun AurumVoxTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AurumVoxColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
