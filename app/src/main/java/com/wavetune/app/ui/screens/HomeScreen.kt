package com.wavetune.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.data.model.HomeItem
import com.wavetune.app.data.model.HomeShelf
import com.wavetune.app.data.model.ListenEntry
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.YtmClient
import com.wavetune.app.data.store.MixCardData
import com.wavetune.app.data.store.RecSection
import com.wavetune.app.data.store.RecSectionLayout
import com.wavetune.app.data.store.RecommendationEngine
import com.wavetune.app.ui.components.AmbientWash
import com.wavetune.app.ui.components.CoverArtwork
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.PlayingBars
import com.wavetune.app.ui.components.shimmer
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii
import java.util.Calendar

/**
 * Spotify × ByTune Home feed:
 * - Pinned header + status-bar scrim (greeting NEVER scrolls behind clock/battery icons!)
 * - Driven by `RecommendationEngine` (Jump back in, Heavy rotation, Made for you 2×2 Mixes,
 *   "More like <Top Artist>" eyebrow rows, and regional YT Music discovery shelves)
 * - Subtle spring press-scale bounce on every card & tile
 */
@Composable
fun HomeScreen(
    recents: List<Track>,
    liked: List<Track>,
    history: List<ListenEntry>,
    currentTrack: Track?,
    isPlaying: Boolean,
    updateAvailable: Boolean = false,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReplay: () -> Unit,
    onSearchMood: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var ytShelves by remember { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var activeFilter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        val loaded = runCatching { YtmClient.getHomeShelves() }.getOrNull()
        if (!loaded.isNullOrEmpty()) ytShelves = loaded
        loading = false
    }

    val sections = remember(recents, liked, history, ytShelves) {
        RecommendationEngine.buildHomeSections(recents, liked, history, ytShelves)
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night"
        }
    }

    val quickChips = remember { listOf("All", "Focus", "Workout", "Chill", "Party", "Feel good") }
    val ambientUrl = currentTrack?.artwork?.takeIf { it.isNotBlank() }
        ?: recents.firstOrNull()?.artwork
        ?: ytShelves.firstOrNull()?.items?.firstOrNull()?.artworkUrl()

    Box(modifier = modifier.fillMaxSize()) {
        AmbientWash(artworkUrl = ambientUrl)

        Column(modifier = Modifier.fillMaxSize()) {
            // PINNED HEADER — keeps greeting & chips cleanly BELOW status bar at ALL scroll positions!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.94f),
                            0.80f to Color.Black.copy(alpha = 0.86f),
                            1.0f to Color.Transparent,
                        ),
                    )
                    .statusBarsPadding()
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = greeting,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        color = WaveColors.InkHi,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(
                            icon = WaveIcons.Sparkles,
                            contentDescription = "Replay",
                            onClick = onOpenReplay,
                            size = 36.dp,
                            iconSize = 18.dp,
                        )
                        Box {
                            GlassIconButton(
                                icon = WaveIcons.Settings,
                                contentDescription = "Settings",
                                onClick = onOpenSettings,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                            if (updateAvailable) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF3B30)),
                                )
                            }
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(quickChips) { label ->
                        val selected = activeFilter == label
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(WaveRadii.Pill))
                                .background(if (selected) WaveColors.Primary else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    if (label == "All") {
                                        activeFilter = "All"
                                    } else {
                                        onSearchMood(label)
                                    }
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) WaveColors.OnPrimary else WaveColors.Ink,
                            )
                        }
                    }
                }
            }

            // Scrollable feed underneath the pinned header
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 186.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                items(sections, key = { it.id }) { section ->
                    when (section.layout) {
                        RecSectionLayout.TILES -> {
                            SpotifyQuickGrid(
                                tracks = section.tracks,
                                currentTrackId = currentTrack?.id,
                                isPlaying = isPlaying,
                                onPlay = { t -> onPlayTrack(t, section.tracks) },
                            )
                        }
                        RecSectionLayout.MIXES -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = section.title,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.4).sp,
                                    color = WaveColors.InkHi,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(section.mixes, key = { it.id }) { mix ->
                                        MixCollageCard(
                                            mix = mix,
                                            onClick = {
                                                if (mix.tracks.isNotEmpty()) onPlayTrack(mix.tracks.first(), mix.tracks)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        RecSectionLayout.ROW -> {
                            TrackRecRow(
                                section = section,
                                onPlayTrack = { t -> onPlayTrack(t, section.tracks) },
                            )
                        }
                        RecSectionLayout.YT_SHELF -> {
                            section.ytShelf?.let { shelf ->
                                HomeShelfRow(
                                    shelf = shelf,
                                    onPlayTrack = { t ->
                                        val list = shelf.items.filterIsInstance<HomeItem.TrackItem>().map { it.track }
                                        onPlayTrack(t, list.ifEmpty { listOf(t) })
                                    },
                                    onOpenAlbum = onOpenAlbum,
                                    onOpenArtist = onOpenArtist,
                                    onOpenPlaylist = onOpenPlaylist,
                                )
                            }
                        }
                        RecSectionLayout.CIRCLES -> Unit
                    }
                }

                if (loading && ytShelves.isEmpty()) {
                    items(2) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(width = 160.dp, height = 22.dp).clip(RoundedCornerShape(6.dp)).shimmer())
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(2) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(WaveRadii.Card)).shimmer())
                                        Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).shimmer())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyQuickGrid(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlay: (Track) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tracks.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { track ->
                    val isCurrent = track.id == currentTrackId
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        if (pressed) 0.96f else 1f,
                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "tileScale",
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isCurrent) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.065f))
                            .clickable(interactionSource = interaction, indication = null) { onPlay(track) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArtwork(
                            url = track.artwork,
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp),
                            targetPx = 192,
                            showBorder = false,
                        )
                        Text(
                            text = track.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WaveColors.InkHi,
                            maxLines = 2,
                            lineHeight = 15.sp,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 9.dp),
                        )
                        if (isCurrent) {
                            PlayingBars(
                                isPlaying = isPlaying,
                                color = Color.White,
                                modifier = Modifier.padding(end = 10.dp).size(13.dp),
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** ByTune signature 2×2 cover-collage Mix card with dark caption band. */
@Composable
private fun MixCollageCard(
    mix: MixCardData,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "mixScale",
    )

    Column(
        modifier = Modifier
            .width(158.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(158.dp)
                .shadow(10.dp, RoundedCornerShape(WaveRadii.Card))
                .clip(RoundedCornerShape(WaveRadii.Card))
                .background(WaveColors.Panel)
                .border(0.5.dp, WaveColors.ArtworkHairline, RoundedCornerShape(WaveRadii.Card)),
        ) {
            if (mix.thumbs.size >= 4) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f)) {
                        AsyncImage(ArtworkUrls.upgrade(mix.thumbs[0], 256), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                        AsyncImage(ArtworkUrls.upgrade(mix.thumbs[1], 256), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                    }
                    Row(Modifier.weight(1f)) {
                        AsyncImage(ArtworkUrls.upgrade(mix.thumbs[2], 256), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                        AsyncImage(ArtworkUrls.upgrade(mix.thumbs[3], 256), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
                    }
                }
            } else {
                CoverArtwork(mix.thumbs.firstOrNull(), modifier = Modifier.fillMaxSize(), targetPx = 420, showBorder = false)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                Text(mix.title, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        Text(mix.caption, fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 2, lineHeight = 15.sp, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrackRecRow(
    section: RecSection,
    onPlayTrack: (Track) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (section.eyebrowLabel != null) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoverArtwork(section.eyebrowThumb, modifier = Modifier.size(44.dp), shape = CircleShape, targetPx = 128)
                Column {
                    Text(section.eyebrowLabel, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim)
                    Text(section.eyebrowArtist ?: section.title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, color = WaveColors.InkHi)
                }
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(section.title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, color = WaveColors.InkHi)
                section.subtitle?.let { Text(it, fontSize = 12.5.sp, color = WaveColors.InkDim) }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(section.tracks, key = { "${section.id}_${it.id}" }) { track ->
                HomeCard(
                    artwork = track.artwork,
                    title = track.title,
                    subtitle = track.artist,
                    isArtist = false,
                    onClick = { onPlayTrack(track) },
                )
            }
        }
    }
}

@Composable
private fun HomeShelfRow(
    shelf: HomeShelf,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = shelf.title,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.4).sp,
            color = WaveColors.InkHi,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shelf.items) { item ->
                HomeCard(
                    artwork = item.artworkUrl(),
                    title = item.displayTitle(),
                    subtitle = item.displaySubtitle(),
                    isArtist = item is HomeItem.ArtistItem,
                    onClick = {
                        when (item) {
                            is HomeItem.TrackItem -> onPlayTrack(item.track)
                            is HomeItem.AlbumItem -> onOpenAlbum(item.album.id)
                            is HomeItem.ArtistItem -> onOpenArtist(item.artist.id)
                            is HomeItem.PlaylistItem -> onOpenPlaylist(item.playlist.id)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeCard(
    artwork: String,
    title: String,
    subtitle: String,
    isArtist: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "cardScale",
    )

    Column(
        modifier = Modifier
            .width(152.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        CoverArtwork(
            url = artwork,
            modifier = Modifier.size(152.dp),
            shape = if (isArtist) CircleShape else RoundedCornerShape(WaveRadii.Card),
            targetPx = 420,
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun HomeItem.artworkUrl(): String = when (this) {
    is HomeItem.TrackItem -> track.artwork
    is HomeItem.AlbumItem -> album.artwork
    is HomeItem.ArtistItem -> artist.artwork
    is HomeItem.PlaylistItem -> playlist.artwork
}

private fun HomeItem.displayTitle(): String = when (this) {
    is HomeItem.TrackItem -> track.title
    is HomeItem.AlbumItem -> album.title
    is HomeItem.ArtistItem -> artist.name
    is HomeItem.PlaylistItem -> playlist.title
}

private fun HomeItem.displaySubtitle(): String = when (this) {
    is HomeItem.TrackItem -> track.artist
    is HomeItem.AlbumItem -> album.subtitle.ifBlank { album.artist }
    is HomeItem.ArtistItem -> artist.subtitle.ifBlank { "Artist" }
    is HomeItem.PlaylistItem -> playlist.subtitle.ifBlank { playlist.author }
}
