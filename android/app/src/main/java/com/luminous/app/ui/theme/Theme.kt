package com.luminous.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LuminousColors {
    val Background = Color(0xFF08080B)
    val BackgroundLight = Color(0xFFF6F6FA)
    val Surface = Color(0xFF121218)
    val SurfaceElevated = Color(0xFF1B1B24)
    val SurfaceLight = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFF5F5FA)
    val TextSecondary = Color(0xFFA9A9B8)
    val TextTertiary = Color(0xFF717182)
    val Divider = Color(0x14FFFFFF)

    val Violet = Color(0xFFB388FF)
    val Purple = Color(0xFF9C6BFF)
    val Blue = Color(0xFF64B5F6)
    val Cyan = Color(0xFF4DD0E1)
    val Green = Color(0xFF69F0AE)
    val Pink = Color(0xFFF48FB1)
    val Red = Color(0xFFFF6B6B)

    fun accent(name: String): Color = when (name) {
        "purple" -> Purple
        "red" -> Red
        "blue" -> Blue
        "cyan" -> Cyan
        "green" -> Green
        "pink" -> Pink
        else -> Violet
    }
}

val LuminousTypography = Typography(
    displayLarge = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

private val LuminousShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun LuminousTheme(
    themeMode: String = "system",
    accent: String = "violet",
    dynamicColor: Boolean = true,
    customAccentArgb: Int? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark", "amoled" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val accentColor = if (accent == "custom" && customAccentArgb != null) {
        Color(customAccentArgb)
    } else {
        LuminousColors.accent(accent)
    }

    val baseScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        darkColorScheme(
            primary = accentColor,
            onPrimary = Color.Black,
            secondary = accentColor.copy(alpha = 0.8f),
            background = LuminousColors.Background,
            surface = LuminousColors.Surface,
            surfaceVariant = LuminousColors.SurfaceElevated,
            onBackground = LuminousColors.TextPrimary,
            onSurface = LuminousColors.TextPrimary,
            onSurfaceVariant = LuminousColors.TextSecondary,
            outline = LuminousColors.Divider,
        )
    } else {
        lightColorScheme(
            primary = accentColor,
            onPrimary = Color.White,
            background = LuminousColors.BackgroundLight,
            surface = LuminousColors.SurfaceLight,
            surfaceVariant = Color(0xFFEDEDF4),
            onBackground = Color(0xFF14141C),
            onSurface = Color(0xFF14141C),
            onSurfaceVariant = Color(0xFF5E5E70),
        )
    }

    var scheme = baseScheme.copy(
        primary = accentColor,
        onPrimary = if (dark) Color.Black else Color.White,
        secondary = accentColor,
        onSecondary = if (dark) Color.Black else Color.White,
        primaryContainer = accentColor.copy(alpha = 0.25f),
        onPrimaryContainer = accentColor,
    )
    if (themeMode == "amoled") {
        scheme = scheme.copy(background = Color.Black, surface = Color.Black, surfaceVariant = Color(0xFF0B0B0B))
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = LuminousTypography,
        shapes = LuminousShapes,
        content = content,
    )
}
