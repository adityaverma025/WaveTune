package com.wavetune.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Shared HazeState for the main scrollable content layer behind floating glass chrome. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Exact ByTune `.glass` / `.glass-strong` liquid-glass recipe:
 * - Real-time backdrop blur (20dp / 28dp) via Haze
 * - 165° subtle white specular sheen (4.5% → 1.5%)
 * - Dark tint (#121212 @ 0.40 or near-opaque 0.94 for floating sheets)
 * - 0.5dp hairline edge (white @ 10%)
 * - Top inner rim highlight catching the light (white @ 35%)
 * - Automatic solid #121212 fallback when `reduceDynamicBlur` is enabled or `liquidGlass` is off
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    hazeState: HazeState? = LocalHazeState.current,
    strong: Boolean = false,
    blurRadius: Dp = if (strong) 22.dp else 14.dp,
    borderColor: Color = WaveColors.Hairline,
    topHighlightAlpha: Float = if (strong) 0.28f else 0.36f,
): Modifier {
    val settings = LocalAppSettings.current
    val useBlur = settings.liquidGlass && !settings.reduceDynamicBlur && hazeState != null
    val tintColor = if (strong) {
        Color(0xF0111113)
    } else if (useBlur) {
        Color(0x88121212)
    } else {
        Color(0xEB121212)
    }

    val hazeStyle = remember(blurRadius, tintColor) {
        HazeStyle(
            backgroundColor = Color(0xFF121212),
            tints = listOf(HazeTint(tintColor)),
            blurRadius = blurRadius,
            noiseFactor = 0.04f,
        )
    }

    val sheenBrush = remember(strong) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (strong) 0.055f else 0.048f),
                0.55f to Color.White.copy(alpha = if (strong) 0.015f else 0.014f),
                1.0f to Color.Transparent,
            ),
            start = Offset.Zero,
            end = Offset(600f, 900f),
        )
    }

    return this
        .clip(shape)
        .then(
            if (useBlur) {
                Modifier.hazeEffect(state = checkNotNull(hazeState), style = hazeStyle)
            } else {
                Modifier.background(if (strong) Color(0xF5151518) else WaveColors.GlassSolid.copy(alpha = 0.94f), shape)
            }
        )
        .background(sheenBrush, shape)
        .border(width = 0.5.dp, color = borderColor, shape = shape)
        .drawWithContent {
            drawContent()
            // Subtle top specular edge highlight (ByTune inset 0 0.5px 0 white)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = topHighlightAlpha),
                        Color.White.copy(alpha = topHighlightAlpha),
                        Color.Transparent,
                    ),
                ),
                start = Offset(size.width * 0.08f, 0.5f),
                end = Offset(size.width * 0.92f, 0.5f),
                strokeWidth = 1f,
            )
        }
}
