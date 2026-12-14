package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val OrbitalDarkColorScheme = darkColorScheme(
    primary = OrbitalCyan,
    onPrimary = SpaceObsidian,
    primaryContainer = OrbitalCyanContainer,
    onPrimaryContainer = OrbitalCyan,
    secondary = FiveGIndigo,
    onSecondary = StarlightWhite,
    secondaryContainer = FiveGIndigoContainer,
    onSecondaryContainer = Color(0xFFD6CCFF),
    tertiary = TelemetryEmerald,
    onTertiary = SpaceObsidian,
    tertiaryContainer = TelemetryEmeraldContainer,
    onTertiaryContainer = TelemetryEmerald,
    background = SpaceObsidian,
    onBackground = StarlightWhite,
    surface = CosmosSurface,
    onSurface = StarlightWhite,
    surfaceVariant = CosmosSurfaceHigh,
    onSurfaceVariant = NebulaSlate,
    surfaceContainerLow = CosmosSurface,
    surfaceContainer = CosmosSurfaceHigh,
    surfaceContainerHigh = CosmosSurfaceHighest,
    outline = OrbitalOutline,
    outlineVariant = Color(0xFF1B2742),
    error = TelemetryCrimson,
    onError = StarlightWhite,
    errorContainer = TelemetryCrimsonContainer,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val OrbitalLightColorScheme = lightColorScheme(
    primary = LightOrbitalPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB3EBFF),
    onPrimaryContainer = Color(0xFF001F27),
    secondary = LightOrbitalSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6DEFF),
    onSecondaryContainer = Color(0xFF1A0063),
    tertiary = LightOrbitalTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFA7F5C7),
    onTertiaryContainer = Color(0xFF002110),
    background = LightOrbitalBackground,
    onBackground = LightOrbitalText,
    surface = LightOrbitalSurface,
    onSurface = LightOrbitalText,
    surfaceVariant = LightOrbitalSurfaceVariant,
    onSurfaceVariant = LightOrbitalMuted,
    outline = Color(0xFFC2CEE4)
)

val SmartOrbitShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SmartOrbitTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> OrbitalDarkColorScheme
        else -> OrbitalLightColorScheme
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SmartOrbitTypography,
            shapes = SmartOrbitShapes,
            content = content
        )
    }
}
