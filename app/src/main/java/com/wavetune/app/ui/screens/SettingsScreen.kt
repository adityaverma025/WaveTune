package com.wavetune.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.BuildConfig
import com.wavetune.app.data.model.AppSettings
import com.wavetune.app.data.model.EqConstants
import com.wavetune.app.data.model.LoudnessLevel
import com.wavetune.app.data.model.StreamQuality
import com.wavetune.app.data.network.AppUpdater
import kotlinx.coroutines.launch
import com.wavetune.app.ui.components.FilterPill
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.SegmentedControl
import com.wavetune.app.ui.components.WaveSlider
import com.wavetune.app.ui.components.WaveSwitch
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    eqStatus: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onExportBackup: () -> String,
    onImportBackup: (String) -> Boolean = { false },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateInfo by AppUpdater.availableUpdate.collectAsState()
    val downloadProgress by AppUpdater.downloadProgress.collectAsState()
    val updateStatus by AppUpdater.statusMessage.collectAsState()
    var backupStatus by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            backupStatus = if (!raw.isNullOrBlank() && onImportBackup(raw)) {
                "Backup restored (history, likes, playlists & settings)"
            } else {
                "Couldn't read backup JSON file"
            }
        }
    }

    var roomsUrl by remember(settings.roomsServerUrl) { mutableStateOf(settings.roomsServerUrl) }
    var roomsKey by remember(settings.roomsAnonKey) { mutableStateOf(settings.roomsAnonKey) }
    val crashFile = remember { java.io.File(context.cacheDir, "last_crash.txt") }
    val hasCrashLog = remember { crashFile.exists() }

    Column(modifier = modifier.fillMaxSize().background(WaveColors.Base)) {
        // Pinned sticky Settings header with back button (stays visible while scrolling!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WaveColors.Base.copy(alpha = 0.96f))
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassIconButton(WaveIcons.Back, "Back", onBack, size = 38.dp)
            Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, color = WaveColors.InkHi)
        }
        HorizontalDivider(color = WaveColors.Hairline.copy(alpha = 0.6f))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 14.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {

        item {
            SettingsGroup("UPDATES") {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = updateInfo?.let { "Update available: v${it.version}" } ?: "WaveTune v${BuildConfig.VERSION_NAME}",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (updateInfo != null) Color(0xFFFF6961) else WaveColors.InkHi,
                            )
                            Text(
                                text = updateStatus ?: if (updateInfo != null) "Tap below to download & install" else "Check GitHub for newer releases",
                                fontSize = 12.sp,
                                color = WaveColors.InkDim,
                            )
                        }
                    }
                    downloadProgress?.let { p ->
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.16f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val info = updateInfo
                        if (info != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(WaveColors.Primary)
                                    .clickable(enabled = downloadProgress == null) {
                                        scope.launch { AppUpdater.downloadAndInstall(context, info) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text("Download & install", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = WaveColors.OnPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(WaveColors.Elevated)
                                    .clickable {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text("What's new", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(WaveRadii.Pill))
                                    .background(WaveColors.Elevated)
                                    .clickable { scope.launch { AppUpdater.checkForUpdates(manual = true) } }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text("Check for updates", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsGroup("AUDIO QUALITY") {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Streaming quality", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                    SegmentedControl(
                        options = StreamQuality.entries.map { it to it.label },
                        selected = settings.streamingQuality,
                        onSelect = { q -> onUpdate { it.copy(streamingQuality = q) } },
                    )
                }
                SettingsDivider()
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Volume leveling", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                    SegmentedControl(
                        options = LoudnessLevel.entries.map { it to it.label },
                        selected = settings.loudnessLevel,
                        onSelect = { l -> onUpdate { it.copy(loudnessLevel = l) } },
                    )
                }
            }
        }

        item {
            SettingsGroup("PLAYBACK") {
                SliderSettingRow(
                    title = "Crossfade",
                    valueLabel = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                    value = settings.crossfadeSeconds.toFloat(),
                    range = 0f..12f,
                    steps = 11,
                    onValueChange = { v -> onUpdate { it.copy(crossfadeSeconds = v.toInt()) } },
                )
                SettingsDivider()
                SwitchSettingRow("Skip silence", "Trim quiet intros, gaps, and outros", settings.skipSilence) { v ->
                    onUpdate { it.copy(skipSilence = v) }
                }
                SettingsDivider()
                SwitchSettingRow("Endless AutoPlay", "Keep playing similar songs when the queue ends", settings.autoplay) { v ->
                    onUpdate { it.copy(autoplay = v) }
                }
                SettingsDivider()
                SliderSettingRow(
                    title = "Playback speed",
                    valueLabel = String.format(Locale.US, "%.2fx", settings.playbackSpeed),
                    value = settings.playbackSpeed,
                    range = 0.5f..2.0f,
                    steps = 0,
                    onValueChange = { v -> onUpdate { it.copy(playbackSpeed = (v * 20).toInt() / 20f) } },
                )
            }
        }

        item {
            SettingsGroup("EQUALIZER") {
                SwitchSettingRow("10-band equalizer", eqStatus, settings.eqEnabled) { v ->
                    onUpdate { it.copy(eqEnabled = v) }
                }
                if (settings.eqEnabled) {
                    SettingsDivider()
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EqConstants.BUILT_IN_PRESETS) { preset ->
                            FilterPill(preset.name, settings.eqGainsDb == preset.gainsDb, { onUpdate { it.copy(eqGainsDb = preset.gainsDb) } })
                        }
                    }
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EqConstants.LABELS.forEachIndexed { idx, label ->
                            val gain = settings.eqGainsDb.getOrElse(idx) { 0f }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkDim, modifier = Modifier.width(34.dp))
                                WaveSlider(
                                    value = gain,
                                    onValueChange = { nv ->
                                        val next = settings.eqGainsDb.toMutableList()
                                        while (next.size < 10) next.add(0f)
                                        next[idx] = nv
                                        onUpdate { it.copy(eqGainsDb = next) }
                                    },
                                    valueRange = -EqConstants.RANGE_DB..EqConstants.RANGE_DB,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(String.format(Locale.US, "%+.0f", gain), fontSize = 11.5.sp, color = WaveColors.InkFaint, modifier = Modifier.width(28.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsGroup("APPEARANCE & LYRICS") {
                SwitchSettingRow("Liquid glass", "Real-time blurred chrome behind floating bars", settings.liquidGlass) { v -> onUpdate { it.copy(liquidGlass = v) } }
                SettingsDivider()
                SwitchSettingRow("Reduce dynamic blur", "Solid dark panels for lower GPU usage", settings.reduceDynamicBlur) { v -> onUpdate { it.copy(reduceDynamicBlur = v) } }
                SettingsDivider()
                SwitchSettingRow("Reduce animation", "Pause ambient mesh drift and motion transitions", settings.reduceAnimation) { v -> onUpdate { it.copy(reduceAnimation = v) } }
                SettingsDivider()
                SwitchSettingRow("Full-bleed artwork", "Dissolve cover edge-to-edge in Now Playing", settings.fullBleedArtwork) { v -> onUpdate { it.copy(fullBleedArtwork = v) } }
                SettingsDivider()
                SwitchSettingRow("Animated Canvas covers", "Looping video artwork from Tidal & community index", settings.animatedCanvas) { v -> onUpdate { it.copy(animatedCanvas = v) } }
                SettingsDivider()
                SwitchSettingRow("Legacy mesh gradient", "Drifting palette blobs without blurred sleeve", settings.legacyMeshGradient) { v -> onUpdate { it.copy(legacyMeshGradient = v) } }
                SettingsDivider()
                SwitchSettingRow("Synced lyrics", "Word-by-word highlight and auto-scroll", settings.syncedLyrics) { v -> onUpdate { it.copy(syncedLyrics = v) } }
                SettingsDivider()
                SwitchSettingRow("Blur unfocused lyrics", "Soften surrounding lines during playback", settings.blurUnfocusedLyrics) { v -> onUpdate { it.copy(blurUnfocusedLyrics = v) } }
                SettingsDivider()
                SliderSettingRow("Lyrics timing offset", String.format(Locale.US, "%+.1fs", settings.lyricsOffsetSec), settings.lyricsOffsetSec, -3.0f..3.0f, 0) { v ->
                    onUpdate { it.copy(lyricsOffsetSec = ((v * 10).toInt() / 10f)) }
                }
            }
        }

        item {
            SettingsGroup("SYNC, ROOMS & BACKUP") {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Listen-Together Rooms (Supabase)", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                    Text("Optional: paste your Supabase project URL & anon key to sync Rooms across devices.", fontSize = 12.sp, color = WaveColors.InkDim)
                    OutlinedTextField(
                        value = roomsUrl,
                        onValueChange = { roomsUrl = it },
                        placeholder = { Text("https://xxxx.supabase.co", color = WaveColors.InkFaint) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color.White, unfocusedBorderColor = WaveColors.Hairline),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = roomsKey,
                        onValueChange = { roomsKey = it },
                        placeholder = { Text("Anon public key", color = WaveColors.InkFaint) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color.White, unfocusedBorderColor = WaveColors.Hairline),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(WaveRadii.Pill))
                                .background(WaveColors.Primary)
                                .clickable { onUpdate { it.copy(roomsServerUrl = roomsUrl.trim(), roomsAnonKey = roomsKey.trim()) } }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text("Save", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = WaveColors.OnPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(WaveRadii.Pill))
                                .background(WaveColors.Elevated)
                                .clickable {
                                    val json = onExportBackup()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_TEXT, json)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Export WaveTune backup"))
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text("Export JSON", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(WaveRadii.Pill))
                                .background(WaveColors.Elevated)
                                .clickable { importLauncher.launch("*/*") }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text("Import JSON", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                        }
                    }
                    backupStatus?.let { msg ->
                        Text(msg, fontSize = 12.sp, color = Color(0xFF34D399))
                    }
                    Text(
                        "Google Drive appDataFolder sync requires an Android OAuth 2.0 Client ID registered for com.wavetune.app in Google Cloud Console; local JSON backup export works right now.",
                        fontSize = 11.5.sp,
                        color = WaveColors.InkFaint,
                    )
                }
            }
        }

        if (hasCrashLog) {
            item {
                SettingsGroup("DIAGNOSTICS") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val text = runCatching { crashFile.readText() }.getOrDefault("No crash log")
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share last crash log"))
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Share last crash log", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.ReplayRed)
                            Text("Captured from previous unexpected exit", fontSize = 12.sp, color = WaveColors.InkDim)
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("WaveTune ${BuildConfig.VERSION_NAME}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkDim)
            }
        }
    }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = WaveColors.InkDim, modifier = Modifier.padding(start = 12.dp))
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(WaveRadii.SettingsCard)).background(WaveColors.Panel)) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = WaveColors.Hairline, modifier = Modifier.padding(start = 16.dp))
}

@Composable
private fun SwitchSettingRow(title: String, subtitle: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
            if (!subtitle.isNullOrBlank()) Text(subtitle, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 2)
        }
        WaveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSettingRow(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onValueChange: (Float) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
            Text(valueLabel, fontSize = 13.5.sp, color = WaveColors.InkDim)
        }
        WaveSlider(
            value = value,
            onValueChange = { raw ->
                val snapped = if (steps > 0) {
                    val stepSize = (range.endInclusive - range.start) / (steps + 1)
                    (kotlin.math.round((raw - range.start) / stepSize) * stepSize + range.start)
                        .coerceIn(range.start, range.endInclusive)
                } else raw
                onValueChange(snapped)
            },
            valueRange = range,
        )
    }
}
