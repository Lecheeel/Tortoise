package io.github.lecheeel.tortoise.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xFF205443), onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EBDF), onPrimaryContainer = Color(0xFF143B2E),
    secondary = Color(0xFF765B29), secondaryContainer = Color(0xFFF1E1BC),
    onSecondaryContainer = Color(0xFF4B3512),
    background = Color(0xFFF7F5EF), onBackground = Color(0xFF1B221E),
    surface = Color(0xFFFCFAF5), onSurface = Color(0xFF1B221E),
    surfaceContainerLowest = Color(0xFFFFFDF9), surfaceContainerLow = Color(0xFFF5F3EC),
    surfaceContainer = Color(0xFFEFEEE6), surfaceContainerHigh = Color(0xFFE8EAE1),
    onSurfaceVariant = Color(0xFF566059), outline = Color(0xFF7B877D), outlineVariant = Color(0xFFD5DCD1)
)

private val dark = darkColorScheme(
    primary = Color(0xFFA5D9C0), onPrimary = Color(0xFF11372A),
    primaryContainer = Color(0xFF244C3D), onPrimaryContainer = Color(0xFFD1F2DD),
    secondary = Color(0xFFE3C486), secondaryContainer = Color(0xFF564320),
    onSecondaryContainer = Color(0xFFFFE4AE),
    background = Color(0xFF121914), onBackground = Color(0xFFE8EEE6),
    surface = Color(0xFF17211B), onSurface = Color(0xFFE8EEE6),
    surfaceContainerLowest = Color(0xFF101610), surfaceContainerLow = Color(0xFF1B251F),
    surfaceContainer = Color(0xFF202C24), surfaceContainerHigh = Color(0xFF29372D),
    onSurfaceVariant = Color(0xFFBECBC0), outline = Color(0xFF89998C), outlineVariant = Color(0xFF3C4C41)
)

private val typography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 35.sp, lineHeight = 43.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 29.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 21.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 22.sp)
)

@Composable
internal fun TortoiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = typography, content = content)
}
