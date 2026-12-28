package com.wavetune.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ByTune-inspired startup intro (`src/intro.ts` + `src/intro.css`):
 * 1. Squircle logo tile springs in over pure dark `#0A0A0A`
 * 2. Four monochrome soundwave bars draw in with staggered light
 * 3. Tile glides left while "WaveTune" letters rise smoothly one by one
 * 4. Fades cleanly into the warmed-up Home screen (never blocks > 1.7s)
 */
@Composable
fun LaunchIntro(
    reduceMotion: Boolean,
    onFinished: () -> Unit,
) {
    val tileScale = remember { Animatable(if (reduceMotion) 1f else 0.72f) }
    val tileAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val tileShiftX = remember { Animatable(if (reduceMotion) 0f else 82f) }
    val barHeights = remember { List(4) { Animatable(if (reduceMotion) 1f else 0.12f) } }
    val word = "WaveTune"
    val letterProgress = remember { List(word.length) { Animatable(if (reduceMotion) 1f else 0f) } }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(220L)
            overlayAlpha.animateTo(0f, tween(160))
            onFinished()
            return@LaunchedEffect
        }

        // Phase 1: tile pop-in with spring overshoot
        launch { tileAlpha.animateTo(1f, tween(220, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))) }
        launch {
            tileScale.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
            )
        }

        // Phase 2: waveform bars animate in with crisp stagger
        barHeights.forEachIndexed { idx, anim ->
            launch {
                delay(120L + idx * 70L)
                anim.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 420f))
            }
        }

        // Phase 3: tile glides left into lockup as letters rise (ByTune's cubic ease)
        delay(560L)
        launch {
            tileShiftX.animateTo(0f, tween(460, easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)))
        }
        letterProgress.forEachIndexed { idx, anim ->
            launch {
                delay(110L + idx * 38L)
                anim.animateTo(1f, tween(400, easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)))
            }
        }

        // Phase 4: brief settle & silky dissolve into the app
        delay(860L)
        overlayAlpha.animateTo(0f, tween(340, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(Color(0xFF0A0A0A)),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle ambient center glow behind lockup
        Box(
            modifier = Modifier
                .size(280.dp)
                .alpha(tileAlpha.value * 0.22f)
                .background(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.25f), Color.Transparent),
                    ),
                ),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Squircle logo tile (WaveTune's own 4-bar waveform mark per NOTICE)
            val baseHeights = listOf(14f, 26f, 34f, 20f)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = tileShiftX.value
                        scaleX = tileScale.value
                        scaleY = tileScale.value
                        alpha = tileAlpha.value
                    }
                    .size(64.dp)
                    .shadow(20.dp, RoundedCornerShape(17.dp))
                    .clip(RoundedCornerShape(17.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF000000))))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(17.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    baseHeights.forEachIndexed { idx, h ->
                        Box(
                            modifier = Modifier
                                .width(4.5.dp)
                                .height((h * barHeights[idx].value).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White),
                        )
                    }
                }
            }

            // Staggered rising wordmark
            Row {
                word.forEachIndexed { idx, ch ->
                    val p = letterProgress[idx].value
                    Text(
                        text = ch.toString(),
                        fontSize = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.9).sp,
                        color = Color.White,
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = p
                                translationY = (1f - p) * 20f
                            },
                    )
                }
            }
        }
    }
}
