package com.locai.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.locai.app.data.model.AppThemeMode

val LocAiEmerald = Color(0xFF10A37F)
val LocAiAmber = Color(0xFFF59E0B)
val LocAiRed = Color(0xFFEF4444)

private val ChatGptDarkColors = darkColorScheme(
    primary = LocAiEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF133A31),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFECECEC),
    onSecondary = Color(0xFF171717),
    background = Color(0xFF212121),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF171717),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2F2F2F),
    onSurfaceVariant = Color(0xFFB4B4B4),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF262626),
    surfaceContainerHigh = Color(0xFF2F2F2F),
    outline = Color(0xFF3E3E42),
    outlineVariant = Color(0xFF2E2E32),
    error = LocAiRed,
    onError = Color.White
)

private val ChatGptLightColors = lightColorScheme(
    primary = LocAiEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF065F46),
    secondary = Color(0xFF0D0D0D),
    onSecondary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFF9F9F9),
    onSurface = Color(0xFF0D0D0D),
    surfaceVariant = Color(0xFFF4F4F4),
    onSurfaceVariant = Color(0xFF5D5D5D),
    surfaceContainerLow = Color(0xFFF7F7F8),
    surfaceContainer = Color(0xFFF0F0F2),
    surfaceContainerHigh = Color(0xFFEBEBED),
    outline = Color(0xFFE5E5E5),
    outlineVariant = Color(0xFFECECEC),
    error = LocAiRed,
    onError = Color.White
)

private val LocAiTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun LocAiTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (isDark) ChatGptDarkColors else ChatGptLightColors,
        typography = LocAiTypography,
        content = content
    )
}
