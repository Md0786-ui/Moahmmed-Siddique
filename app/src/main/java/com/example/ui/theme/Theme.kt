package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme =
  darkColorScheme(
    primary = NavyPrimaryDark,
    onPrimary = NavyInkDark,
    primaryContainer = RoyalSlate,
    onPrimaryContainer = Color.White,
    secondary = BrassDark,
    onSecondary = NavyInkDark,
    secondaryContainer = Color(0xFF423011),
    onSecondaryContainer = BrassGoldContainer,
    tertiary = EmeraldDark,
    onTertiary = NavyInkDark,
    tertiaryContainer = Color(0xFF0A3D29),
    onTertiaryContainer = EmeraldCreditContainer,
    error = CrimsonDark,
    errorContainer = Color(0xFF4E1515),
    onErrorContainer = CrimsonDebitContainer,
    background = DarkBackground,
    onBackground = Color(0xFFEAF0F6),
    surface = DarkSurface,
    onSurface = Color(0xFFEAF0F6),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFAEC0D6),
    outline = DarkOutline,
    outlineVariant = Color(0xFF22344D),
  )

private val LightColorScheme =
  lightColorScheme(
    primary = NavyInk,
    onPrimary = Color.White,
    primaryContainer = SurfaceTint,
    onPrimaryContainer = NavyInk,
    secondary = BrassGold,
    onSecondary = Color.White,
    secondaryContainer = BrassGoldContainer,
    onSecondaryContainer = Color(0xFF5D3E0A),
    tertiary = EmeraldCredit,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldCreditContainer,
    onTertiaryContainer = Color(0xFF064B30),
    error = CrimsonDebit,
    errorContainer = CrimsonDebitContainer,
    onErrorContainer = Color(0xFF7A1414),
    background = LedgerPaper,
    onBackground = TextPrimaryLight,
    surface = SurfaceWhite,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceTint,
    onSurfaceVariant = TextSecondaryLight,
    outline = HairlineBorder,
    outlineVariant = Color(0xFFE8ECF2),
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
