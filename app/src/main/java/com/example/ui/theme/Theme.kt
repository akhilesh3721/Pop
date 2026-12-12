package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val PopFrameDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = OnElectricCyanContainer,
    secondary = CoralAmber,
    onSecondary = OnCoralAmber,
    secondaryContainer = CoralAmberContainer,
    onSecondaryContainer = OnCoralAmberContainer,
    tertiary = EmeraldActive,
    onTertiary = Color(0xFF002910),
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    background = ObsidianBg,
    onBackground = SlateTextPrimary,
    surface = ObsidianSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2B3B59),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = ErrorRedDark,
    onError = Color(0xFF3F060A),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val PopFrameLightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = OnCobaltContainer,
    secondary = TerracottaSecondary,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = EmeraldLight,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldLightContainer,
    onTertiaryContainer = OnEmeraldLightContainer,
    background = PorcelainBg,
    onBackground = InkTextPrimary,
    surface = PorcelainSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = PorcelainSurfaceHigh,
    onSurfaceVariant = InkTextSecondary,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = PorcelainSurfaceHigh,
    surfaceContainerHigh = PorcelainSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD0DCEB),
    outline = PorcelainOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val PopFrameShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PopFrameTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PopFrameDarkColorScheme
        else -> PopFrameLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PopFrameTypography,
        shapes = PopFrameShapes,
        content = content
    )
}
