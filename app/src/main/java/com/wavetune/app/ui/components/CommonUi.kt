package com.wavetune.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.ui.theme.LocalAppSettings
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveMotion
import com.wavetune.app.ui.theme.WaveRadii

/** Exact ByTune explicit badge "E" (11px, 1px white/40 border, 2dp radius). */
@Composable
fun ExplicitBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .border(1.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(2.dp))
            .padding(horizontal = 3.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "E",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = WaveColors.InkFaint,
            lineHeight = 10.sp,
        )
    }
}

/** ByTune white play FAB (always white fill, black glyph — no violet buttons). */
@Composable
fun PlayFab(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = size * 0.44f,
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(elevation = 12.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(WaveColors.Primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) WaveIcons.Pause else WaveIcons.Play,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = WaveColors.OnPrimary,
            modifier = Modifier
                .size(iconSize)
                .offset(x = if (isPlaying) 0.dp else 1.dp),
        )
    }
}

/** ByTune pill chip: selected = white bg / black text, unselected = white@6%. */
@Composable
fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        if (selected) WaveColors.Primary else WaveColors.PillUnselected,
        tween(180, easing = WaveMotion.Standard),
        label = "pillBg",
    )
    val fg by animateColorAsState(
        if (selected) WaveColors.OnPrimary else WaveColors.Ink,
        tween(180, easing = WaveMotion.Standard),
        label = "pillFg",
    )
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(WaveRadii.Pill))
            .background(bg)
            .border(
                width = 0.5.dp,
                color = if (selected) Color.Transparent else WaveColors.Hairline,
                shape = RoundedCornerShape(WaveRadii.Pill),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}

/** Exact ByTune 42×26 monochrome switch: white track + black knob when on. */
@Composable
fun WaveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColor by animateColorAsState(
        if (checked) WaveColors.Primary else Color.White.copy(alpha = 0.16f),
        tween(180, easing = WaveMotion.Standard),
        label = "swTrack",
    )
    val knobColor by animateColorAsState(
        if (checked) WaveColors.OnPrimary else Color.White,
        tween(180, easing = WaveMotion.Standard),
        label = "swKnob",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = tween(180, easing = WaveMotion.Standard),
        label = "swOffset",
    )

    Box(
        modifier = modifier
            .size(width = 42.dp, height = 26.dp)
            .clip(RoundedCornerShape(WaveRadii.Pill))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}

/** Segmented control: elevated track, white active pill with black label. */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(WaveColors.Elevated)
            .padding(2.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) WaveColors.Primary else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) WaveColors.OnPrimary else WaveColors.InkDim,
                )
            }
        }
    }
}

/** Live 3-bar equalizer indicator on the currently playing row. */
@Composable
fun PlayingBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = WaveColors.Primary,
) {
    val reduce = LocalAppSettings.current.reduceAnimation
    val transition = rememberInfiniteTransition(label = "eqBars")
    val b1 by if (isPlaying && !reduce) transition.animateFloat(
        0.28f, 1.0f,
        infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1",
    ) else animateFloatAsState(if (isPlaying) 0.7f else 0.3f, label = "b1s")
    val b2 by if (isPlaying && !reduce) transition.animateFloat(
        0.95f, 0.25f,
        infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2",
    ) else animateFloatAsState(if (isPlaying) 1f else 0.45f, label = "b2s")
    val b3 by if (isPlaying && !reduce) transition.animateFloat(
        0.35f, 0.88f,
        infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3",
    ) else animateFloatAsState(if (isPlaying) 0.55f else 0.25f, label = "b3s")

    Row(
        modifier = modifier.size(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(b1, b2, b3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(fraction.coerceIn(0.2f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
    }
}

/** ByTune skeleton shimmer (1.4s linear, white 4.5% → 8.5%). */
fun Modifier.shimmer(): Modifier = composed {
    val reduce = LocalAppSettings.current.reduceAnimation
    if (reduce) {
        background(Color.White.copy(alpha = 0.055f))
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val shift by transition.animateFloat(
            initialValue = -400f,
            targetValue = 1200f,
            animationSpec = infiniteRepeatable(
                animation = tween(WaveMotion.ShimmerMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shift",
        )
        background(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.045f),
                    Color.White.copy(alpha = 0.095f),
                    Color.White.copy(alpha = 0.045f),
                ),
                start = Offset(shift, 0f),
                end = Offset(shift + 420f, 120f),
            ),
        )
    }
}

/** Round translucent icon button used inside Now Playing & headers. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    active: Boolean = false,
    tint: Color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
    bgColor: Color = if (active) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.10f),
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(0.5.dp, Color.White.copy(alpha = if (active) 0.28f else 0.12f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun WaveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    trackHeight: Dp = 4.dp,
    thumbSize: Dp = 12.dp,
) {
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f))
        .coerceIn(0f, 1f)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(valueRange) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        fun updateAt(x: Float) {
                            val f = (x / w).coerceIn(0f, 1f)
                            onValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                        }
                        updateAt(down.position.x)
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null && change.pressed) {
                                change.consume()
                                updateAt(change.position.x)
                            }
                        } while (event.changes.any { it.id == down.id && it.pressed })
                        onValueChangeFinished?.invoke()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val totalW = maxWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(WaveRadii.Pill))
                .background(Color.White.copy(alpha = 0.24f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(WaveRadii.Pill))
                    .background(Color.White),
            )
        }
        Box(
            modifier = Modifier
                .offset(x = ((totalW - thumbSize) * fraction).coerceAtLeast(0.dp))
                .size(thumbSize)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val m = seconds / 60
    val s = seconds % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val m = totalSec / 60
    val s = totalSec % 60
    return "$m:${s.toString().padStart(2, '0')}"
}
