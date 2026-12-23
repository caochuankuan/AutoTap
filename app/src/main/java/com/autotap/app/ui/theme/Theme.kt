package com.autotap.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Crisp light canvas + deep teal operational accent + balanced neutrals
val SurfaceCanvas = Color(0xFFF3F6F6)
val SurfaceCard = Color(0xFFFFFFFF)
val SurfaceSubtle = Color(0xFFE9EFEF)
val SurfaceMuted = Color(0xFFDEE7E7)
val BorderHairline = Color(0xFFD6E0E0)
val BorderStrong = Color(0xFFBACACA)

val TextPrimary = Color(0xFF101C1C)
val TextSecondary = Color(0xFF4F6262)
val TextTertiary = Color(0xFF7B8E8E)

val TealPrimary = Color(0xFF0F766E)
val TealDark = Color(0xFF0B5A54)
val TealContainer = Color(0xFFCCFBF1)
val TealSoft = Color(0xFFE6FAF5)
val TealOnContainer = Color(0xFF134E4A)

val ModeBlue = Color(0xFF1D4ED8)
val ModeBlueSoft = Color(0xFFEFF6FF)
val ModeTeal = Color(0xFF0F766E)
val ModeTealSoft = Color(0xFFECFEFA)
val ModeAmber = Color(0xFFB45309)
val ModeAmberSoft = Color(0xFFFFF7ED)

val StepOpen = Color(0xFF2563EB)
val StepOpenSoft = Color(0xFFEFF6FF)
val StepClick = Color(0xFF0F766E)
val StepClickSoft = Color(0xFFE6FAF5)
val StepWait = Color(0xFFD97706)
val StepWaitSoft = Color(0xFFFFFBEB)
val StepBack = Color(0xFF475569)
val StepBackSoft = Color(0xFFF1F5F9)

val AmberAccent = Color(0xFFB45309)
val AmberContainer = Color(0xFFFEF3C7)
val DangerRed = Color(0xFFB91C1C)
val DangerContainer = Color(0xFFFEE2E2)

val ConsoleBg = Color(0xFF0E1718)
val ConsoleHeaderBg = Color(0xFF152224)
val ConsoleBorder = Color(0xFF223336)
val ConsoleText = Color(0xFFD8E4E4)
val ConsoleMuted = Color(0xFF6F888A)

private val AutoTapColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = TealOnContainer,
    secondary = Color(0xFF334E4E),
    onSecondary = Color.White,
    secondaryContainer = SurfaceSubtle,
    onSecondaryContainer = TextPrimary,
    background = SurfaceCanvas,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    error = DangerRed,
    errorContainer = DangerContainer,
)

private val AutoTapTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        fontFamily = FontFamily.SansSerif,
    ),
)

private val AutoTapShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

@Composable
fun AutoTapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AutoTapColorScheme,
        typography = AutoTapTypography,
        shapes = AutoTapShapes,
        content = content,
    )
}
