package com.wavetune.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.data.model.HomeItem
import com.wavetune.app.data.model.HomeShelf
import com.wavetune.app.data.model.ListenEntry
import com.wavetune.app.data.model.MoodEntry
import com.wavetune.app.data.model.SearchFilter
import com.wavetune.app.data.model.SearchResults
import com.wavetune.app.data.model.SearchRow
import com.wavetune.app.data.model.SearchSuggestionItem
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.YtmClient
import com.wavetune.app.ui.components.CoverArtwork
import com.wavetune.app.ui.components.ExplicitBadge
import com.wavetune.app.ui.components.FilterPill
import com.wavetune.app.ui.components.GlassIconButton
import com.wavetune.app.ui.components.TrackRowArtwork
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii
import kotlinx.coroutines.delay
import kotlin.math.abs

private val MOOD_FALLBACK_COLORS = listOf(
    Color(0xFF4F6D9A), Color(0xFFB58900), Color(0xFF9C9140), Color(0xFF5FA36C),
    Color(0xFF6B6B72), Color(0xFF4C4C52), Color(0xFF7B50B6), Color(0xFF9F1239),
)

/**
 * Fused **Search + Explore** tab:
 * - Single tap opens Search showing ByTune's exact **vinyl-disc + tilted cover sleeve** Explore canvas
 *   grouped under `Moods & moments` and `Genres` (Spotify Browse grid removed!)
 * - **Double tap** on the Search bottom tab focuses the search field and opens the keyboard!
 * - When focused (empty query): shows **Recent searches** (with `×` to remove) + **listening-history
 *   based recommendations** (top artists & tracks from your taste!)
 * - Tapping any vinyl mood tile opens that mood's live YouTube Music tracks right inside Search!
 */
@Composable
fun SearchScreen(
    initialQuery: String?,
    focusSignal: Int,
    recentSearches: List<String>,
    recents: List<Track>,
    history: List<ListenEntry>,
    onConsumeInitialQuery: () -> Unit,
    onRecordSearch: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onTrackMore: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var isFocused by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var suggestions by remember { mutableStateOf<List<SearchSuggestionItem>>(emptyList()) }
    var results by remember { mutableStateOf(SearchResults()) }
    var browseMoods by remember { mutableStateOf<List<MoodEntry>>(YtmClient.fallbackMoods) }
    var selectedMood by remember { mutableStateOf<MoodEntry?>(null) }
    var moodShelves by remember { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var loadingMood by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Double-tap Search tab -> open keyboard immediately with cursor in search box!
    LaunchedEffect(focusSignal) {
        if (focusSignal > 0) {
            selectedMood = null
            delay(80L)
            runCatching {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
    }

    LaunchedEffect(Unit) {
        browseMoods = runCatching { YtmClient.getExploreMoods() }.getOrDefault(YtmClient.fallbackMoods)
    }

    LaunchedEffect(selectedMood) {
        val m = selectedMood ?: return@LaunchedEffect
        loadingMood = true
        moodShelves = runCatching { YtmClient.getMoodShelves(m) }.getOrDefault(emptyList())
        loadingMood = false
    }

    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            selectedMood = null
            query = initialQuery
            submittedQuery = initialQuery
            onRecordSearch(initialQuery)
            onConsumeInitialQuery()
        }
    }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            suggestions = emptyList()
            submittedQuery = ""
            results = SearchResults()
            return@LaunchedEffect
        }
        delay(200L)
        if (query != submittedQuery) {
            suggestions = runCatching { YtmClient.getSearchSuggestions(query) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(submittedQuery, filter) {
        if (submittedQuery.isBlank()) return@LaunchedEffect
        loading = true
        results = runCatching { YtmClient.search(submittedQuery, filter) }.getOrDefault(SearchResults())
        loading = false
    }

    // Listening-history based search recommendations
    val recommendedArtists = remember(history, recents) {
        val fromHist = history.groupBy { it.artist.trim() }
            .filterKeys { it.isNotBlank() && !it.equals("unknown artist", true) }
            .entries.sortedByDescending { it.value.sumOf { e -> e.listenedSec } }
            .map { it.key }
        val fromRec = recents.map { it.artist.substringBefore(",").trim() }.filter { it.isNotBlank() }
        (fromHist + fromRec).distinct().take(8)
    }

    val groupedMoods = remember(browseMoods) {
        browseMoods.groupBy { it.section?.takeIf { s -> s.isNotBlank() } ?: "Moods & moments" }
    }

    fun submit(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        selectedMood = null
        query = clean
        submittedQuery = clean
        suggestions = emptyList()
        onRecordSearch(clean)
        focusManager.clearFocus()
        keyboard?.hide()
    }

    Column(modifier = modifier.fillMaxSize().background(WaveColors.Base)) {
        // Mood Detail Subview (when user tapped a vinyl tile)
        if (selectedMood != null) {
            val active = selectedMood!!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WaveColors.Base.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassIconButton(WaveIcons.Back, "Back", { selectedMood = null }, size = 38.dp)
                Text(active.title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi)
            }
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
        val columns = when {
            screenWidthDp >= 840 -> 4
            screenWidthDp >= 600 -> 3
            else -> 2
        }

        LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = 186.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loadingMood) {
                    item { Text("Loading tracks…", color = WaveColors.InkFaint, modifier = Modifier.padding(24.dp)) }
                } else {
                    moodShelves.forEach { shelf ->
                        item {
                            Text(shelf.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = WaveColors.InkHi, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                        }
                        items(shelf.items) { item ->
                            when (item) {
                                is HomeItem.TrackItem -> Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        val all = shelf.items.filterIsInstance<HomeItem.TrackItem>().map { it.track }
                                        onPlayTrack(item.track, all)
                                    }.padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    TrackRowArtwork(item.track.artwork, size = 50.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(item.track.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.track.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                                    }
                                }
                                is HomeItem.PlaylistItem -> Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenPlaylist(item.playlist.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    TrackRowArtwork(item.playlist.artwork, size = 50.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(item.playlist.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1)
                                        Text(item.playlist.subtitle.ifBlank { "Playlist" }, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                                    }
                                }
                                is HomeItem.AlbumItem -> Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenAlbum(item.album.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    TrackRowArtwork(item.album.artwork, size = 50.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(item.album.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1)
                                        Text(item.album.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
            return@Column
        }

        // Pinned Search Header + Pill Field
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WaveColors.Base.copy(alpha = 0.96f))
                .statusBarsPadding()
                .padding(bottom = 10.dp),
        ) {
            Text(
                text = "Search",
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
                color = WaveColors.InkHi,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(WaveRadii.Pill))
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(
                            width = if (isFocused) 1.dp else 0.5.dp,
                            color = if (isFocused) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(WaveRadii.Pill),
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(WaveIcons.Search, null, tint = WaveColors.InkHi.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = WaveColors.InkHi, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onFocusChanged { isFocused = it.isFocused },
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) Text("What do you want to listen to?", color = WaveColors.InkFaint, fontSize = 15.sp)
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) {
                        Icon(
                            WaveIcons.Close, "Clear", tint = WaveColors.InkDim,
                            modifier = Modifier.size(26.dp).clip(CircleShape).clickable { query = ""; submittedQuery = "" }.padding(4.dp),
                        )
                    }
                }
                if (isFocused) {
                    Text(
                        "Cancel",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WaveColors.InkHi,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                query = ""
                                submittedQuery = ""
                                focusManager.clearFocus()
                                keyboard?.hide()
                            }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }

            if (submittedQuery.isNotBlank()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SearchFilter.entries) { f ->
                        FilterPill(label = f.label, selected = filter == f, onClick = { filter = f })
                    }
                }
            }
        }

        val screenWidthDp = LocalConfiguration.current.screenWidthDp
        val columns = when {
            screenWidthDp >= 840 -> 4
            screenWidthDp >= 600 -> 3
            else -> 2
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 186.dp),
        ) {
            if (submittedQuery.isBlank() && suggestions.isNotEmpty()) {
                // Live typeahead suggestions
                items(suggestions) { sug ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (sug.track != null) {
                                onRecordSearch(sug.track.title)
                                query = ""
                                submittedQuery = ""
                                suggestions = emptyList()
                                focusManager.clearFocus()
                                keyboard?.hide()
                                onPlayTrack(sug.track, listOf(sug.track))
                            } else {
                                submit(sug.text)
                            }
                        }.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (sug.track != null) {
                            TrackRowArtwork(sug.track.artwork, size = 44.dp, radius = 7.dp)
                            Column(Modifier.weight(1f)) {
                                Text(sug.track.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sug.track.artist, fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 1)
                            }
                        } else {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                                Icon(WaveIcons.Search, null, tint = WaveColors.InkDim, modifier = Modifier.size(16.dp))
                            }
                            Text(sug.text, fontSize = 15.sp, color = WaveColors.Ink)
                        }
                    }
                }
            } else if (submittedQuery.isBlank() && isFocused) {
                // FOCUSED SEARCH MODE: Recent searches (with X) + Listening-based recommendations!
                if (recentSearches.isNotEmpty()) {
                    item(key = "rs_hdr") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recent searches", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi)
                            Text("Clear all", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkDim, modifier = Modifier.clickable(onClick = onClearRecents))
                        }
                    }
                    items(recentSearches, key = { "rs_$it" }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { submit(item) }.padding(horizontal = 20.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(WaveColors.Panel), contentAlignment = Alignment.Center) {
                                Icon(WaveIcons.Search, null, tint = WaveColors.InkDim, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(item, fontSize = 15.sp, color = WaveColors.InkHi, modifier = Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onRemoveRecent(item) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    WaveIcons.Close,
                                    "Remove from recent searches",
                                    tint = WaveColors.InkFaint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (recommendedArtists.isNotEmpty()) {
                    item(key = "rec_art_hdr") {
                        Text("Based on your listening", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recommendedArtists) { artist ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(WaveRadii.Pill))
                                        .background(WaveColors.Panel)
                                        .border(0.5.dp, WaveColors.Hairline, RoundedCornerShape(WaveRadii.Pill))
                                        .clickable { submit(artist) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    Text(artist, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi)
                                }
                            }
                        }
                    }
                }

                if (recents.isNotEmpty()) {
                    item(key = "jump_hdr") {
                        Text("Jump back to", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
                    }
                    items(recents.take(6), key = { "sr_${it.id}" }) { t ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPlayTrack(t, recents) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackRowArtwork(t.artwork, size = 46.dp, radius = 8.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, fontSize = 12.sp, color = WaveColors.InkDim, maxLines = 1)
                            }
                        }
                    }
                }
            } else if (submittedQuery.isBlank()) {
                // DEFAULT FUSED EXPLORE CANVAS (responsive 2 / 3 / 4 columns for phones & tablets!)
                groupedMoods.forEach { (heading, list) ->
                    item(key = "hdr_$heading") {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp, start = 20.dp),
                        ) {
                            Text(heading, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp, color = WaveColors.InkHi)
                            Text("${list.size}", fontSize = 13.sp, color = WaveColors.InkFaint, modifier = Modifier.padding(bottom = 2.dp))
                        }
                    }
                    val rows = list.chunked(columns)
                    items(rows.size, key = { idx -> "vrow_${heading}_$idx" }) { idx ->
                        val rowItems = rows[idx]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { entry ->
                                VinylMoodCard(
                                    entry = entry,
                                    onClick = { selectedMood = entry },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat((columns - rowItems.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else if (loading) {
                item { Text("Searching…", color = WaveColors.InkFaint, modifier = Modifier.padding(24.dp)) }
            } else {
                results.topResult?.let { top ->
                    item(key = "top_result") {
                        TopResultCard(top, { t -> onPlayTrack(t, listOf(t)) }, onOpenAlbum, onOpenArtist, onOpenPlaylist)
                    }
                }
                items(results.rows) { row ->
                    when (row) {
                        is SearchRow.SongRow -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val queue = results.rows.filterIsInstance<SearchRow.SongRow>().map { it.track }
                                    onPlayTrack(row.track, queue)
                                }.padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackRowArtwork(row.track.artwork, size = 54.dp, radius = 8.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (row.track.explicit) ExplicitBadge()
                                        Text(row.track.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(row.track.artist, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(WaveIcons.More, "More", tint = WaveColors.InkDim, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onTrackMore(row.track) }.padding(8.dp))
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f), modifier = Modifier.padding(start = 86.dp, end = 20.dp))
                        }
                        is SearchRow.AlbumRow -> Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenAlbum(row.album.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TrackRowArtwork(row.album.artwork, size = 54.dp, radius = 8.dp)
                            Column(Modifier.weight(1f)) {
                                Text(row.album.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1)
                                Text("Album • ${row.album.artist}", fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                            }
                        }
                        is SearchRow.ArtistRow -> Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenArtist(row.artist.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CoverArtwork(row.artist.artwork, modifier = Modifier.size(54.dp), shape = CircleShape, targetPx = 192)
                            Column(Modifier.weight(1f)) {
                                Text(row.artist.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1)
                                Text(row.artist.subtitle.ifBlank { "Artist" }, fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                            }
                        }
                        is SearchRow.PlaylistRow -> Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenPlaylist(row.playlist.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TrackRowArtwork(row.playlist.artwork, size = 54.dp, radius = 8.dp)
                            Column(Modifier.weight(1f)) {
                                Text(row.playlist.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1)
                                Text("Playlist • ${row.playlist.author}", fontSize = 12.5.sp, color = WaveColors.InkDim, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Exact ByTune Explore vinyl card (`ExploreView.tsx` SleeveArt) fused into Search! */
@Composable
private fun VinylMoodCard(
    entry: MoodEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseColor = remember(entry.colorHex, entry.title) {
        runCatching { entry.colorHex?.let { Color(android.graphics.Color.parseColor(it)) } }.getOrNull()
            ?: MOOD_FALLBACK_COLORS[abs(entry.title.hashCode()) % MOOD_FALLBACK_COLORS.size]
    }
    var covers by remember(entry.browseId, entry.params) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(entry.browseId, entry.params) {
        if (entry.browseId.isNotBlank()) {
            covers = runCatching { YtmClient.getMoodCovers(entry.browseId, entry.params) }.getOrDefault(emptyList())
        }
    }

    val nearBlack = Color(0xFF0A0A0D)
    val shape = RoundedCornerShape(14.dp)

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1.42f)
            .clip(shape)
            .background(Brush.linearGradient(listOf(baseColor.copy(alpha = 0.72f), nearBlack), Offset.Zero, Offset(500f, 380f)))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(onClick = onClick),
    ) {
        val sleeveSize = (maxHeight * 0.64f).coerceIn(70.dp, 132.dp)
        val discSize = sleeveSize * 0.96f
        val labelSize = discSize * 0.34f
        val spindleSize = (discSize * 0.068f).coerceAtLeast(5.dp)

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(baseColor.copy(alpha = 0.55f), Color.Transparent), Offset.Zero, size.width * 1.15f),
                center = Offset.Zero,
                radius = size.width * 1.15f,
            )
        }

        Box(modifier = Modifier.align(Alignment.BottomEnd).offset(x = sleeveSize * 0.10f, y = sleeveSize * 0.16f).size(sleeveSize * 1.18f)) {
            Box(
                modifier = Modifier.align(Alignment.BottomStart).offset(x = -(discSize * 0.38f), y = 2.dp).size(discSize).shadow(10.dp, CircleShape).clip(CircleShape).background(Color(0xFF101012)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxR = size.minDimension / 2f
                    listOf(0.92f, 0.80f, 0.68f, 0.56f, 0.45f).forEach { frac ->
                        drawCircle(Color.White.copy(alpha = if (frac == 0.80f) 0.14f else 0.06f), maxR * frac, center, style = Stroke(width = 1.2f))
                    }
                }
                val labelUrl = covers.getOrNull(1) ?: covers.firstOrNull()
                if (!labelUrl.isNullOrBlank()) {
                    AsyncImage(ArtworkUrls.upgrade(labelUrl, 128), null, contentScale = ContentScale.Crop, modifier = Modifier.size(labelSize).clip(CircleShape).border(1.dp, Color.Black, CircleShape))
                } else {
                    Box(Modifier.size(labelSize * 0.92f).clip(CircleShape).background(baseColor.copy(alpha = 0.75f)))
                }
                Box(Modifier.size(spindleSize).clip(CircleShape).background(Color.Black))
            }

            val sleeveUrl = covers.firstOrNull()
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).size(sleeveSize).graphicsLayer { rotationZ = 4.5f }.shadow(14.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(baseColor.copy(alpha = 0.35f)).border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
            ) {
                if (!sleeveUrl.isNullOrBlank()) {
                    AsyncImage(ArtworkUrls.upgrade(sleeveUrl, 256), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }

        Text(
            text = entry.title,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 13.dp, top = 12.dp, end = 12.dp),
        )
    }
}

@Composable
private fun TopResultCard(
    row: SearchRow,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val art = when (row) {
        is SearchRow.SongRow -> row.track.artwork
        is SearchRow.AlbumRow -> row.album.artwork
        is SearchRow.ArtistRow -> row.artist.artwork
        is SearchRow.PlaylistRow -> row.playlist.artwork
    }
    val title = when (row) {
        is SearchRow.SongRow -> row.track.title
        is SearchRow.AlbumRow -> row.album.title
        is SearchRow.ArtistRow -> row.artist.name
        is SearchRow.PlaylistRow -> row.playlist.title
    }
    val subtitle = when (row) {
        is SearchRow.SongRow -> "Song • ${row.track.artist}"
        is SearchRow.AlbumRow -> "Album • ${row.album.artist}"
        is SearchRow.ArtistRow -> row.artist.subtitle.ifBlank { "Artist" }
        is SearchRow.PlaylistRow -> "Playlist • ${row.playlist.author}"
    }
    val isArtist = row is SearchRow.ArtistRow
    val onOpen = {
        when (row) {
            is SearchRow.SongRow -> onPlayTrack(row.track)
            is SearchRow.AlbumRow -> onOpenAlbum(row.album.id)
            is SearchRow.ArtistRow -> onOpenArtist(row.artist.id)
            is SearchRow.PlaylistRow -> onOpenPlaylist(row.playlist.id)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).clip(RoundedCornerShape(WaveRadii.Hero)).background(WaveColors.Panel).clickable(onClick = onOpen).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CoverArtwork(art, modifier = Modifier.size(84.dp), shape = if (isArtist) CircleShape else RoundedCornerShape(10.dp), targetPx = 320)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = WaveColors.InkHi, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 13.sp, color = WaveColors.InkDim, maxLines = 1)
            }
        }
        Box(
            modifier = Modifier.height(38.dp).clip(RoundedCornerShape(WaveRadii.Pill)).background(WaveColors.Primary).clickable(onClick = onOpen).padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (row is SearchRow.SongRow) "Play" else "Open", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WaveColors.OnPrimary)
        }
    }
}
