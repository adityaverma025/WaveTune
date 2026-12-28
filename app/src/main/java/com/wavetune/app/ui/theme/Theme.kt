package com.wavetune.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.AppSettings

/** Exact ByTune design tokens — pure-black canvas, Apple-Music monochrome shell. */
object WaveColors {
    val Base = Color(0xFF000000)
    val Surface = Color(0xFF0D0D0F)
    val Panel = Color(0xFF1C1C1E)
    val Elevated = Color(0xFF2C2C2E)
    val GlassBase = Color(0x66121212) // rgba(18,18,18,0.40)
    val GlassSolid = Color(0xFF121212)

    val InkHi = Color(0xFFFFFFFF)
    val Ink = Color(0xEBFFFFFF) // white @ 92%
    val InkDim = Color(0xFF8E8E93)
    val InkFaint = Color(0x8CFFFFFF) // white @ 55%
    val InkGhost = Color(0x57FFFFFF) // white @ 34%

    val Hairline = Color(0x1AFFFFFF) // white @ 10%
    val ArtworkHairline = Color(0x26FFFFFF) // white @ 15%
    val HighlightTop = Color(0x80FFFFFF) // white @ 50%
    val SelectedTint = Color(0x24FFFFFF) // white @ 14%
    val PillUnselected = Color(0x0FFFFFFF) // white @ 6%
    val Hover = Color(0x0DFFFFFF) // white @ 5%

    val Primary = Color(0xFFFFFFFF)
    val OnPrimary = Color(0xFF000000)
    val ReplayRed = Color(0xFFFA2D48)
    val VioletAccent = Color(0xFF8B5CF6)
}

object WaveRadii {
    val Row = 8.dp
    val Card = 12.dp
    val SettingsCard = 14.dp
    val Hero = 18.dp
    val Panel = 20.dp
    val Modal = 24.dp
    val Pill = 999.dp
}

object WaveMotion {
    val Standard = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1.0f)
    val Menu = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)
    val Handover = CubicBezierEasing(0.41f, 0.0f, 0.12f, 0.99f)
    val Soft = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

    const val StandardMs = 200
    const val SlideUpMs = 280
    const val MeshDriftMs = 8000
    const val ShimmerMs = 1400
    const val LyricSettleMs = 400
}

val WaveTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-1.0).sp,
        color = WaveColors.InkHi,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
        color = WaveColors.InkHi,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.44).sp,
        color = WaveColors.InkHi,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = WaveColors.InkHi,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = WaveColors.InkHi,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = WaveColors.InkDim,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = WaveColors.InkFaint,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.54.sp,
        color = WaveColors.InkDim,
    ),
)

private val DarkColors = darkColorScheme(
    primary = WaveColors.Primary,
    onPrimary = WaveColors.OnPrimary,
    background = WaveColors.Base,
    onBackground = WaveColors.InkHi,
    surface = WaveColors.Surface,
    onSurface = WaveColors.Ink,
    surfaceVariant = WaveColors.Panel,
    onSurfaceVariant = WaveColors.InkDim,
    outline = WaveColors.Hairline,
)

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

@Composable
fun WaveTuneTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppSettings provides settings) {
        MaterialTheme(
            colorScheme = DarkColors,
            typography = WaveTypography,
            content = content,
        )
    }
}
