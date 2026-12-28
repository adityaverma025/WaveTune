package com.wavetune.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.model.UserPlaylist
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(
    track: Track,
    isLiked: Boolean,
    isDownloaded: Boolean,
    playlists: List<UserPlaylist>,
    onDismiss: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onCreatePlaylistWithTrack: () -> Unit,
    onGoToArtist: (() -> Unit)?,
    onGoToAlbum: (() -> Unit)?,
    onSetSleepTimer: (Int?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPlaylists by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xF7141416),
        contentColor = WaveColors.InkHi,
        shape = RoundedCornerShape(topStart = WaveRadii.Modal, topEnd = WaveRadii.Modal),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 38.dp, height = 5.dp)
                    .clip(RoundedCornerShape(WaveRadii.Pill))
                    .background(Color.White.copy(alpha = 0.30f)),
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackRowArtwork(track.artwork, size = 56.dp, radius = 10.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, fontSize = 13.sp, color = WaveColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(color = WaveColors.Hairline, modifier = Modifier.padding(vertical = 6.dp))

            if (!showPlaylists) {
                ActionRow(if (isLiked) WaveIcons.HeartFilled else WaveIcons.Heart, if (isLiked) "Remove from Liked Songs" else "Like song") {
                    onToggleLike(); onDismiss()
                }
                if (!track.isLocal) {
                    ActionRow(if (isDownloaded) WaveIcons.Check else WaveIcons.ArrowDown, if (isDownloaded) "Saved offline" else "Download offline") {
                        if (!isDownloaded) onDownload()
                        onDismiss()
                    }
                }
                ActionRow(WaveIcons.PlayNext, "Play next") { onPlayNext(); onDismiss() }
                ActionRow(WaveIcons.Queue, "Add to queue") { onAddToQueue(); onDismiss() }
                ActionRow(WaveIcons.Plus, "Add to playlist") { showPlaylists = true }
                onGoToArtist?.let { ActionRow(WaveIcons.Sparkles, "Go to artist") { it(); onDismiss() } }
                onGoToAlbum?.let { ActionRow(WaveIcons.Library, "Go to album") { it(); onDismiss() } }
                ActionRow(WaveIcons.Timer, "Sleep timer: 30 minutes") { onSetSleepTimer(30); onDismiss() }
            } else {
                Text("Add to playlist", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = WaveColors.InkHi, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                ActionRow(WaveIcons.Plus, "New playlist") { onCreatePlaylistWithTrack(); onDismiss() }
                playlists.forEach { pl -> ActionRow(WaveIcons.Library, pl.name) { onAddToPlaylist(pl.id); onDismiss() } }
            }
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(50.dp).clickable(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = WaveColors.Ink, modifier = Modifier.size(21.dp))
        Text(label, fontSize = 14.5.sp, color = WaveColors.InkHi)
    }
}
