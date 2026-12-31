package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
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

private val HorusShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun HorusSandboxTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = HorusDarkColorScheme,
    typography = Typography,
    shapes = HorusShapes,
    content = content,
  )
}
