package com.wavetune.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wavetune.app.data.model.DownloadItem
import com.wavetune.app.data.model.DownloadStatus
import com.wavetune.app.data.model.ImportedSong
import com.wavetune.app.data.model.ReplayPeriod
import com.wavetune.app.data.model.ReplaySummary
import com.wavetune.app.data.model.RoomState
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.PlaylistImporter
import com.wavetune.app.data.store.LocalMusicRepository
import com.wavetune.app.ui.components.FilterPill
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.ReplayCardGenerator
import com.wavetune.app.ui.components.TrackRowArtwork
import com.wavetune.app.ui.components.WaveSwitch
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    onBack: () -> Unit,
    onPlayOffline: (Track, List<Track>) -> Unit,
    onCancelOrRemove: (String) -> Unit,
    onRetry: (Track) -> Unit,
) {
    val playableTracks = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.DONE && it.filePath != null }
            .map { it.track.copy(localUri = "file://${it.filePath}") }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(WaveColors.Base),
        contentPadding = PaddingValues(top = 12.dp, bottom = 180.dp),
    ) {
        item {
            ScreenTopBar("Downloads", onBack)
        }
        if (downloads.isEmpty()) {
            item {
                EmptyHint("No offline downloads yet", "Tap ••• on any song and choose Download to save it offline.")
            }
        } else {
            items(downloads, key = { it.track.id }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = item.status == DownloadStatus.DONE && item.filePath != null) {
                            val offlineTrack = item.track.copy(localUri = "file://${item.filePath}")
                            onPlayOffline(offlineTrack, playableTracks)
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TrackRowArtwork(item.track.artwork, size = 50.dp, radius = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.track.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = when (item.status) {
                                DownloadStatus.QUEUED -> "Queued…"
                                DownloadStatus.DOWNLOADING -> "Downloading ${(item.progress * 100).toInt()}%"
                                DownloadStatus.DONE -> "${item.track.artist} • ${(item.bytesDone / 1024L / 1024f).let { String.format("%.1f MB", it) }}"
                                DownloadStatus.FAILED -> "Failed: ${item.error ?: "error"} • tap retry"
                            }
                            Text(sub, fontSize = 12.sp, color = if (item.status == DownloadStatus.FAILED) WaveColors.ReplayRed else WaveColors.InkDim, maxLines = 1)
                        }
                        if (item.status == DownloadStatus.FAILED) {
                            Text(
                                "Retry",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(WaveColors.Elevated)
                                    .clickable { onRetry(item.track) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Icon(
                            if (item.status == DownloadStatus.DONE) WaveIcons.Trash else WaveIcons.Close,
                            "Remove",
                            tint = WaveColors.InkDim,
                            modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onCancelOrRemove(item.track.id) }.padding(7.dp),
                        )
                    }
                    if (item.status == DownloadStatus.DOWNLOADING) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { item.progress.coerceIn(0f, 1f) },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalMusicScreen(
    filterNonMusic: Boolean,
    onToggleFilter: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
) {
    val context = LocalContext.current
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED)
    }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }

    LaunchedEffect(granted, filterNonMusic) {
        if (!granted) return@LaunchedEffect
        scanning = true
        tracks = LocalMusicRepository.scan(context, filterNonMusic)
        scanning = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(WaveColors.Base),
        contentPadding = PaddingValues(top = 12.dp, bottom = 180.dp),
    ) {
        item { ScreenTopBar("Local Music", onBack) }

        if (!granted) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Access your device audio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = WaveColors.InkHi)
                    Text("Play MP3, M4A, FLAC, WAV, OGG and Opus files alongside streaming.", fontSize = 13.sp, color = WaveColors.InkDim)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(WaveRadii.Pill))
                            .background(WaveColors.Primary)
                            .clickable { launcher.launch(perm) }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        Text("Allow audio access", color = WaveColors.OnPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(WaveRadii.Card))
                        .background(WaveColors.Panel)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Hide voice notes & short clips", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                        Text("${tracks.size} songs indexed", fontSize = 12.sp, color = WaveColors.InkDim)
                    }
                    WaveSwitch(checked = filterNonMusic, onCheckedChange = onToggleFilter)
                }
            }
            if (scanning) {
                item { Text("Scanning library…", color = WaveColors.InkFaint, modifier = Modifier.padding(24.dp)) }
            } else if (tracks.isEmpty()) {
                item { EmptyHint("No local songs found", "Add audio files to your phone's Music folder.") }
            } else {
                items(tracks, key = { it.id }) { t ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPlayTrack(t, tracks) }.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackRowArtwork(t.artwork, size = 48.dp, radius = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReplayScreen(
    computeReplay: (ReplayPeriod) -> ReplaySummary,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var period by remember { mutableStateOf(ReplayPeriod.MONTH) }
    val summary = remember(period) { computeReplay(period) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(WaveColors.Base),
        contentPadding = PaddingValues(top = 12.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { ScreenTopBar("Replay", onBack) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReplayPeriod.entries.forEach { p ->
                    FilterPill(label = p.label, selected = period == p, onClick = { period = p })
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(WaveRadii.Hero))
                    .background(Brush.linearGradient(listOf(Color(0xFF1F1638), WaveColors.Panel)))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatCell("Minutes", "${summary.totalMinutes}")
                    StatCell("Plays", "${summary.totalPlays}")
                    StatCell("Streak", "${summary.streakDays}d")
                    StatCell("Peak", "${summary.peakHour}:00")
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(WaveRadii.Pill))
                        .background(WaveColors.Primary)
                        .clickable { ReplayCardGenerator.shareCard(context, summary) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Share 1080×1920 story card", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = WaveColors.OnPrimary)
                }
            }
        }
        // Hour of day histogram
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LISTENING BY HOUR", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim)
                val maxVal = (summary.hourHistogram.maxOrNull() ?: 1).coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    summary.hourHistogram.forEachIndexed { hr, v ->
                        val frac = (v.toFloat() / maxVal).coerceIn(0.06f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(frac)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (hr == summary.peakHour) WaveColors.Primary else Color.White.copy(alpha = 0.28f)),
                        )
                    }
                }
            }
        }

        if (summary.topSongs.isEmpty()) {
            item { EmptyHint("Start listening to build your Replay", "Songs played for at least 30 seconds are counted automatically.") }
        } else {
            item {
                Text("TOP SONGS", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim, modifier = Modifier.padding(horizontal = 20.dp))
            }
            items(summary.topSongs) { s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TrackRowArtwork(s.artwork, size = 46.dp, radius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.subtitle} • ${s.plays} plays (${s.minutes}m)", fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistImportScreen(
    onCreatePlaylist: (String, List<Track>) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var unmatched by remember { mutableStateOf<List<ImportedSong>>(emptyList()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(WaveColors.Base),
        contentPadding = PaddingValues(top = 12.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenTopBar("Import Playlist", onBack) }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Paste a public Spotify or Apple Music playlist link, or a list of songs one per line as \"Artist - Title\". No login needed.",
                    fontSize = 13.5.sp,
                    color = WaveColors.InkDim,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("https://open.spotify.com/playlist/…", color = WaveColors.InkFaint) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = WaveColors.Hairline,
                    ),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(WaveRadii.Pill))
                        .background(if (busy) WaveColors.Elevated else WaveColors.Primary)
                        .clickable(enabled = !busy && input.isNotBlank()) {
                            scope.launch {
                                busy = true
                                unmatched = emptyList()
                                status = "Reading playlist…"
                                val preview = PlaylistImporter.parseInput(input)
                                if (preview == null || preview.songs.isEmpty()) {
                                    status = "Couldn't read that link or list. Make sure the playlist is public."
                                    busy = false
                                    return@launch
                                }
                                status = "Found ${preview.songs.size} tracks (${preview.sourceLabel}). Matching on YouTube Music…"
                                val (matched, missing) = PlaylistImporter.matchOnYouTubeMusic(preview.songs) { done, total ->
                                    status = "Matching $done / $total…"
                                }
                                if (matched.isNotEmpty()) {
                                    onCreatePlaylist(preview.name, matched)
                                    status = "Imported \"${preview.name}\" with ${matched.size} songs!"
                                } else {
                                    status = "No matching tracks found on YouTube Music."
                                }
                                unmatched = missing
                                busy = false
                            }
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (busy) "Importing…" else "Import to Library", fontWeight = FontWeight.Bold, color = if (busy) WaveColors.InkDim else WaveColors.OnPrimary)
                }
                status?.let { Text(it, fontSize = 13.sp, color = WaveColors.Ink) }
            }
        }
        if (unmatched.isNotEmpty()) {
            item {
                Text("NOT ON YOUTUBE MUSIC (${unmatched.size})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp, color = WaveColors.InkDim, modifier = Modifier.padding(horizontal = 20.dp))
            }
            items(unmatched) { m ->
                Text("${m.artist} — ${m.title}", fontSize = 13.sp, color = WaveColors.InkFaint, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
fun RoomsScreen(
    room: RoomState?,
    modeLabel: String?,
    hostAddress: String?,
    isHost: Boolean,
    status: String?,
    currentTrack: Track?,
    onCreate: (Boolean) -> Unit,
    onJoin: (String) -> Unit,
    onToggleHostOnly: (Boolean) -> Unit,
    onLeave: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaveColors.Base),
    ) {
        // Pinned ByTune-style Room header with subtle hairline divider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WaveColors.Base)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                GlassIconButton(WaveIcons.Back, "Back", onBack, size = 36.dp)
            }
            Text(
                text = "Room",
                fontSize = if (onBack != null) 22.sp else 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = WaveColors.InkHi,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 186.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (room == null) {
                item(key = "room_empty") {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        // Rounded square people icon tile (exact match to ByTune Room panel)
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1F1F23))
                                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                WaveIcons.Room,
                                contentDescription = null,
                                tint = WaveColors.InkHi,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Listen together",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp,
                                color = WaveColors.InkHi,
                            )
                            Text(
                                text = "Everyone in a room hears the same song at the same moment, and anyone can pick what plays next.",
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp,
                                color = WaveColors.InkDim,
                            )
                        }

                        // Primary full-width bright white pill button
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(WaveRadii.Pill))
                                .background(Color.White)
                                .clickable { onCreate(false) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Start a room",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0A0A0D),
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        // OR JOIN ONE row (rounded dark input + Join pill beside it)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "OR JOIN ONE",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                                color = WaveColors.InkDim,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.foundation.text.BasicTextField(
                                    value = code,
                                    onValueChange = { code = it.trim().take(21) },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.6.sp,
                                    ),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                                    decorationBox = { inner ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFF151518))
                                                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                                .padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (code.isEmpty()) {
                                                Text(
                                                    text = "Room code",
                                                    fontSize = 14.5.sp,
                                                    color = WaveColors.InkFaint,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                val canJoin = code.trim().length >= 4
                                Box(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(WaveRadii.Pill))
                                        .background(if (canJoin) Color.White else Color(0xFF1D1D21))
                                        .border(0.75.dp, Color.White.copy(alpha = if (canJoin) 0f else 0.12f), RoundedCornerShape(WaveRadii.Pill))
                                        .clickable(enabled = canJoin) { onJoin(code) }
                                        .padding(horizontal = 24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Join",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (canJoin) Color(0xFF0A0A0D) else WaveColors.InkDim,
                                    )
                                }
                            }
                        }

                        if (!status.isNullOrBlank()) {
                            Text(
                                text = status,
                                fontSize = 12.5.sp,
                                color = Color(0xFFFFB4B4),
                            )
                        }

                        // Helper footnote adapted from ByTune
                        Text(
                            text = "What you're playing is set aside while you're in a room and comes back when you leave. Local files on this phone can't play in a room.\n\nFree on the same Wi-Fi or hotspot with zero setup. For internet rooms, add a free Supabase URL & anon key in Settings.",
                            fontSize = 12.5.sp,
                            lineHeight = 18.5.sp,
                            color = WaveColors.InkFaint,
                        )
                    }
                }
            } else {
                // Active Room View
                item(key = "room_active") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF151519))
                            .border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = (modeLabel ?: "LIVE ROOM").uppercase(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = WaveColors.InkDim,
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399)),
                            )
                        }

                        Text(
                            text = room.code,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp,
                            color = WaveColors.InkHi,
                        )

                        hostAddress?.let { addr ->
                            Text(
                                text = "Local address: $addr",
                                fontSize = 12.sp,
                                color = WaveColors.InkFaint,
                            )
                        }

                        Text(
                            text = "${room.members.size} listening • ${if (room.hostOnly) "Host controls" else "Everyone can pick next"}",
                            fontSize = 13.5.sp,
                            color = WaveColors.InkDim,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(Color.White)
                                    .clickable {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(room.code))
                                        copied = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(if (copied) WaveIcons.Check else WaveIcons.Copy, null, tint = Color.Black, modifier = Modifier.size(15.dp))
                                Text(if (copied) "Copied" else "Copy code", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .clickable {
                                        val shareText = buildString {
                                            append("Join my WaveTune room! Code: ${room.code}")
                                            hostAddress?.let { append("\n(Same Wi-Fi/hotspot IP: $it)") }
                                        }
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(android.content.Intent.createChooser(intent, "Invite to Room"))
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(WaveIcons.Share, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text("Invite", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }

                        status?.let {
                            Text(it, fontSize = 12.sp, color = WaveColors.InkFaint)
                        }
                    }
                }

                if (isHost) {
                    item(key = "room_host_only") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(WaveColors.Panel)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Only host controls playback", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                                Text("Guests can still listen in sync", fontSize = 12.sp, color = WaveColors.InkFaint)
                            }
                            WaveSwitch(checked = room.hostOnly, onCheckedChange = onToggleHostOnly)
                        }
                    }
                }

                item(key = "room_members") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "IN THIS ROOM (${room.members.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = WaveColors.InkDim,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            room.members.forEach { m ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(WaveRadii.Pill))
                                        .background(Color(0xFF1C1C21))
                                        .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(WaveRadii.Pill))
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(m.displayName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                                    if (m.isHost) {
                                        Text("HOST", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF34D399))
                                    }
                                }
                            }
                        }
                    }
                }

                if (currentTrack != null) {
                    item(key = "room_np") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(WaveColors.Panel)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackRowArtwork(currentTrack.artwork, size = 50.dp, radius = 9.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Synced now playing", fontSize = 11.sp, color = WaveColors.InkDim)
                                Text(currentTrack.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(currentTrack.artist, fontSize = 12.sp, color = WaveColors.InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                item(key = "room_leave") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(WaveRadii.Pill))
                            .background(Color(0x28FA2D48))
                            .clickable(onClick = onLeave),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Leave room", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = WaveColors.ReplayRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassIconButton(WaveIcons.Back, "Back", onBack, size = 38.dp)
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp, color = WaveColors.InkHi)
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text(label, fontSize = 11.5.sp, color = WaveColors.InkFaint)
    }
}

@Composable
private fun EmptyHint(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
        Text(subtitle, fontSize = 13.sp, color = WaveColors.InkDim)
    }
}
