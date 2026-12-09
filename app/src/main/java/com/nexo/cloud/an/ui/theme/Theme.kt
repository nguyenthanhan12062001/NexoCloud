package com.nexo.cloud.an.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.cloud.an.R
import com.nexo.cloud.an.core.model.ThemeMode

object NexoColors {
    // Light Porcelain & Electric Cobalt Palette
    val BgLight = Color(0xFFF3F6FC)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceElevatedLight = Color(0xFFF8FAFF)
    val AccentBlue = Color(0xFF1A6DFF)
    val AccentIndigo = Color(0xFF3D5AFE)
    val AccentCyan = Color(0xFF0EA5E9)
    val AccentBlueSoft = Color(0xFFE5EEFF)
    val TextPrimaryLight = Color(0xFF0F172A)
    val TextSecondaryLight = Color(0xFF64748B)
    val DividerLight = Color(0xFFE2E8F0)

    // Category Pastels (Light) & Tints
    val PastelPhoto = Color(0xFFE6F0FF)
    val PastelVideo = Color(0xFFEEE9FE)
    val PastelDoc = Color(0xFFFFF1E0)
    val PastelAudio = Color(0xFFE5F9ED)
    val PastelArchive = Color(0xFFEDF1F7)

    val TintPhoto = Color(0xFF1A6DFF)
    val TintVideo = Color(0xFF7C3AED)
    val TintDoc = Color(0xFFD97706)
    val TintAudio = Color(0xFF16A34A)
    val TintArchive = Color(0xFF475569)

    val SuccessGreen = Color(0xFF16A34A)
    val WarningAmber = Color(0xFFD97706)
    val ErrorRed = Color(0xFFDC2626)

    // Dark Deep Obsidian Slate Palette
    val BgDark = Color(0xFF0B0F17)
    val SurfaceDark = Color(0xFF131A26)
    val SurfaceVariantDark = Color(0xFF1C2536)
    val AccentBlueDark = Color(0xFF5A9BFF)
    val AccentBlueSoftDark = Color(0xFF172B4D)
    val TextPrimaryDark = Color(0xFFF8FAFC)
    val TextSecondaryDark = Color(0xFF94A3B8)
    val DividerDark = Color(0xFF222E42)
}

private val LightColors = lightColorScheme(
    primary = NexoColors.AccentBlue,
    onPrimary = Color.White,
    primaryContainer = NexoColors.AccentBlueSoft,
    onPrimaryContainer = Color(0xFF0D47A1),
    secondary = NexoColors.AccentCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0369A1),
    background = NexoColors.BgLight,
    onBackground = NexoColors.TextPrimaryLight,
    surface = NexoColors.SurfaceLight,
    onSurface = NexoColors.TextPrimaryLight,
    surfaceVariant = Color(0xFFE8EEF8),
    onSurfaceVariant = NexoColors.TextSecondaryLight,
    surfaceContainerLow = NexoColors.SurfaceElevatedLight,
    outline = Color(0xFFCBD5E1),
    outlineVariant = NexoColors.DividerLight,
    error = NexoColors.ErrorRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = NexoColors.AccentBlueDark,
    onPrimary = Color(0xFF061936),
    primaryContainer = NexoColors.AccentBlueSoftDark,
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF12324A),
    onSecondaryContainer = Color(0xFFBAE6FD),
    background = NexoColors.BgDark,
    onBackground = NexoColors.TextPrimaryDark,
    surface = NexoColors.SurfaceDark,
    onSurface = NexoColors.TextPrimaryDark,
    surfaceVariant = NexoColors.SurfaceVariantDark,
    onSurfaceVariant = NexoColors.TextSecondaryDark,
    surfaceContainerLow = Color(0xFF161E2C),
    outline = Color(0xFF334155),
    outlineVariant = NexoColors.DividerDark,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@OptIn(ExperimentalTextApi::class)
val DisplayFontFamily = FontFamily(
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    )
)

@OptIn(ExperimentalTextApi::class)
val BodyFontFamily = FontFamily(
    Font(
        resId = R.font.inter,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.inter,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
val MonoFontFamily = FontFamily(
    Font(
        resId = R.font.jetbrains_mono,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.jetbrains_mono,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.jetbrains_mono,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    )
)

val NexoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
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
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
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

val NexoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
        shapes = NexoShapes,
        content = content
    )
}
