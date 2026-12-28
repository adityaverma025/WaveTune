package com.wavetune.app.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.LyricsResult
import com.wavetune.app.data.model.SyncedLyricLine
import com.wavetune.app.ui.theme.LocalAppSettings
import com.wavetune.app.ui.theme.WaveColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * ByTune / Apple Music–grade synced lyrics engine:
 * 1. **Soft-edged horizontal gradient wipe (`BlendMode.DstIn`)** traveling left-to-right across
 *    each singing word's letters (and across line-synced lines!).
 * 2. **Duration-aware glow & swell (`lyricMotion.ts`)**: short words get a gentle lift; held
 *    words swell (`1.07x`), lift (`2.8dp`), and bloom with a cached GPU white glow.
 * 3. **Depth-of-field softness** on inactive rows (Android 12+ hardware `BlurEffect`, matching
 *    ByTune's `[0, 1, 1, 1.7, 2.4]` softness ladder, gated by settings & reduceDynamicBlur).
 * 4. **Staggered "fan" handover scroll** using ByTune's `cubic-bezier(0.41, 0, 0.12, 0.99)` curve.
 * 5. **Backing vocal treatment** for `isBackground` / parenthetical `(ad-lib)` lines.
 */
private val HANDOVER_EASE = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private val ROW_LIGHT = floatArrayOf(1f, 0.72f, 0.50f, 0.34f, 0.24f)
private val ROW_SOFTNESS_DP = floatArrayOf(0f, 0.85f, 1.15f, 1.75f, 2.4f)
private const val ROW_ACTIVE_SCALE = 1.04f
private const val ROW_REST_SCALE = 0.955f
private const val UNSUNG_ALPHA = 0.40f
private const val HELD_WORD_SEC = 0.42

private val HELD_WORD_GLOW = Shadow(
    color = Color.White.copy(alpha = 0.72f),
    offset = Offset.Zero,
    blurRadius = 30f,
)
private val SOFT_LINE_GLOW = Shadow(
    color = Color.White.copy(alpha = 0.38f),
    offset = Offset.Zero,
    blurRadius = 18f,
)

private val LOADING_PHRASES = listOf(
    "Lining up the lyrics…",
    "Catching the chorus…",
    "Tuning the words…",
    "Finding the verse…",
)

private data class LyricChunk(
    val text: String,
    val startSec: Double,
    val endSec: Double,
    val trailingSpace: Boolean,
)

private fun isBackingLine(line: SyncedLyricLine): Boolean {
    if (line.isBackground) return true
    val t = line.text.trim()
    return t.length > 2 && t.startsWith("(") && t.endsWith(")")
}

private fun buildLyricWordGroups(line: SyncedLyricLine): List<List<LyricChunk>> {
    val full = line.text
    if (full.isBlank() || line.words.isEmpty()) return emptyList()
    val chunks = mutableListOf<LyricChunk>()
    var cursor = 0
    var matchedAny = false

    line.words.forEachIndexed { idx, w ->
        val token = w.text.trim()
        if (token.isEmpty()) return@forEachIndexed
        val foundAt = full.indexOf(token, startIndex = cursor, ignoreCase = true)
        if (foundAt >= 0) {
            matchedAny = true
            if (foundAt > cursor) {
                val gap = full.substring(cursor, foundAt)
                if (gap.any { it.isWhitespace() }) {
                    if (chunks.isNotEmpty()) {
                        val last = chunks.last()
                        chunks[chunks.lastIndex] = last.copy(trailingSpace = true)
                    }
                } else {
                    chunks += LyricChunk(gap, w.startSec, w.startSec, trailingSpace = false)
                }
            }
            val end = foundAt + token.length
            chunks += LyricChunk(full.substring(foundAt, end), w.startSec, w.endSec, trailingSpace = false)
            cursor = end
        } else if (!matchedAny) {
            val nextStart = line.words.getOrNull(idx + 1)?.text?.startsWith(' ') == true
            val needsSpace = w.text.endsWith(' ') || nextStart
            chunks += LyricChunk(token, w.startSec, w.endSec, trailingSpace = needsSpace)
        }
    }

    if (matchedAny && cursor < full.length) {
        val tail = full.substring(cursor)
        if (tail.isNotEmpty()) {
            val lastEnd = chunks.lastOrNull()?.endSec ?: line.timeSec
            if (tail.first().isWhitespace() && chunks.isNotEmpty()) {
                val last = chunks.last()
                chunks[chunks.lastIndex] = last.copy(trailingSpace = true)
            }
            val trimmedTail = tail.trim()
            if (trimmedTail.isNotEmpty()) {
                chunks += LyricChunk(trimmedTail, lastEnd, lastEnd, trailingSpace = false)
            }
        }
    }

    val groups = mutableListOf<List<LyricChunk>>()
    var current = mutableListOf<LyricChunk>()
    for (c in chunks) {
        current.add(c)
        if (c.trailingSpace) {
            groups.add(current)
            current = mutableListOf()
        }
    }
    if (current.isNotEmpty()) groups.add(current)
    return groups
}

@Composable
fun SyncedLyricsView(
    lyrics: LyricsResult?,
    loading: Boolean,
    positionMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    trackKey: String?,
    modifier: Modifier = Modifier,
) {
    val settings = LocalAppSettings.current
    val density = LocalDensity.current
    val loadingPhrase = remember(trackKey) { LOADING_PHRASES[abs(trackKey.hashCode()) % LOADING_PHRASES.size] }
    val blurEnabled = settings.blurUnfocusedLyrics && !settings.reduceDynamicBlur && !settings.reduceAnimation && Build.VERSION.SDK_INT >= 31

    // Pre-cache the 4 hardware blur effects so inactive rows never allocate RenderEffects per frame
    val cachedBlurs = remember(blurEnabled, density) {
        if (!blurEnabled) List(ROW_SOFTNESS_DP.size) { null }
        else ROW_SOFTNESS_DP.map { dp ->
            if (dp <= 0f || Build.VERSION.SDK_INT < 31) null
            else {
                val px = with(density) { dp.dp.toPx() }
                AndroidRenderEffect.createBlurEffect(px, px, Shader.TileMode.DECAL).asComposeRenderEffect()
            }
        }
    }

    var smoothSec by remember(trackKey) { mutableDoubleStateOf(positionMs / 1000.0) }
    LaunchedEffect(positionMs) {
        val target = positionMs / 1000.0
        if (!isPlaying || abs(target - smoothSec) > 0.35) smoothSec = target
    }
    LaunchedEffect(isPlaying, trackKey) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                    smoothSec += dt * settings.playbackSpeed
                }
                lastNanos = nanos
            }
        }
    }

    val offsetSec = settings.lyricsOffsetSec
    val effectiveSecProvider = remember(offsetSec) { { smoothSec + offsetSec } }

    if (loading) {
        val pulse = rememberInfiniteTransition(label = "lyricsPulse")
            .animateFloat(0.42f, 0.80f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p").value
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = loadingPhrase,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = WaveColors.InkHi.copy(alpha = pulse),
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    if (lyrics == null || (lyrics.lines.isEmpty() && lyrics.plainText.isNullOrBlank())) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No lyrics found for this track", fontSize = 15.sp, color = WaveColors.InkFaint)
        }
        return
    }

    val syncedLines = lyrics.lines.takeIf { settings.syncedLyrics && it.isNotEmpty() }
    val listState = rememberLazyListState()

    if (syncedLines == null) {
        val plain = lyrics.plainText?.takeIf { it.isNotBlank() } ?: lyrics.lines.joinToString("\n") { it.text }
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(plain.lines().filter { it.isNotBlank() }) { _, line ->
                Text(line, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = WaveColors.Ink.copy(alpha = 0.88f))
            }
            item {
                Spacer(Modifier.height(16.dp))
                Text("Lyrics from ${lyrics.source}", fontSize = 12.sp, color = WaveColors.InkFaint)
            }
        }
        return
    }

    // Lead-in handover index (+0.32s ahead, matching ByTune's LEAD_MIN_MS scroll feel)
    val activeIndex by remember(syncedLines, offsetSec) {
        derivedStateOf {
            val sec = smoothSec + offsetSec
            var idx = -1
            for (i in syncedLines.indices) {
                if (syncedLines[i].timeSec <= sec + 0.16) idx = i else break
            }
            idx
        }
    }
    val scrollTargetIndex by remember(syncedLines, offsetSec) {
        derivedStateOf {
            val sec = smoothSec + offsetSec
            var idx = -1
            for (i in syncedLines.indices) {
                if (syncedLines[i].timeSec <= sec + 0.36) idx = i else break
            }
            idx
        }
    }
    val showIntroDots by remember(syncedLines, offsetSec) {
        derivedStateOf {
            val first = syncedLines.firstOrNull() ?: return@derivedStateOf false
            first.timeSec >= 5.0 && (smoothSec + offsetSec) < first.timeSec
        }
    }

    LaunchedEffect(scrollTargetIndex) {
        if (scrollTargetIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((scrollTargetIndex - 2).coerceAtLeast(0))
        }
    }

    val fanBasePx = with(density) { 10.dp.toPx() }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 26.dp, end = 40.dp, top = 92.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (showIntroDots) {
            item(key = "intro_break") {
                val firstSec = syncedLines.first().timeSec
                InstrumentalDots(progressProvider = { (effectiveSecProvider() / firstSec).toFloat().coerceIn(0f, 1f) })
            }
        }

        itemsIndexed(
            items = syncedLines,
            key = { i, l -> "${i}_${l.timeSec}_${l.text.take(8)}" },
        ) { index, line ->
            val distance = if (activeIndex < 0) 1 else abs(index - activeIndex)
            val clampedDist = distance.coerceAtMost(ROW_LIGHT.lastIndex)
            val isActive = index == activeIndex
            val isPast = activeIndex > index
            val backing = remember(line) { isBackingLine(line) }
            val nextStart = syncedLines.getOrNull(index + 1)?.timeSec ?: (line.timeSec + 3.5)
            val estimatedEnd = line.endSec?.takeIf { it > line.timeSec } ?: nextStart.coerceAtLeast(line.timeSec + 0.8)

            val targetAlpha = when {
                backing && isActive -> 0.84f
                backing -> ROW_LIGHT[clampedDist] * 0.72f
                else -> ROW_LIGHT[clampedDist]
            }
            val targetScale = when {
                backing && isActive -> 0.96f
                backing -> 0.90f
                isActive -> ROW_ACTIVE_SCALE
                else -> ROW_REST_SCALE
            }

            // Staggered fan handover delay behind the active row (ByTune FAN_SHARE = 0.06)
            val fanDelayMs = (clampedDist * 32).coerceAtMost(110)
            val alpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(400, delayMillis = fanDelayMs, easing = HANDOVER_EASE),
                label = "lAlpha",
            )
            val scale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 240f),
                label = "lScale",
            )
            // Subtle vertical fan breathing as lines hand over
            val fanShift by animateFloatAsState(
                targetValue = when {
                    isActive -> 0f
                    isPast -> -(clampedDist.coerceAtMost(3)) * 0.28f * fanBasePx
                    else -> (clampedDist.coerceAtMost(3)) * 0.42f * fanBasePx
                },
                animationSpec = tween(420, delayMillis = fanDelayMs, easing = HANDOVER_EASE),
                label = "lFan",
            )

            val rowBlur = cachedBlurs[clampedDist]

            val prevEnd = syncedLines.getOrNull(index - 1)?.endSec ?: syncedLines.getOrNull(index - 1)?.timeSec
            val hasBreakBefore = prevEnd != null && (line.timeSec - prevEnd) >= 5.0

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasBreakBefore) {
                    val cur = effectiveSecProvider()
                    if (cur >= prevEnd!! && cur < line.timeSec) {
                        val gap = (line.timeSec - prevEnd).coerceAtLeast(0.1)
                        InstrumentalDots(progressProvider = { ((effectiveSecProvider() - prevEnd) / gap).toFloat().coerceIn(0f, 1f) })
                    }
                }

                ByTuneLyricRow(
                    line = line,
                    estimatedEndSec = estimatedEnd,
                    isActive = isActive,
                    isPast = isPast,
                    isBacking = backing,
                    secProvider = effectiveSecProvider,
                    wordSynced = lyrics.wordSynced,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (backing) 14.dp else 0.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = fanShift
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            renderEffect = if (isActive) null else rowBlur
                        }
                        .alpha(alpha)
                        .clickable { onSeek((line.timeSec * 1000.0).toLong().coerceAtLeast(0L)) },
                )
            }
        }

        item(key = "lyrics_source") {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Lyrics from ${lyrics.source}" + if (lyrics.wordSynced) " • Word sweep sync" else " • Soft sweep sync",
                fontSize = 12.sp,
                color = WaveColors.InkFaint,
            )
            Spacer(Modifier.height(64.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ByTuneLyricRow(
    line: SyncedLyricLine,
    estimatedEndSec: Double,
    isActive: Boolean,
    isPast: Boolean,
    isBacking: Boolean,
    secProvider: () -> Double,
    wordSynced: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalAppSettings.current.reduceAnimation
    val wordGroups = remember(line, wordSynced) {
        if (wordSynced && line.words.isNotEmpty()) buildLyricWordGroups(line) else emptyList()
    }
    val density = LocalDensity.current
    val baseSizeSp = if (isBacking) 20.5f else if (isActive) 27.5f else 25f
    val lineHeightSp = if (isBacking) 27f else if (isActive) 36.5f else 31.5f

    if (wordGroups.isNotEmpty() && isActive && !reduceMotion) {
        val baseStyle = remember(baseSizeSp, lineHeightSp) {
            TextStyle(
                fontSize = baseSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontWeight = if (isBacking) FontWeight.Bold else FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = Color.White,
            )
        }
        val glowStyle = remember(baseStyle) { baseStyle.copy(shadow = HELD_WORD_GLOW) }

        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            wordGroups.forEach { group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    group.forEach { chunk ->
                        val textToDraw = if (chunk.trailingSpace) "${chunk.text} " else chunk.text
                        val dur = (chunk.endSec - chunk.startSec).coerceAtLeast(0.11)
                        val isHeld = dur >= HELD_WORD_SEC
                        val start = chunk.startSec
                        val end = chunk.endSec
                        val maxLiftPx = with(density) { (if (isHeld) 2.9.dp else 1.7.dp).toPx() }
                        val maxScaleBoost = if (isHeld) 0.078f else 0.036f

                        Box(
                            modifier = Modifier.graphicsLayer {
                                val sec = secProvider()
                                val p = ((sec - start) / dur).toFloat().coerceIn(0f, 1f)
                                val singing = sec in (start - 0.04)..(end + 0.30)
                                val arc = if (singing) sin(p * PI).toFloat().coerceIn(0f, 1f) else 0f
                                val s = 1f + arc * maxScaleBoost
                                scaleX = s
                                scaleY = s
                                translationY = -arc * maxLiftPx
                                transformOrigin = TransformOrigin(0.5f, 0.72f)
                            },
                        ) {
                            // Layer 1: Diffuse ambient halo expanded 18dp beyond word bounds (ZERO box clipping!)
                            val glowPadDp = 18.dp
                            val glowPadPx = with(density) { glowPadDp.roundToPx() }
                            val peakGlow = if (isHeld) 0.78f else 0.34f
                            val tailPad = if (isHeld) 0.32 else 0.16
                            Text(
                                text = textToDraw,
                                style = glowStyle,
                                modifier = Modifier
                                    .layout { measurable, constraints ->
                                        val expanded = constraints.copy(
                                            minWidth = 0,
                                            minHeight = 0,
                                            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + glowPadPx * 2 else constraints.maxWidth,
                                            maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + glowPadPx * 2 else constraints.maxHeight,
                                        )
                                        val placeable = measurable.measure(expanded)
                                        layout(0, 0) {
                                            placeable.place(-glowPadPx, -glowPadPx)
                                        }
                                    }
                                    .graphicsLayer {
                                        clip = false
                                        val sec = secProvider()
                                        val p = ((sec - start) / dur).toFloat().coerceIn(0f, 1f)
                                        val singing = sec in (start - 0.04)..(end + tailPad)
                                        alpha = if (singing) sin(p * PI).toFloat().coerceIn(0f, 1f) * peakGlow else 0f
                                    }
                                    .padding(glowPadDp),
                            )

                            // Layer 2: Unsung dimmed base
                            Text(
                                text = textToDraw,
                                style = baseStyle,
                                modifier = Modifier.alpha(UNSUNG_ALPHA),
                            )

                            // Layer 3: Soft-edged horizontal left-to-right sweep reveal across the letters!
                            Text(
                                text = textToDraw,
                                style = baseStyle,
                                modifier = Modifier
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        val sec = secProvider()
                                        val p = ((sec - start) / dur).toFloat().coerceIn(0f, 1f)
                                        if (p <= 0f) {
                                            drawRect(Color.Transparent, blendMode = BlendMode.DstIn)
                                        } else if (p < 1f) {
                                            val edge = 0.34f
                                            val head = (p * (1f + edge)).coerceIn(0f, 1f + edge)
                                            val solidEnd = ((head - edge) / (1f + edge)).coerceIn(0f, 1f)
                                            val fadeEnd = (head / (1f + edge)).coerceIn(solidEnd + 0.001f, 1f)
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    0f to Color.White,
                                                    solidEnd to Color.White,
                                                    fadeEnd to Color.Transparent,
                                                    1f to Color.Transparent,
                                                ),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    } else if (isActive && !reduceMotion) {
        // Line-synced active row ALSO gets the silky left-to-right soft-edge wipe!
        val lineDur = (estimatedEndSec - line.timeSec).coerceAtLeast(0.8)
        val lineStyle = remember(baseSizeSp, lineHeightSp, isBacking) {
            TextStyle(
                fontSize = baseSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontWeight = if (isBacking) FontWeight.Bold else FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = Color.White,
                shadow = SOFT_LINE_GLOW,
            )
        }
        Box(modifier = modifier) {
            Text(
                text = line.text,
                style = lineStyle.copy(shadow = null),
                modifier = Modifier.alpha(UNSUNG_ALPHA),
            )
            Text(
                text = line.text,
                style = lineStyle,
                modifier = Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val p = ((secProvider() - line.timeSec) / lineDur).toFloat().coerceIn(0f, 1f)
                        if (p <= 0f) {
                            drawRect(Color.Transparent, blendMode = BlendMode.DstIn)
                        } else if (p < 1f) {
                            val edge = 0.22f
                            val solidEnd = (p - edge * 0.5f).coerceIn(0f, 0.99f)
                            val fadeEnd = (p + edge * 0.5f).coerceIn(solidEnd + 0.005f, 1f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.White,
                                    solidEnd to Color.White,
                                    fadeEnd to Color.Transparent,
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            )
        }
    } else {
        val lineStyle = remember(baseSizeSp, lineHeightSp, isBacking) {
            TextStyle(
                fontSize = baseSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontWeight = if (isBacking) FontWeight.Bold else FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            )
        }
        Text(
            text = line.text,
            style = lineStyle,
            color = when {
                isActive -> WaveColors.InkHi
                isPast -> Color.White.copy(alpha = 0.62f)
                else -> Color.White
            },
            modifier = modifier,
        )
    }
}

@Composable
private fun InstrumentalDots(progressProvider: () -> Float) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        for (i in 0 until 3) {
            val threshold = (i + 1) / 3f
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .graphicsLayer {
                        val progress = progressProvider()
                        val lit = ((progress - i / 3f) / (1f / 3f)).coerceIn(0f, 1f)
                        val s = 0.76f + 0.28f * lit
                        scaleX = s
                        scaleY = s
                        alpha = 0.25f + 0.75f * if (progress >= threshold) 1f else lit
                    }
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}
