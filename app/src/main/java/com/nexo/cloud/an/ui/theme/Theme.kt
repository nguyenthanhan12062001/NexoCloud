package com.nexo.cloud.an.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.model.ThemeMode

object NexoColors {
    val BgLight = Color(0xFFF6F7FA)
    val SurfaceLight = Color(0xFFFFFFFF)
    val AccentBlue = Color(0xFF2689D8)
    val AccentBlueSoft = Color(0xFFE8F3FC)
    val TextPrimaryLight = Color(0xFF18212F)
    val TextSecondaryLight = Color(0xFF87909E)
    val DividerLight = Color(0xFFEDF0F4)

    val PastelPhoto = Color(0xFFEAF4FE)
    val PastelVideo = Color(0xFFF1ECFE)
    val PastelDoc = Color(0xFFFFF3E4)
    val PastelAudio = Color(0xFFE9F8EE)
    val PastelArchive = Color(0xFFF0F2F7)

    val SuccessGreen = Color(0xFF27AE60)
    val ErrorRed = Color(0xFFE05252)

    val BgDark = Color(0xFF0F141C)
    val SurfaceDark = Color(0xFF18202C)
    val AccentBlueDark = Color(0xFF4BA3EE)
    val AccentBlueSoftDark = Color(0xFF1B334B)
    val TextPrimaryDark = Color(0xFFF1F4F9)
    val TextSecondaryDark = Color(0xFF98A2B3)
    val DividerDark = Color(0xFF253041)
}

private val LightColors = lightColorScheme(
    primary = NexoColors.AccentBlue,
    onPrimary = Color.White,
    primaryContainer = NexoColors.AccentBlueSoft,
    onPrimaryContainer = NexoColors.AccentBlue,
    secondary = NexoColors.AccentBlue,
    background = NexoColors.BgLight,
    onBackground = NexoColors.TextPrimaryLight,
    surface = NexoColors.SurfaceLight,
    onSurface = NexoColors.TextPrimaryLight,
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = NexoColors.TextSecondaryLight,
    outlineVariant = NexoColors.DividerLight,
    error = NexoColors.ErrorRed
)

private val DarkColors = darkColorScheme(
    primary = NexoColors.AccentBlueDark,
    onPrimary = Color(0xFF071B2E),
    primaryContainer = NexoColors.AccentBlueSoftDark,
    onPrimaryContainer = NexoColors.AccentBlueDark,
    secondary = NexoColors.AccentBlueDark,
    background = NexoColors.BgDark,
    onBackground = NexoColors.TextPrimaryDark,
    surface = NexoColors.SurfaceDark,
    onSurface = NexoColors.TextPrimaryDark,
    surfaceVariant = Color(0xFF202A3A),
    onSurfaceVariant = NexoColors.TextSecondaryDark,
    outlineVariant = NexoColors.DividerDark,
    error = NexoColors.ErrorRed
)

val DisplayFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

val NexoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun NexoCloudTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = NexoTypography,
        content = content
    )
}
