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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.model.UserPlaylist
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.TrackRowArtwork
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii

@Composable
fun LibraryScreen(
    liked: List<Track>,
    playlists: List<UserPlaylist>,
    recents: List<Track>,
    downloadCount: Int,
    updateAvailable: Boolean = false,
    onOpenLiked: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalMusic: () -> Unit,
    onOpenReplay: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenRooms: () -> Unit,
    onOpenLocalPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = WaveColors.Elevated,
            titleContentColor = WaveColors.InkHi,
            title = { Text("New playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) onCreatePlaylist(newName.trim())
                    newName = ""
                    showCreate = false
                }) {
                    Text("Create", color = WaveColors.Primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel", color = WaveColors.InkDim) }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(WaveColors.Base),
        contentPadding = PaddingValues(top = 12.dp, bottom = 180.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Your Library", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp, color = WaveColors.InkHi)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(WaveIcons.Plus, "New playlist", { showCreate = true }, size = 38.dp, iconSize = 19.dp)
                    Box {
                        GlassIconButton(WaveIcons.Settings, "Settings", onOpenSettings, size = 38.dp, iconSize = 19.dp)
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
        }

        // Liked songs pinned card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(WaveRadii.Card))
                    .background(WaveColors.Panel)
                    .clickable(onClick = onOpenLiked)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFFEC4899)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(WaveIcons.HeartFilled, null, tint = Color.White, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Liked Songs", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = WaveColors.InkHi)
                    Text("${liked.size} songs", fontSize = 13.sp, color = WaveColors.InkDim)
                }
                Icon(WaveIcons.ChevronRight, null, tint = WaveColors.InkFaint, modifier = Modifier.size(18.dp))
            }
        }

        // Phase 2 Quick Hub
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutTile(WaveIcons.ArrowDown, "Downloads", "$downloadCount saved", onOpenDownloads, Modifier.weight(1f))
                    ShortcutTile(WaveIcons.Library, "Local Music", "Device files", onOpenLocalMusic, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutTile(WaveIcons.Sparkles, "Replay", "Stats & card", onOpenReplay, Modifier.weight(1f))
                    ShortcutTile(WaveIcons.Infinity, "Rooms", "Listen together", onOpenRooms, Modifier.weight(1f))
                }
                ShortcutTile(WaveIcons.Plus, "Import Spotify / Apple Music playlist", "Paste link or song list", onOpenImport, Modifier.fillMaxWidth())
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                Text("PLAYLISTS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp))
            }
            items(playlists, key = { it.id }) { pl ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenLocalPlaylist(pl.id) }.padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackRowArtwork(pl.tracks.firstOrNull()?.artwork, size = 50.dp, radius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pl.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${pl.tracks.size} songs", fontSize = 12.5.sp, color = WaveColors.InkDim)
                    }
                    Icon(WaveIcons.Trash, "Delete", tint = WaveColors.InkFaint, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable { onDeletePlaylist(pl.id) }.padding(8.dp))
                }
            }
        }

        if (recents.isNotEmpty()) {
            item {
                Text("RECENTLY PLAYED", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp))
            }
            items(recents.take(15), key = { "rec_${it.id}" }) { track ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPlayTrack(track, recents) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackRowArtwork(track.artwork, size = 46.dp, radius = 7.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(WaveRadii.Card))
            .background(WaveColors.Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Column {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.5.sp, color = WaveColors.InkDim, maxLines = 1)
        }
    }
}
