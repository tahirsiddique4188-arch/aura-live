package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val AuraDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = CyberVoid,
    primaryContainer = DeepCyanGlass,
    onPrimaryContainer = NeonCyanGlow,
    secondary = NeonMagenta,
    onSecondary = Color.White,
    secondaryContainer = DeepMagentaGlass,
    onSecondaryContainer = CyberTextPrimary,
    tertiary = NeonMint,
    onTertiary = CyberVoid,
    background = CyberVoid,
    onBackground = CyberTextPrimary,
    surface = CyberCarbon,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberElevated,
    onSurfaceVariant = CyberTextSecondary,
    outline = CyberGlassStroke,
    error = NeonCoral,
    onError = Color.White,
    errorContainer = DeepCoralGlass,
    onErrorContainer = CyberTextPrimary,
)

private val AuraLightColorScheme = lightColorScheme(
    primary = ElectricBlueLight,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = DaylightInk,
    secondary = MagentaLight,
    onSecondary = Color.White,
    secondaryContainer = MagentaContainerLight,
    onSecondaryContainer = DaylightInk,
    tertiary = MintLight,
    onTertiary = Color.White,
    background = DaylightCanvas,
    onBackground = DaylightInk,
    surface = DaylightCard,
    onSurface = DaylightInk,
    surfaceVariant = DaylightElevated,
    onSurfaceVariant = DaylightSlate,
    outline = DaylightStroke,
    error = Color(0xFFE11D48),
    onError = Color.White,
)

val AuraShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun AuraLiveTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content,
    )
}
