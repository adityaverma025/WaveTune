package com.wavetune.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wavetune.app.data.model.AlbumPageData
import com.wavetune.app.data.model.ArtistPageData
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.data.model.PlaylistPageData
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.YtmClient
import com.wavetune.app.ui.components.CoverArtwork
import com.wavetune.app.ui.components.ExplicitBadge
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.PlayFab
import com.wavetune.app.ui.components.TrackRowArtwork
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii
import com.wavetune.app.ui.theme.rememberArtworkPalette

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    tracks: List<Track>,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkPalette(ArtworkUrls.upgrade(artworkUrl, 256))
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WaveColors.Base),
    ) {
        // Artwork-derived hero wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.wash.copy(alpha = 0.62f), palette.background.copy(alpha = 0.45f), WaveColors.Base),
                    ),
                ),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 180.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        GlassIconButton(WaveIcons.Back, "Back", onBack, size = 38.dp)
                    }
                    Spacer(Modifier.height(6.dp))
                    CoverArtwork(
                        url = artworkUrl,
                        modifier = Modifier.size(210.dp),
                        shape = RoundedCornerShape(WaveRadii.Hero),
                        targetPx = 640,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = WaveColors.InkHi,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(subtitle, fontSize = 13.5.sp, color = WaveColors.InkFaint, maxLines = 1)
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = WaveIcons.Shuffle,
                            contentDescription = "Shuffle",
                            onClick = { if (tracks.isNotEmpty()) onShufflePlay(tracks) },
                            size = 46.dp,
                            iconSize = 20.dp,
                        )
                        PlayFab(
                            isPlaying = false,
                            onClick = { if (tracks.isNotEmpty()) onPlayTrack(tracks.first(), tracks) },
                            size = 56.dp,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            itemsIndexed(tracks, key = { i, t -> "${i}_${t.id}" }) { _, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTrack(track, tracks) }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackRowArtwork(track.artwork.ifBlank { artworkUrl.orEmpty() }, size = 48.dp, radius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (track.explicit) ExplicitBadge()
                            Text(track.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(track.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(
                        WaveIcons.More,
                        "More",
                        tint = WaveColors.InkDim,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { onTrackMore(track) }
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumScreen(
    albumId: String,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    var album by remember(albumId) { mutableStateOf<AlbumPageData?>(null) }
    LaunchedEffect(albumId) { album = runCatching { YtmClient.getAlbum(albumId) }.getOrNull() }
    CollectionDetailScreen(
        title = album?.title ?: "Album",
        subtitle = listOfNotNull(album?.artist, album?.year).joinToString(" • "),
        artworkUrl = album?.artwork,
        tracks = album?.tracks.orEmpty(),
        onBack = onBack,
        onPlayTrack = onPlayTrack,
        onShufflePlay = onShufflePlay,
        onTrackMore = onTrackMore,
    )
}

@Composable
fun RemotePlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    var playlist by remember(playlistId) { mutableStateOf<PlaylistPageData?>(null) }
    LaunchedEffect(playlistId) { playlist = runCatching { YtmClient.getPlaylist(playlistId) }.getOrNull() }
    CollectionDetailScreen(
        title = playlist?.title ?: "Playlist",
        subtitle = playlist?.author.orEmpty(),
        artworkUrl = playlist?.artwork,
        tracks = playlist?.tracks.orEmpty(),
        onBack = onBack,
        onPlayTrack = onPlayTrack,
        onShufflePlay = onShufflePlay,
        onTrackMore = onTrackMore,
    )
}

@Composable
fun ArtistScreen(
    artistId: String,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    var artist by remember(artistId) { mutableStateOf<ArtistPageData?>(null) }
    LaunchedEffect(artistId) { artist = runCatching { YtmClient.getArtist(artistId) }.getOrNull() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(WaveColors.Base),
        contentPadding = PaddingValues(bottom = 180.dp),
    ) {
        item {
            Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                val art = artist?.artwork.orEmpty()
                if (art.isNotBlank()) {
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.25f),
                                0.65f to Color.Black.copy(alpha = 0.6f),
                                1f to WaveColors.Base,
                            ),
                        ),
                )
                Box(modifier = Modifier.statusBarsPadding().padding(20.dp)) {
                    GlassIconButton(WaveIcons.Back, "Back", onBack, size = 38.dp)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Text(
                        text = artist?.name ?: "Artist",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1.0).sp,
                        color = WaveColors.InkHi,
                    )
                    artist?.subscribers?.let {
                        Text(it, fontSize = 13.sp, color = WaveColors.InkFaint)
                    }
                }
            }
        }

        val songs = artist?.topSongs.orEmpty()
        if (songs.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Top songs", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi)
                    PlayFab(isPlaying = false, onClick = { onPlayTrack(songs.first(), songs) }, size = 44.dp)
                }
            }
            itemsIndexed(songs.take(20), key = { i, t -> "as_${i}_${t.id}" }) { _, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTrack(track, songs) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackRowArtwork(track.artwork, size = 48.dp, radius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                    }
                    Icon(
                        WaveIcons.More,
                        "More",
                        tint = WaveColors.InkDim,
                        modifier = Modifier.size(34.dp).clip(CircleShape).clickable { onTrackMore(track) }.padding(8.dp),
                    )
                }
            }
        }

        val releases = artist?.albums.orEmpty() + artist?.singles.orEmpty()
        if (releases.isNotEmpty()) {
            item {
                Text(
                    "Releases",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WaveColors.InkHi,
                    modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 12.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(releases) { alb ->
                        Column(
                            modifier = Modifier.width(146.dp).clickable { onOpenAlbum(alb.id) },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CoverArtwork(alb.artwork, modifier = Modifier.size(146.dp), targetPx = 420)
                            Text(alb.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(alb.subtitle, fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 1)
                        }
                    }
                }
            }
        }

        artist?.description?.takeIf { it.isNotBlank() }?.let { bio ->
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 26.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("About", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi)
                    Text(bio, fontSize = 13.5.sp, lineHeight = 20.sp, color = WaveColors.Ink.copy(alpha = 0.78f))
                }
            }
        }
    }
}
