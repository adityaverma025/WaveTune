package com.wavetune.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artwork: String = "",
    val durationSec: Int = 0,
    val explicit: Boolean = false,
    val isVideo: Boolean = false,
    /** Set for offline downloads and MediaStore local files (`file://` or `content://`). */
    val localUri: String? = null,
    val isLocal: Boolean = false,
)

@Serializable
data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String = "",
    val artwork: String = "",
    val year: String? = null,
    val subtitle: String = "",
)

@Serializable
data class ArtistSummary(
    val id: String,
    val name: String,
    val artwork: String = "",
    val subtitle: String = "",
)

@Serializable
data class PlaylistSummary(
    val id: String,
    val title: String,
    val author: String = "",
    val artwork: String = "",
    val subtitle: String = "",
    val trackCount: Int = 0,
)

@Serializable
sealed class HomeItem {
    @Serializable
    data class TrackItem(val track: Track) : HomeItem()

    @Serializable
    data class AlbumItem(val album: AlbumSummary) : HomeItem()

    @Serializable
    data class ArtistItem(val artist: ArtistSummary) : HomeItem()

    @Serializable
    data class PlaylistItem(val playlist: PlaylistSummary) : HomeItem()
}

@Serializable
data class HomeShelf(
    val title: String,
    val items: List<HomeItem>,
)

@Serializable
data class MoodEntry(
    val title: String,
    val browseId: String,
    val params: String? = null,
    val colorHex: String? = null,
    val section: String? = null,
    val coverUrl: String? = null,
)

enum class SearchFilter(val label: String, val params: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAkQChAFEAMQBA=="),
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQChAFEAMQBA=="),
}

data class SearchSuggestionItem(
    val text: String,
    val track: Track? = null,
)

sealed class SearchRow {
    data class SongRow(val track: Track) : SearchRow()
    data class AlbumRow(val album: AlbumSummary) : SearchRow()
    data class ArtistRow(val artist: ArtistSummary) : SearchRow()
    data class PlaylistRow(val playlist: PlaylistSummary) : SearchRow()
}

data class SearchResults(
    val topResult: SearchRow? = null,
    val rows: List<SearchRow> = emptyList(),
)

data class AlbumPageData(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val artwork: String,
    val year: String? = null,
    val subtitle: String = "",
    val tracks: List<Track> = emptyList(),
)

data class ArtistPageData(
    val id: String,
    val name: String,
    val artwork: String,
    val description: String? = null,
    val subscribers: String? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val singles: List<AlbumSummary> = emptyList(),
    val relatedArtists: List<ArtistSummary> = emptyList(),
)

data class PlaylistPageData(
    val id: String,
    val title: String,
    val author: String = "",
    val description: String? = null,
    val artwork: String = "",
    val tracks: List<Track> = emptyList(),
)

@Serializable
data class SyncedLyricWord(
    val text: String,
    val startSec: Double,
    val endSec: Double,
)

@Serializable
data class SyncedLyricLine(
    val timeSec: Double,
    val endSec: Double? = null,
    val text: String,
    val words: List<SyncedLyricWord> = emptyList(),
    val isBackground: Boolean = false,
)

@Serializable
data class LyricsResult(
    val source: String,
    val wordSynced: Boolean = false,
    val lines: List<SyncedLyricLine> = emptyList(),
    val plainText: String? = null,
)

@Serializable
data class UserPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
)

/* -------- Phase 2: Downloads, Replay, Canvas, Import, Rooms, Drive -------- */

@Serializable
enum class DownloadStatus { QUEUED, DOWNLOADING, DONE, FAILED }

@Serializable
data class DownloadItem(
    val track: Track,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val filePath: String? = null,
    val bytesTotal: Long = 0L,
    val bytesDone: Long = 0L,
    val error: String? = null,
    val savedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class ListenEntry(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artwork: String = "",
    val timestampMs: Long,
    val listenedSec: Int,
)

enum class ReplayPeriod(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    ALL("All time"),
}

data class RankedStat(
    val title: String,
    val subtitle: String = "",
    val artwork: String = "",
    val minutes: Int = 0,
    val plays: Int = 0,
)

data class ReplaySummary(
    val period: ReplayPeriod,
    val totalMinutes: Int,
    val totalPlays: Int,
    val streakDays: Int,
    val peakHour: Int,
    val hourHistogram: List<Int>,
    val topSongs: List<RankedStat>,
    val topArtists: List<RankedStat>,
    val topAlbums: List<RankedStat>,
)

data class CanvasHit(
    val url: String,
    val source: String,
)

@Serializable
data class ImportedSong(
    val title: String,
    val artist: String,
    val durationSec: Int = 0,
    val album: String? = null,
)

data class ImportPreview(
    val name: String,
    val sourceLabel: String,
    val songs: List<ImportedSong>,
)

@Serializable
data class RoomMember(
    val userId: String,
    val displayName: String,
    val isHost: Boolean = false,
)

@Serializable
data class RoomState(
    val id: String,
    val code: String,
    val hostOnly: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val members: List<RoomMember> = emptyList(),
)

/* -------- Settings -------- */

@Serializable
enum class RepeatMode { OFF, ALL, ONE }

@Serializable
enum class StreamQuality(val label: String, val maxKbps: Int) {
    LOW("Low", 64),
    MEDIUM("Medium", 128),
    HIGH("High", 192),
    LOSSLESS("Max", 0),
}

@Serializable
enum class LoudnessLevel(val label: String, val targetLufs: Float?) {
    OFF("Off", null),
    QUIET("Quiet", -19f),
    NORMAL("Normal", -14f),
    LOUD("Loud", -11f),
}

@Serializable
data class EqPreset(
    val name: String,
    val gainsDb: List<Float>,
)

@Serializable
data class AppSettings(
    val streamingQuality: StreamQuality = StreamQuality.HIGH,
    val crossfadeSeconds: Int = 0,
    val automix: Boolean = false,
    val skipSilence: Boolean = false,
    val autoplay: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val eqEnabled: Boolean = false,
    val eqGainsDb: List<Float> = List(10) { 0f },
    val eqPresets: List<EqPreset> = emptyList(),
    val loudnessLevel: LoudnessLevel = LoudnessLevel.NORMAL,
    val liquidGlass: Boolean = true,
    val reduceDynamicBlur: Boolean = false,
    val reduceAnimation: Boolean = false,
    val fullBleedArtwork: Boolean = true,
    val legacyMeshGradient: Boolean = false,
    val animatedCanvas: Boolean = true,
    val filterNonMusicAudio: Boolean = true,
    val syncedLyrics: Boolean = true,
    val blurUnfocusedLyrics: Boolean = true,
    val lyricsOffsetSec: Float = 0f,
    val googleDriveEmail: String = "",
    val lastDriveSyncMs: Long = 0L,
    val roomsServerUrl: String = "",
    val roomsAnonKey: String = "",
    val displayName: String = "Listener",
)

object ArtworkUrls {
    fun upgrade(url: String?, targetPx: Int = 544): String {
        if (url.isNullOrBlank()) return ""
        var out = url.trim()
        if (!out.startsWith("http://") && !out.startsWith("https://")) return out
        out = out.replace("150x150", "500x500").replace("50x50", "500x500")
        out = out.replace(Regex("=s\\d+"), "=s$targetPx")
        out = out.replace(Regex("=w\\d+(-c)?-h\\d+"), "=w$targetPx$1-h$targetPx")
        out = out.replace(Regex("/w\\d+(-c)?-h\\d+((?:-[a-z0-9]+)*)/", RegexOption.IGNORE_CASE), "/w$targetPx$1-h$targetPx$2/")
        out = out.replace(Regex("/default\\.jpg(?:\\?.*)?$", RegexOption.IGNORE_CASE), "/hqdefault.jpg")
        return out
    }

    fun wide(url: String?): String {
        val out = upgrade(url, 1200)
        return if (out.contains("googleusercontent.com") && out.contains("=")) {
            out.substringBefore("=") + "=w1200"
        } else out
    }
}

object EqConstants {
    val FREQUENCIES_HZ = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val LABELS = listOf("31", "63", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
    const val RANGE_DB = 12f

    val BUILT_IN_PRESETS = listOf(
        EqPreset("Flat", List(10) { 0f }),
        EqPreset("Bass Boost", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)),
        EqPreset("Vocal", listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 1f, 0f, -1f)),
        EqPreset("Treble", listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f)),
        EqPreset("Late Night", listOf(3f, 2f, 1f, 0f, -1f, 0f, 1f, 2f, 1f, 0f)),
        EqPreset("Electronic", listOf(5f, 4f, 2f, 0f, -2f, 1f, 2f, 4f, 5f, 4f)),
    )
}
