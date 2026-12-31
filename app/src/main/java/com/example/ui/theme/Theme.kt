package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val HorusDarkColorScheme = darkColorScheme(
  primary = HorusAmber,
  onPrimary = HorusObsidian,
  primaryContainer = HorusAmberContainer,
  onPrimaryContainer = HorusAmberBright,
  secondary = HorusCyan,
  onSecondary = HorusObsidian,
  secondaryContainer = HorusCyanContainer,
  onSecondaryContainer = HorusTextPrimary,
  tertiary = HorusEmerald,
  onTertiary = HorusObsidian,
  tertiaryContainer = HorusEmeraldContainer,
  onTertiaryContainer = HorusEmerald,
  error = HorusCrimson,
  onError = HorusObsidian,
  errorContainer = HorusCrimsonContainer,
  onErrorContainer = HorusCrimson,
  background = HorusObsidian,
  onBackground = HorusTextPrimary,
  surface = HorusSlateDeep,
  onSurface = HorusTextPrimary,
  surfaceVariant = HorusSlateElevated,
  onSurfaceVariant = HorusTextSecondary,
  outline = HorusSlateBorder,
  outlineVariant = HorusSlateBorder.copy(alpha = 0.6f),
)

private val HorusLightColorScheme = lightColorScheme(
  primary = Color(0xFFB47812),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFFFEFC7),
  onPrimaryContainer = Color(0xFF3E2700),
  secondary = Color(0xFF0284C7),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFDDF2FF),
  onSecondaryContainer = Color(0xFF082F49),
  tertiary = Color(0xFF059669),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFD1FAE5),
  onTertiaryContainer = Color(0xFF064E3B),
  error = Color(0xFFDC2626),
  onError = Color.White,
  errorContainer = Color(0xFFFEE2E2),
  onErrorContainer = Color(0xFF7F1D1D),
  background = HorusLightBg,
  onBackground = HorusLightTextPrimary,
  surface = HorusLightSurface,
  onSurface = HorusLightTextPrimary,
  surfaceVariant = HorusLightSurfaceVariant,
  onSurfaceVariant = HorusLightTextSecondary,
  outline = HorusLightBorder,
  outlineVariant = HorusLightBorder.copy(alpha = 0.6f),
)

private val HorusShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun HorusSandboxTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) HorusDarkColorScheme else HorusLightColorScheme,
    typography = Typography,
    shapes = HorusShapes,
    content = content,
  )
}
