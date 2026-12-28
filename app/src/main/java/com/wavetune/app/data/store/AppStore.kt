package com.wavetune.app.data.store

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wavetune.app.data.model.AppSettings
import com.wavetune.app.data.model.DownloadItem
import com.wavetune.app.data.model.EqPreset
import com.wavetune.app.data.model.ListenEntry
import com.wavetune.app.data.model.RankedStat
import com.wavetune.app.data.model.ReplayPeriod
import com.wavetune.app.data.model.ReplaySummary
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.model.UserPlaylist
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.UUID

private val Context.waveDataStore by preferencesDataStore(name = "wavetune_store")

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val liked: List<Track> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val history: List<ListenEntry> = emptyList(),
)

class AppStore(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val hydrated = CompletableDeferred<Unit>()

    private val KEY_SETTINGS = stringPreferencesKey("settings")
    private val KEY_LIKED = stringPreferencesKey("liked_tracks")
    private val KEY_PLAYLISTS = stringPreferencesKey("playlists")
    private val KEY_RECENTS = stringPreferencesKey("recent_tracks")
    private val KEY_SEARCHES = stringPreferencesKey("recent_searches")
    private val KEY_DOWNLOADS = stringPreferencesKey("downloads")
    private val KEY_HISTORY = stringPreferencesKey("listen_history")

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _liked = MutableStateFlow<List<Track>>(emptyList())
    val liked: StateFlow<List<Track>> = _liked.asStateFlow()

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _recents = MutableStateFlow<List<Track>>(emptyList())
    val recents: StateFlow<List<Track>> = _recents.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _history = MutableStateFlow<List<ListenEntry>>(emptyList())
    val history: StateFlow<List<ListenEntry>> = _history.asStateFlow()

    init {
        scope.launch {
            try {
                val prefs = context.waveDataStore.data.first()
                prefs[KEY_SETTINGS]?.let { runCatching { _settings.value = json.decodeFromString<AppSettings>(it) } }
                prefs[KEY_LIKED]?.let { runCatching { _liked.value = json.decodeFromString<List<Track>>(it) } }
                prefs[KEY_PLAYLISTS]?.let { runCatching { _playlists.value = json.decodeFromString<List<UserPlaylist>>(it) } }
                prefs[KEY_RECENTS]?.let { runCatching { _recents.value = json.decodeFromString<List<Track>>(it) } }
                prefs[KEY_SEARCHES]?.let { runCatching { _recentSearches.value = json.decodeFromString<List<String>>(it) } }
                prefs[KEY_DOWNLOADS]?.let { raw ->
                    runCatching {
                        val decoded = json.decodeFromString<List<DownloadItem>>(raw)
                        // Reconcile files still present on disk
                        _downloads.value = decoded.filter { item ->
                            item.filePath == null || File(item.filePath).exists()
                        }
                    }
                }
                prefs[KEY_HISTORY]?.let { runCatching { _history.value = json.decodeFromString<List<ListenEntry>>(it) } }
            } finally {
                hydrated.complete(Unit)
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        scope.launch {
            hydrated.await()
            _settings.update(transform)
            val snap = _settings.value
            context.waveDataStore.edit { it[KEY_SETTINGS] = json.encodeToString(snap) }
        }
    }

    fun isLiked(trackId: String?): Boolean = trackId != null && _liked.value.any { it.id == trackId }

    fun toggleLike(track: Track) {
        scope.launch {
            hydrated.await()
            _liked.update { list ->
                if (list.any { it.id == track.id }) list.filterNot { it.id == track.id }
                else listOf(track) + list
            }
            val snap = _liked.value
            context.waveDataStore.edit { it[KEY_LIKED] = json.encodeToString(snap) }
        }
    }

    fun recordRecent(track: Track) {
        scope.launch {
            hydrated.await()
            _recents.update { list -> (listOf(track) + list.filterNot { it.id == track.id }).take(40) }
            val snap = _recents.value
            context.waveDataStore.edit { it[KEY_RECENTS] = json.encodeToString(snap) }
        }
    }

    fun recordListen(track: Track, listenedSec: Int) {
        if (listenedSec < 30) return
        scope.launch {
            hydrated.await()
            val entry = ListenEntry(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artwork = track.artwork,
                timestampMs = System.currentTimeMillis(),
                listenedSec = listenedSec,
            )
            _history.update { (listOf(entry) + it).take(5000) }
            val snap = _history.value
            context.waveDataStore.edit { it[KEY_HISTORY] = json.encodeToString(snap) }
        }
    }

    fun computeReplay(period: ReplayPeriod): ReplaySummary {
        val now = System.currentTimeMillis()
        val cutoff = when (period) {
            ReplayPeriod.WEEK -> now - 7L * 86_400_000L
            ReplayPeriod.MONTH -> now - 30L * 86_400_000L
            ReplayPeriod.YEAR -> now - 365L * 86_400_000L
            ReplayPeriod.ALL -> 0L
        }
        val entries = _history.value.filter { it.timestampMs >= cutoff }
        val totalSec = entries.sumOf { it.listenedSec }
        val cal = Calendar.getInstance()
        val hours = IntArray(24)
        val dayKeys = mutableSetOf<Int>()
        for (e in entries) {
            cal.timeInMillis = e.timestampMs
            hours[cal.get(Calendar.HOUR_OF_DAY)] += e.listenedSec
            dayKeys += cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        }
        val peakHour = hours.indices.maxByOrNull { hours[it] } ?: 20

        // Consecutive day streak ending today or yesterday
        cal.timeInMillis = now
        var streak = 0
        for (offset in 0..365) {
            val k = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            if (k in dayKeys) {
                streak++
            } else if (offset > 0) {
                break
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        val topSongs = entries.groupBy { it.trackId }.values.map { list ->
            val first = list.first()
            RankedStat(first.title, first.artist, first.artwork, list.sumOf { it.listenedSec } / 60, list.size)
        }.sortedByDescending { it.plays * 100 + it.minutes }.take(10)

        val topArtists = entries.groupBy { it.artist.lowercase() }.values.map { list ->
            val first = list.first()
            RankedStat(first.artist, "${list.size} plays", first.artwork, list.sumOf { it.listenedSec } / 60, list.size)
        }.sortedByDescending { it.minutes * 10 + it.plays }.take(10)

        val topAlbums = entries.filter { !it.album.isNullOrBlank() }.groupBy { it.album!!.lowercase() }.values.map { list ->
            val first = list.first()
            RankedStat(first.album!!, first.artist, first.artwork, list.sumOf { it.listenedSec } / 60, list.size)
        }.sortedByDescending { it.minutes * 10 + it.plays }.take(10)

        return ReplaySummary(
            period = period,
            totalMinutes = totalSec / 60,
            totalPlays = entries.size,
            streakDays = streak,
            peakHour = peakHour,
            hourHistogram = hours.map { it / 60 },
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
        )
    }

    fun upsertDownload(item: DownloadItem) {
        scope.launch {
            hydrated.await()
            _downloads.update { list ->
                val filtered = list.filterNot { it.track.id == item.track.id }
                listOf(item) + filtered
            }
            persistDownloads()
        }
    }

    fun removeDownload(trackId: String) {
        scope.launch {
            hydrated.await()
            val target = _downloads.value.firstOrNull { it.track.id == trackId }
            target?.filePath?.let { runCatching { File(it).delete() } }
            _downloads.update { list -> list.filterNot { it.track.id == trackId } }
            persistDownloads()
        }
    }

    fun localPathFor(trackId: String): String? =
        _downloads.value.firstOrNull { it.track.id == trackId && it.filePath != null && File(it.filePath).exists() }?.filePath

    fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            hydrated.await()
            _recentSearches.update { list -> (listOf(q) + list.filterNot { it.equals(q, ignoreCase = true) }).take(15) }
            persistSearches()
        }
    }

    fun clearRecentSearches() {
        scope.launch {
            hydrated.await()
            _recentSearches.value = emptyList()
            persistSearches()
        }
    }

    fun removeRecentSearch(query: String) {
        scope.launch {
            hydrated.await()
            _recentSearches.update { list -> list.filterNot { it == query } }
            persistSearches()
        }
    }

    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()): UserPlaylist {
        val pl = UserPlaylist(id = UUID.randomUUID().toString(), name = name.trim().ifEmpty { "New Playlist" }, tracks = initialTracks)
        scope.launch {
            hydrated.await()
            _playlists.update { listOf(pl) + it }
            persistPlaylists()
        }
        return pl
    }

    fun deletePlaylist(id: String) {
        scope.launch {
            hydrated.await()
            _playlists.update { list -> list.filterNot { it.id == id } }
            persistPlaylists()
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        scope.launch {
            hydrated.await()
            _playlists.update { list ->
                list.map { pl ->
                    if (pl.id == playlistId && pl.tracks.none { it.id == track.id }) pl.copy(tracks = pl.tracks + track) else pl
                }
            }
            persistPlaylists()
        }
    }

    fun saveEqPreset(name: String, gains: List<Float>) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        updateSettings { s ->
            val next = (s.eqPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + EqPreset(clean, gains)).takeLast(20)
            s.copy(eqPresets = next)
        }
    }

    fun exportBackupJson(): String = json.encodeToString(
        BackupPayload(
            settings = _settings.value,
            liked = _liked.value,
            playlists = _playlists.value,
            history = _history.value,
        ),
    )

    fun importBackupJson(raw: String): Boolean = runCatching {
        val payload = json.decodeFromString<BackupPayload>(raw)
        scope.launch {
            hydrated.await()
            _settings.value = payload.settings
            _liked.value = payload.liked
            _playlists.value = payload.playlists
            _history.value = payload.history
            context.waveDataStore.edit {
                it[KEY_SETTINGS] = json.encodeToString(payload.settings)
                it[KEY_LIKED] = json.encodeToString(payload.liked)
                it[KEY_PLAYLISTS] = json.encodeToString(payload.playlists)
                it[KEY_HISTORY] = json.encodeToString(payload.history)
            }
        }
        true
    }.getOrDefault(false)

    private suspend fun persistPlaylists() {
        val snap = _playlists.value
        context.waveDataStore.edit { it[KEY_PLAYLISTS] = json.encodeToString(snap) }
    }

    private suspend fun persistSearches() {
        val snap = _recentSearches.value
        context.waveDataStore.edit { it[KEY_SEARCHES] = json.encodeToString(snap) }
    }

    private suspend fun persistDownloads() {
        val snap = _downloads.value
        context.waveDataStore.edit { it[KEY_DOWNLOADS] = json.encodeToString(snap) }
    }
}
