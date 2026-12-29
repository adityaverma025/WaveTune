package com.wavetune.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.data.model.RepeatMode
import com.wavetune.app.player.PlaybackUiState
import com.wavetune.app.ui.components.CanvasVideoOverlay
import com.wavetune.app.ui.components.CoverArtwork
import com.wavetune.app.ui.components.ExplicitBadge
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.MeshBackdrop
import com.wavetune.app.ui.components.SyncedLyricsView
import com.wavetune.app.ui.components.WaveSlider
import com.wavetune.app.ui.components.formatDurationMs
import com.wavetune.app.ui.theme.LocalAppSettings
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveMotion
import com.wavetune.app.ui.theme.WaveRadii
import kotlin.math.roundToInt

/**
 * Apple Music × Spotify Now Playing sheet (keeps WaveTune's signature glass & OKLab mesh):
 * - Top bar: down chevron · slim centered drag capsule · kebab menu
 * - Title + Artist + inline Heart circle
 * - Thin seek slider w/ elapsed & `-remaining`
 * - **Spotify 5-button transport row**: Shuffle · Prev · 72dp Play/Pause · Next · Repeat
 * - **Apple Music bottom glass utility dock**: AutoPlay ∞ · Lyrics pill · Queue
 */
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    isLiked: Boolean,
    autoplayEnabled: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenAlbum: ((String?) -> Unit)? = null,
    onOpenArtist: ((String, Boolean) -> Unit)? = null, // (idOrName, isId)
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val settings = LocalAppSettings.current
    var showLyrics by remember { mutableStateOf(false) }
    var showArtistPicker by remember { mutableStateOf(false) }
    val splitArtists = remember(track.artist) {
        track.artist
            .split(Regex("\\s*(?:,|&|;|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bx\\b)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("unknown artist", true) }
            .distinct()
    }
    var dragY by remember { mutableFloatStateOf(0f) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "npDrag",
    )
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val shownFraction = if (scrubbing) scrubFraction else progress
    val currentLyricText = remember(state.lyrics, state.positionMs, settings.lyricsOffsetSec) {
        val sec = state.positionMs / 1000.0 + settings.lyricsOffsetSec
        state.lyrics?.lines?.lastOrNull { it.timeSec <= sec + 0.12 }?.text
    }

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "artScale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDragY.roundToInt().coerceAtLeast(0)) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY > 220f) onDismiss()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, delta ->
                        if (delta > 0 || dragY > 0) dragY = (dragY + delta).coerceAtLeast(0f)
                    },
                )
            },
    ) {
        MeshBackdrop(artworkUrl = track.artwork)

        // Seamless full-bleed artwork dissolve using BlendMode.DstIn alpha mask
        if (!showLyrics && (settings.fullBleedArtwork || state.canvas != null) && (track.artwork.isNotBlank() || state.canvas != null)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black,
                                0.56f to Color.Black,
                                0.84f to Color.Black.copy(alpha = 0.32f),
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                if (track.artwork.isNotBlank()) {
                    AsyncImage(
                        model = ArtworkUrls.upgrade(track.artwork, 960),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (settings.animatedCanvas && state.canvas != null) {
                    CanvasVideoOverlay(
                        videoUrl = state.canvas.url,
                        isPlaying = state.isPlaying,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.32f),
                                0.28f to Color.Transparent,
                                1.0f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(RoundedCornerShape(WaveRadii.Pill))
                        .background(Color.White.copy(alpha = 0.34f)),
                )
                GlassIconButton(WaveIcons.ChevronDown, "Close", onDismiss, size = 38.dp, modifier = Modifier.align(Alignment.CenterStart))
                GlassIconButton(WaveIcons.More, "More", onOpenMore, size = 38.dp, modifier = Modifier.align(Alignment.CenterEnd))
            }

            // Center: Artwork OR Apple Music glowing lyrics
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(200)) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "npCenter",
            ) { lyricsOpen ->
                if (lyricsOpen) {
                    SyncedLyricsView(
                        lyrics = state.lyrics,
                        loading = state.lyricsLoading,
                        positionMs = state.positionMs,
                        isPlaying = state.isPlaying,
                        onSeek = onSeek,
                        trackKey = track.id,
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (!settings.fullBleedArtwork) {
                            CoverArtwork(
                                url = track.artwork,
                                modifier = Modifier
                                    .padding(horizontal = 28.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .graphicsLayer { scaleX = artScale; scaleY = artScale }
                                    .shadow(28.dp, RoundedCornerShape(WaveRadii.Hero)),
                                shape = RoundedCornerShape(WaveRadii.Hero),
                                targetPx = 960,
                            )
                        }
                    }
                }
            }

            // Bottom Apple Music × Spotify control deck
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                // Title + Artist + Heart
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = onOpenAlbum != null) { onOpenAlbum?.invoke(track.albumId) },
                        ) {
                            if (track.explicit) ExplicitBadge()
                            Text(track.title, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            track.artist,
                            fontSize = 15.sp,
                            color = WaveColors.InkFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = onOpenArtist != null && splitArtists.isNotEmpty()) {
                                    if (splitArtists.size > 1) {
                                        showArtistPicker = true
                                    } else if (!track.artistId.isNullOrBlank()) {
                                        onOpenArtist?.invoke(track.artistId, true)
                                    } else {
                                        onOpenArtist?.invoke(splitArtists.first(), false)
                                    }
                                },
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    GlassIconButton(
                        icon = if (isLiked) WaveIcons.HeartFilled else WaveIcons.Heart,
                        contentDescription = "Like",
                        onClick = onToggleLike,
                        active = isLiked,
                        size = 42.dp,
                    )
                }

                // Inline lyric strip preview
                if (!showLyrics) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            state.lyricsLoading -> "Lining up the lyrics…"
                            !currentLyricText.isNullOrBlank() -> currentLyricText
                            else -> state.streamInfo ?: ""
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showLyrics = true }
                            .padding(vertical = 3.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Seek bar
                WaveSlider(
                    value = shownFraction,
                    onValueChange = { scrubbing = true; scrubFraction = it },
                    onValueChangeFinished = {
                        if (state.durationMs > 0) onSeek((scrubFraction * state.durationMs).toLong())
                        scrubbing = false
                    },
                )
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val elapsedMs = (shownFraction * state.durationMs).toLong()
                    val remMs = (state.durationMs - elapsedMs).coerceAtLeast(0L)
                    Text(formatDurationMs(elapsedMs), fontSize = 12.sp, color = WaveColors.InkFaint)
                    Text("-${formatDurationMs(remMs)}", fontSize = 12.sp, color = WaveColors.InkFaint)
                }

                Spacer(Modifier.height(14.dp))

                // Spotify-inspired 5-button main transport row: Shuffle · Prev · Play/Pause · Next · Repeat
                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    if (playPressed) 0.90f else 1f,
                    spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                    label = "playScale",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onToggleShuffle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(WaveIcons.Shuffle, "Shuffle", tint = if (state.shuffle) Color.White else Color.White.copy(alpha = 0.48f), modifier = Modifier.size(21.dp))
                            if (state.shuffle) Box(Modifier.padding(top = 3.dp).size(4.dp).clip(CircleShape).background(Color.White))
                        }
                    }

                    Icon(
                        WaveIcons.SkipPrev, "Previous", tint = Color.White,
                        modifier = Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onPrev).padding(10.dp),
                    )

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer { scaleX = playScale; scaleY = playScale }
                            .shadow(18.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(interactionSource = playInteraction, indication = null, onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering && !state.isPlaying) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                        } else {
                            Icon(
                                if (state.isPlaying) WaveIcons.Pause else WaveIcons.Play,
                                if (state.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(32.dp).offset(x = if (state.isPlaying) 0.dp else 1.5.dp),
                            )
                        }
                    }

                    Icon(
                        WaveIcons.SkipNext, "Next", tint = Color.White,
                        modifier = Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onNext).padding(10.dp),
                    )

                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onCycleRepeat),
                        contentAlignment = Alignment.Center,
                    ) {
                        val active = state.repeat != RepeatMode.OFF
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (state.repeat == RepeatMode.ONE) WaveIcons.RepeatOne else WaveIcons.Repeat,
                                "Repeat",
                                tint = if (active) Color.White else Color.White.copy(alpha = 0.48f),
                                modifier = Modifier.size(21.dp),
                            )
                            if (active) Box(Modifier.padding(top = 3.dp).size(4.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Apple Music–inspired glassy bottom utility dock: AutoPlay · Lyrics pill · Queue
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(WaveIcons.Infinity, "AutoPlay", onToggleAutoplay, active = autoplayEnabled, size = 42.dp, iconSize = 20.dp)

                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(WaveRadii.Pill))
                            .background(if (showLyrics) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f))
                            .border(0.5.dp, Color.White.copy(alpha = if (showLyrics) 0.36f else 0.14f), RoundedCornerShape(WaveRadii.Pill))
                            .clickable { showLyrics = !showLyrics }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(WaveIcons.Lyrics, "Lyrics", tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Lyrics", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }

                    GlassIconButton(WaveIcons.Queue, "Queue", onOpenQueue, size = 42.dp, iconSize = 20.dp)
                }
            }
        }

        // Apple Music–style multi-artist picker when tapping an artist line with multiple credits
        if (showArtistPicker && splitArtists.size > 1) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showArtistPicker = false },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(Color(0xF51A1A1F))
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                        .clickable(enabled = false) {},
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Artists", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(bottom = 6.dp))
                    splitArtists.forEachIndexed { idx, artistName ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showArtistPicker = false
                                    if (idx == 0 && !track.artistId.isNullOrBlank()) {
                                        onOpenArtist?.invoke(track.artistId, true)
                                    } else {
                                        onOpenArtist?.invoke(artistName, false)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(artistName, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Icon(WaveIcons.ChevronRight, null, tint = WaveColors.InkFaint, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}
