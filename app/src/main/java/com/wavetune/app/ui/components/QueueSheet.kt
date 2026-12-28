package com.wavetune.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.Track
import com.wavetune.app.player.PlaybackUiState
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    state: PlaybackUiState,
    onDismiss: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onPlayTrack: (Track) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xF5141416),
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
        Column(modifier = Modifier.fillMaxWidth()) {
            state.currentTrack?.let { curr ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackRowArtwork(curr.artwork, size = 44.dp, radius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(curr.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(curr.artist, fontSize = 12.5.sp, color = WaveColors.InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PlayingBars(isPlaying = state.isPlaying, modifier = Modifier.padding(end = 6.dp))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Queue", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi)
                if (state.queue.size > 1) {
                    Text(
                        text = "Clear",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WaveColors.InkDim,
                        modifier = Modifier
                            .clip(RoundedCornerShape(WaveRadii.Pill))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(state.queue, key = { i, t -> "q_${i}_${t.id}" }) { index, track ->
                    val isCurrent = index == state.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) WaveColors.SelectedTint else Color.Transparent)
                            .clickable { onPlayIndex(index) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackRowArtwork(track.artwork, size = 44.dp, radius = 6.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (track.explicit) ExplicitBadge()
                                Text(
                                    text = track.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                    color = WaveColors.InkHi,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(track.artist, fontSize = 12.5.sp, color = WaveColors.InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!isCurrent) {
                            if (index > 0) {
                                Icon(
                                    WaveIcons.ArrowUp,
                                    "Move up",
                                    tint = WaveColors.InkDim,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable { onMove(index, index - 1) }
                                        .padding(6.dp),
                                )
                            }
                            if (index < state.queue.lastIndex) {
                                Icon(
                                    WaveIcons.ArrowDown,
                                    "Move down",
                                    tint = WaveColors.InkDim,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable { onMove(index, index + 1) }
                                        .padding(6.dp),
                                )
                            }
                            Icon(
                                WaveIcons.Close,
                                "Remove",
                                tint = WaveColors.InkFaint,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable { onRemove(track.id) }
                                    .padding(7.dp),
                            )
                        }
                    }
                }

                if (state.autoplayQueue.isNotEmpty()) {
                    item(key = "autoplay_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(WaveIcons.Infinity, null, tint = WaveColors.InkHi, modifier = Modifier.size(18.dp))
                            Column {
                                Text("AutoPlay", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = WaveColors.InkHi)
                                Text("Similar songs keep playing", fontSize = 12.sp, color = WaveColors.InkFaint)
                            }
                        }
                    }
                    itemsIndexed(state.autoplayQueue.take(12), key = { i, t -> "ap_${i}_${t.id}" }) { _, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(track) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackRowArtwork(track.artwork, size = 42.dp, radius = 6.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = WaveColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, fontSize = 12.sp, color = WaveColors.InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
