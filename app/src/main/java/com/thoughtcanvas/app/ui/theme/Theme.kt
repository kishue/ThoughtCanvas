package com.thoughtcanvas.app.ui.theme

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

val InkCobalt = Color(0xFF2563EB)
val InkCobaltSoft = Color(0xFFDBEAFE)
val StudioWarmBg = Color(0xFFF2F0EB)
val StudioDarkBg = Color(0xFF14161B)
val CardLight = Color(0xFFFFFFFF)
val CardDark = Color(0xFF20232B)

private val LightColors = lightColorScheme(
    primary = InkCobalt,
    onPrimary = Color.White,
    primaryContainer = InkCobaltSoft,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    background = StudioWarmBg,
    onBackground = Color(0xFF111827),
    surface = CardLight,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEBE8E1),
    onSurfaceVariant = Color(0xFF525866),
    outline = Color(0xFFD5D1C8),
    error = Color(0xFFDC2626)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1F4D),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    background = StudioDarkBg,
    onBackground = Color(0xFFF3F4F6),
    surface = CardDark,
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF2B2F3A),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF3A3F4B),
    error = Color(0xFFF87171)
)

private val StudioTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun ThoughtCanvasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = scheme,
        typography = StudioTypography,
        content = content
    )
}
