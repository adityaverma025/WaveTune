package com.wavetune.app.data.network

import com.wavetune.app.data.model.AlbumPageData
import com.wavetune.app.data.model.AlbumSummary
import com.wavetune.app.data.model.ArtistPageData
import com.wavetune.app.data.model.ArtistSummary
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.data.model.HomeItem
import com.wavetune.app.data.model.HomeShelf
import com.wavetune.app.data.model.MoodEntry
import com.wavetune.app.data.model.PlaylistPageData
import com.wavetune.app.data.model.PlaylistSummary
import com.wavetune.app.data.model.SearchFilter
import com.wavetune.app.data.model.SearchResults
import com.wavetune.app.data.model.SearchRow
import com.wavetune.app.data.model.SearchSuggestionItem
import com.wavetune.app.data.model.SyncedLyricLine
import com.wavetune.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale

/**
 * Raw InnerTube (YouTube Music) client & JSON parser ported from ByTune's `electron/ytm.ts`.
 * No Google sign-in required — reads public YTM catalog directly.
 */
object YtmClient {
    private const val ORIGIN = "https://music.youtube.com"
    private const val WEB_CLIENT_NAME = "WEB_REMIX"
    private const val WEB_CLIENT_VERSION = "1.20250120.01.00"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val fallbackMoods = listOf(
        MoodEntry("Today's hits", "", null, "#E13300", "Moods & moments"),
        MoodEntry("Lo-fi beats", "", null, "#4B2AAD", "Moods & moments"),
        MoodEntry("Workout energy", "", null, "#D00000", "Moods & moments"),
        MoodEntry("Focus flow", "", null, "#023E8A", "Moods & moments"),
        MoodEntry("Rock classics", "", null, "#370617", "Genres"),
        MoodEntry("Jazz evenings", "", null, "#2B2D42", "Genres"),
        MoodEntry("Pop hits", "", null, "#C9184A", "Genres"),
        MoodEntry("Chill mix", "", null, "#2D6A4F", "Moods & moments"),
    )

    private fun gl(): String = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
    private fun hl(): String = Locale.getDefault().language.takeIf { it.length in 2..3 } ?: "en"

    private suspend fun post(
        endpoint: String,
        bodyBuilder: JsonObject.() -> Unit = {},
        extraFields: Map<String, JsonElement> = emptyMap(),
        androidMusic: Boolean = false,
    ): JsonObject? = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    if (androidMusic) {
                        put("clientName", "ANDROID_MUSIC")
                        put("clientVersion", "7.21.50")
                    } else {
                        put("clientName", WEB_CLIENT_NAME)
                        put("clientVersion", WEB_CLIENT_VERSION)
                    }
                    put("gl", gl())
                    put("hl", hl())
                }
            }
            extraFields.forEach { (k, v) -> put(k, v) }
        }

        val req = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("X-Origin", ORIGIN)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("User-Agent", HttpClients.DESKTOP_UA)
            .header("X-YouTube-Client-Name", if (androidMusic) "21" else "67")
            .header("X-YouTube-Client-Version", if (androidMusic) "7.21.50" else WEB_CLIENT_VERSION)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        runCatching {
            HttpClients.shared.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val raw = res.body?.string() ?: return@use null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()
    }

    suspend fun getHomeShelves(): List<HomeShelf> {
        val data = post(
            "browse",
            extraFields = mapOf("browseId" to JsonPrimitive("FEmusic_home")),
        ) ?: return emptyList()
        return parseCarousels(data)
    }

    suspend fun getExploreMoods(): List<MoodEntry> {
        val data = post(
            "browse",
            extraFields = mapOf("browseId" to JsonPrimitive("FEmusic_moods_and_genres")),
        ) ?: return fallbackMoods

        val result = mutableListOf<MoodEntry>()
        val sections = collect(data, "gridRenderer")
        for (grid in sections) {
            val heading = grid.obj("header")?.obj("gridHeaderRenderer")?.obj("title")?.runsText()
            for (item in grid.arr("items").orEmpty()) {
                val btn = item.obj("musicNavigationButtonRenderer") ?: continue
                val title = btn.obj("buttonText")?.runsText()?.trim().orEmpty()
                val browse = btn.obj("clickCommand")?.obj("browseEndpoint") ?: continue
                val browseId = browse.str("browseId") ?: continue
                val params = browse.str("params")
                val colorLong = btn.obj("solid")?.get("leftStripeColor")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                val colorHex = colorLong?.let {
                    String.format("#%06X", (it and 0xFFFFFFL))
                }
                if (title.isNotEmpty()) {
                    result += MoodEntry(
                        title = title,
                        browseId = browseId,
                        params = params,
                        colorHex = colorHex,
                        section = heading,
                    )
                }
            }
        }
        return result.ifEmpty { fallbackMoods }
    }

    private val moodCoversCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    suspend fun getMoodCovers(browseId: String, params: String?): List<String> {
        val key = "$browseId|${params.orEmpty()}"
        moodCoversCache[key]?.let { return it }
        if (browseId.isBlank()) return emptyList()
        val fields = buildMap<String, JsonElement> {
            put("browseId", JsonPrimitive(browseId))
            params?.let { put("params", JsonPrimitive(it)) }
        }
        val data = post("browse", extraFields = fields) ?: return emptyList()
        val covers = collect(data, "musicTwoRowItemRenderer")
            .mapNotNull { bestThumb(it.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")?.obj("thumbnail")).takeIf { u -> u.isNotBlank() } }
            .distinct()
            .take(3)
        if (covers.isNotEmpty()) moodCoversCache[key] = covers
        return covers
    }

    suspend fun getMoodShelves(entry: MoodEntry): List<HomeShelf> {
        if (entry.browseId.isBlank()) {
            val res = search(entry.title, SearchFilter.SONGS)
            val tracks = res.rows.filterIsInstance<SearchRow.SongRow>().map { HomeItem.TrackItem(it.track) }
            return if (tracks.isEmpty()) emptyList() else listOf(HomeShelf(entry.title, tracks))
        }
        val fields = buildMap<String, JsonElement> {
            put("browseId", JsonPrimitive(entry.browseId))
            entry.params?.let { put("params", JsonPrimitive(it)) }
        }
        val data = post("browse", extraFields = fields) ?: return emptyList()
        return parseCarousels(data)
    }

    suspend fun getSearchSuggestions(query: String): List<SearchSuggestionItem> {
        if (query.isBlank()) return emptyList()
        val data = post(
            "music/get_search_suggestions",
            extraFields = mapOf("input" to JsonPrimitive(query)),
        ) ?: return emptyList()

        val out = mutableListOf<SearchSuggestionItem>()
        for (renderer in collect(data, "searchSuggestionRenderer")) {
            val txt = renderer.obj("suggestion")?.runsText()?.trim()
                ?: renderer.obj("navigationEndpoint")?.obj("searchEndpoint")?.str("query")?.trim()
            if (!txt.isNullOrEmpty()) out += SearchSuggestionItem(text = txt)
        }
        for (row in collect(data, "musicResponsiveListItemRenderer")) {
            parseListTrack(row)?.let { track ->
                out += SearchSuggestionItem(text = track.title, track = track)
            }
        }
        return out.distinctBy { "${it.text}|${it.track?.id.orEmpty()}" }.take(10)
    }

    suspend fun search(query: String, filter: SearchFilter = SearchFilter.ALL): SearchResults {
        if (query.isBlank()) return SearchResults()
        val fields = buildMap<String, JsonElement> {
            put("query", JsonPrimitive(query))
            filter.params?.let { put("params", JsonPrimitive(it)) }
        }
        val data = post("search", extraFields = fields) ?: return SearchResults()

        var topResult: SearchRow? = null
        val rows = mutableListOf<SearchRow>()

        // Top result card shelf
        val card = collect(data, "musicCardShelfRenderer").firstOrNull()
        if (card != null) {
            topResult = parseTopResult(card)
        }

        // Responsive rows
        for (renderer in collect(data, "musicResponsiveListItemRenderer")) {
            val row = parseSearchRow(renderer, filter)
            if (row != null) {
                if (topResult == null && filter == SearchFilter.ALL) topResult = row
                else rows += row
            }
        }
        return SearchResults(topResult = topResult, rows = rows)
    }

    suspend fun getAlbum(albumId: String): AlbumPageData? {
        val data = post("browse", extraFields = mapOf("browseId" to JsonPrimitive(albumId))) ?: return null
        val header = collect(data, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: collect(data, "musicDetailHeaderRenderer").firstOrNull()
            ?: return null
        val title = header.obj("title")?.runsText().orEmpty()
        val subtitleRuns = header.obj("subtitle")?.runsList().orEmpty()
        val artistRun = header.obj("straplineTextOne")?.runsList()?.firstOrNull()
            ?: subtitleRuns.firstOrNull { it.obj("navigationEndpoint") != null }
        val artist = artistRun?.str("text") ?: header.obj("straplineTextOne")?.runsText().orEmpty()
        val artistId = artistRun?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
        val artwork = bestThumb(header.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
            ?: header.obj("thumbnail")?.obj("croppedSquareThumbnailRenderer")?.obj("thumbnail"))
        val year = subtitleRuns.mapNotNull { it.str("text") }.firstOrNull { it.matches(Regex("\\d{4}")) }

        val tracks = collect(data, "musicResponsiveListItemRenderer").mapNotNull { row ->
            parseListTrack(row, fallbackArtist = artist, fallbackAlbum = title, fallbackAlbumId = albumId, fallbackArt = artwork)
        }
        return AlbumPageData(
            id = albumId,
            title = title,
            artist = artist.ifBlank { "Unknown artist" },
            artistId = artistId,
            artwork = artwork,
            year = year,
            subtitle = header.obj("secondSubtitle")?.runsText().orEmpty(),
            tracks = tracks,
        )
    }

    suspend fun getPlaylist(playlistId: String): PlaylistPageData? {
        val browseId = if (playlistId.startsWith("VL") || playlistId.startsWith("MP")) playlistId else "VL$playlistId"
        val data = post("browse", extraFields = mapOf("browseId" to JsonPrimitive(browseId))) ?: return null
        val header = collect(data, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: collect(data, "musicDetailHeaderRenderer").firstOrNull()
            ?: collect(data, "musicEditablePlaylistDetailHeaderRenderer")?.firstOrNull()
                ?.obj("header")?.obj("musicResponsiveHeaderRenderer")
            ?: return null
        val title = header.obj("title")?.runsText().orEmpty()
        val author = header.obj("straplineTextOne")?.runsText()
            ?: header.obj("subtitle")?.runsList()?.getOrNull(2)?.str("text").orEmpty()
        val artwork = bestThumb(header.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
            ?: header.obj("thumbnail")?.obj("croppedSquareThumbnailRenderer")?.obj("thumbnail"))
        val description = header.obj("description")?.obj("musicDescriptionShelfRenderer")?.obj("description")?.runsText()
            ?: header.obj("description")?.runsText()
        val tracks = collect(data, "musicResponsiveListItemRenderer").mapNotNull { parseListTrack(it) }
        return PlaylistPageData(
            id = playlistId,
            title = title.ifBlank { "Playlist" },
            author = author,
            description = description,
            artwork = artwork.ifBlank { tracks.firstOrNull()?.artwork.orEmpty() },
            tracks = tracks,
        )
    }

    suspend fun getArtist(artistId: String): ArtistPageData? {
        val data = post("browse", extraFields = mapOf("browseId" to JsonPrimitive(artistId))) ?: return null
        val header = collect(data, "musicImmersiveHeaderRenderer").firstOrNull()
            ?: collect(data, "musicVisualHeaderRenderer").firstOrNull()
            ?: return null
        val name = header.obj("title")?.runsText().orEmpty()
        val artwork = ArtworkUrls.wide(bestThumb(header.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
            ?: header.obj("foregroundThumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")))
        val description = header.obj("description")?.runsText()
        val subscribers = header.obj("subscriptionButton")?.obj("subscribeButtonRenderer")
            ?.obj("subscriberCountText")?.runsText()

        val topSongs = collect(data, "musicShelfRenderer").firstOrNull()
            ?.arr("contents").orEmpty()
            .mapNotNull { it.obj("musicResponsiveListItemRenderer")?.let { row -> parseListTrack(row, fallbackArtist = name) } }

        val albums = mutableListOf<AlbumSummary>()
        val singles = mutableListOf<AlbumSummary>()
        val related = mutableListOf<ArtistSummary>()

        for (shelf in collect(data, "musicCarouselShelfRenderer")) {
            val heading = shelf.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")
                ?.obj("title")?.runsText()?.lowercase().orEmpty()
            for (item in shelf.arr("contents").orEmpty()) {
                val twoRow = item.obj("musicTwoRowItemRenderer") ?: continue
                when (val parsed = parseTwoRow(twoRow)) {
                    is HomeItem.AlbumItem -> {
                        if (heading.contains("single")) singles += parsed.album
                        else albums += parsed.album
                    }
                    is HomeItem.ArtistItem -> related += parsed.artist
                    else -> Unit
                }
            }
        }

        return ArtistPageData(
            id = artistId,
            name = name.ifBlank { "Artist" },
            artwork = artwork,
            description = description,
            subscribers = subscribers,
            topSongs = topSongs,
            albums = albums,
            singles = singles,
            relatedArtists = related,
        )
    }

    /** AutoPlay endless radio queue via YouTube Music's `next` endpoint on `RDAMVM<videoId>`. */
    suspend fun getRadioTracks(videoId: String): List<Track> {
        val data = post(
            "next",
            extraFields = mapOf(
                "videoId" to JsonPrimitive(videoId),
                "playlistId" to JsonPrimitive("RDAMVM$videoId"),
                "isAudioOnly" to JsonPrimitive(true),
            ),
        ) ?: return emptyList()

        return collect(data, "playlistPanelVideoRenderer").mapNotNull { r ->
            val id = r.str("videoId") ?: return@mapNotNull null
            if (id == videoId) return@mapNotNull null
            val title = r.obj("title")?.runsText()?.trim().orEmpty()
            val byline = r.obj("shortBylineText")?.runsList().orEmpty()
            val artist = byline.firstOrNull()?.str("text") ?: r.obj("longBylineText")?.runsText()?.substringBefore(" • ").orEmpty()
            val artistId = byline.firstOrNull()?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            val durText = r.obj("lengthText")?.runsText().orEmpty()
            Track(
                id = id,
                title = title,
                artist = artist.ifBlank { "Unknown artist" },
                artistId = artistId,
                artwork = bestThumb(r.obj("thumbnail")),
                durationSec = parseDurationSec(durText),
            )
        }
    }

    /** Fetches YouTube Music's own Lyrics tab (prefers ANDROID_MUSIC timed lyrics). */
    suspend fun getTrackLyrics(videoId: String): Pair<List<SyncedLyricLine>?, String?>? {
        val next = post("next", extraFields = mapOf("videoId" to JsonPrimitive(videoId))) ?: return null
        val browse = collect(next, "tabRenderer")
            .mapNotNull { it.obj("endpoint")?.obj("browseEndpoint") }
            .firstOrNull { ep ->
                val id = ep.str("browseId").orEmpty()
                val pageType = ep.obj("browseEndpointContextSupportedConfigs")
                    ?.obj("browseEndpointContextMusicConfig")?.str("pageType")
                pageType == "MUSIC_PAGE_TYPE_TRACK_LYRICS" || id.startsWith("MPLYt")
            } ?: return null

        val browseId = browse.str("browseId") ?: return null
        val params = browse.str("params")
        val fields = buildMap<String, JsonElement> {
            put("browseId", JsonPrimitive(browseId))
            params?.let { put("params", JsonPrimitive(it)) }
        }

        val mobile = post("browse", extraFields = fields, androidMusic = true)
        parseYtmLyrics(mobile)?.let { return it }
        return parseYtmLyrics(post("browse", extraFields = fields))
    }

    private fun parseYtmLyrics(page: JsonObject?): Pair<List<SyncedLyricLine>?, String?>? {
        if (page == null) return null
        val timed = collect(page, "timedLyricsModel").firstOrNull()
            ?.obj("lyricsData")?.arr("timedLyricsData")
        val lines = mutableListOf<SyncedLyricLine>()
        val plain = mutableListOf<String>()
        if (timed != null) {
            for (el in timed) {
                val row = el as? JsonObject ?: continue
                val txt = row.str("lyricLine")?.trim().orEmpty()
                if (txt.isEmpty()) continue
                plain += txt
                val cue = row.obj("cueRange")
                val startMs = cue?.str("startTimeMilliseconds")?.toLongOrNull() ?: continue
                val endMs = cue.str("endTimeMilliseconds")?.toLongOrNull()
                lines += SyncedLyricLine(
                    timeSec = startMs / 1000.0,
                    endSec = endMs?.takeIf { it > startMs }?.div(1000.0),
                    text = txt,
                )
            }
        }
        if (lines.isNotEmpty() && lines.any { it.timeSec > 0.0 }) {
            return lines.sortedBy { it.timeSec } to null
        }
        val desc = collect(page, "musicDescriptionShelfRenderer").firstOrNull()
            ?.obj("description")?.runsText()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: plain.joinToString("\n").takeIf { it.isNotBlank() }
        return if (desc != null) null to desc else null
    }

    /* ---------------- Parsers ---------------- */

    private fun parseCarousels(data: JsonObject): List<HomeShelf> {
        val shelves = mutableListOf<HomeShelf>()
        for (carousel in collect(data, "musicCarouselShelfRenderer")) {
            val title = carousel.obj("header")
                ?.obj("musicCarouselShelfBasicHeaderRenderer")
                ?.obj("title")?.runsText()?.trim().orEmpty()
            val items = mutableListOf<HomeItem>()
            for (content in carousel.arr("contents").orEmpty()) {
                val c = content as? JsonObject ?: continue
                c.obj("musicTwoRowItemRenderer")?.let { two ->
                    parseTwoRow(two)?.let { items += it }
                } ?: c.obj("musicResponsiveListItemRenderer")?.let { row ->
                    parseListTrack(row)?.let { items += HomeItem.TrackItem(it) }
                }
            }
            if (items.isNotEmpty()) {
                shelves += HomeShelf(title = title.ifBlank { "Recommended" }, items = items)
            }
        }
        return shelves
    }

    private fun parseTwoRow(r: JsonObject): HomeItem? {
        val title = r.obj("title")?.runsText()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val subtitle = r.obj("subtitle")?.runsText()?.trim().orEmpty()
        val art = bestThumb(r.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")?.obj("thumbnail"))
        val nav = r.obj("navigationEndpoint")
        val watch = nav?.obj("watchEndpoint")
        val videoId = watch?.str("videoId")
        val browse = nav?.obj("browseEndpoint")
        val browseId = browse?.str("browseId")
        val pageType = browse?.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.str("pageType")

        return when {
            videoId != null -> HomeItem.TrackItem(
                Track(
                    id = videoId,
                    title = title,
                    artist = subtitle.substringAfter(" • ").substringBefore(" • ").ifBlank { subtitle },
                    artwork = art,
                    explicit = isExplicit(r),
                ),
            )
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId?.startsWith("MPRE") == true -> {
                if (browseId == null) return null
                HomeItem.AlbumItem(AlbumSummary(id = browseId, title = title, artist = subtitle, artwork = art, subtitle = subtitle))
            }
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId?.startsWith("UC") == true -> {
                if (browseId == null) return null
                HomeItem.ArtistItem(ArtistSummary(id = browseId, name = title, artwork = art, subtitle = subtitle))
            }
            browseId != null -> HomeItem.PlaylistItem(
                PlaylistSummary(id = browseId, title = title, author = subtitle, artwork = art, subtitle = subtitle),
            )
            else -> null
        }
    }

    private fun parseTopResult(card: JsonObject): SearchRow? {
        val title = card.obj("title")?.runsText()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val subtitle = card.obj("subtitle")?.runsText()?.trim().orEmpty()
        val art = bestThumb(card.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail"))
        val nav = card.obj("title")?.runsList()?.firstOrNull()?.obj("navigationEndpoint")
            ?: card.obj("onTap")
        val videoId = nav?.obj("watchEndpoint")?.str("videoId")
        val browse = nav?.obj("browseEndpoint")
        val browseId = browse?.str("browseId")
        val pageType = browse?.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.str("pageType")

        return when {
            videoId != null -> SearchRow.SongRow(
                Track(
                    id = videoId,
                    title = title,
                    artist = subtitle.split(" • ").getOrNull(1) ?: subtitle,
                    artwork = art,
                    explicit = isExplicit(card),
                ),
            )
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId?.startsWith("UC") == true ->
                browseId?.let { SearchRow.ArtistRow(ArtistSummary(it, title, art, subtitle)) }
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId?.startsWith("MPRE") == true ->
                browseId?.let { SearchRow.AlbumRow(AlbumSummary(it, title, subtitle, art, subtitle = subtitle)) }
            browseId != null -> SearchRow.PlaylistRow(PlaylistSummary(browseId, title, subtitle, art, subtitle))
            else -> null
        }
    }

    private fun parseSearchRow(r: JsonObject, filter: SearchFilter): SearchRow? {
        val nav = r.obj("navigationEndpoint")
        val browse = nav?.obj("browseEndpoint")
        val browseId = browse?.str("browseId")
        val pageType = browse?.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.str("pageType")

        if (filter == SearchFilter.ARTISTS || pageType == "MUSIC_PAGE_TYPE_ARTIST") {
            val cols = r.arr("flexColumns").orEmpty()
            val name = flexText(cols, 0)
            if (browseId != null && name.isNotBlank()) {
                return SearchRow.ArtistRow(
                    ArtistSummary(
                        id = browseId,
                        name = name,
                        artwork = bestThumb(r.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")),
                        subtitle = flexText(cols, 1),
                    ),
                )
            }
        }
        if (filter == SearchFilter.ALBUMS || pageType == "MUSIC_PAGE_TYPE_ALBUM") {
            val cols = r.arr("flexColumns").orEmpty()
            val title = flexText(cols, 0)
            if (browseId != null && title.isNotBlank()) {
                return SearchRow.AlbumRow(
                    AlbumSummary(
                        id = browseId,
                        title = title,
                        artist = flexText(cols, 1),
                        artwork = bestThumb(r.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")),
                        subtitle = flexText(cols, 1),
                    ),
                )
            }
        }
        if (filter == SearchFilter.PLAYLISTS || pageType == "MUSIC_PAGE_TYPE_PLAYLIST") {
            val cols = r.arr("flexColumns").orEmpty()
            val title = flexText(cols, 0)
            if (browseId != null && title.isNotBlank()) {
                return SearchRow.PlaylistRow(
                    PlaylistSummary(
                        id = browseId,
                        title = title,
                        author = flexText(cols, 1),
                        artwork = bestThumb(r.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")),
                        subtitle = flexText(cols, 1),
                    ),
                )
            }
        }
        return parseListTrack(r)?.let { SearchRow.SongRow(it) }
    }

    private fun parseListTrack(
        r: JsonObject,
        fallbackArtist: String = "",
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackArt: String = "",
    ): Track? {
        val videoId = r.obj("playlistItemData")?.str("videoId")
            ?: r.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")
                ?.obj("content")?.obj("musicPlayButtonRenderer")
                ?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: flexRuns(r.arr("flexColumns"), 0)?.firstOrNull()
                ?.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: return null

        val cols = r.arr("flexColumns")
        val title = flexText(cols, 0).trim()
        if (title.isEmpty()) return null

        val metaRuns = flexRuns(cols, 1).orEmpty()
        val metaParts = metaRuns.joinToString("") { it.str("text").orEmpty() }
            .split(" • ").map { it.trim() }.filter { it.isNotEmpty() }

        val typeLabels = setOf("song", "video", "episode", "podcast")
        val filtered = if (metaParts.firstOrNull()?.lowercase() in typeLabels) metaParts.drop(1) else metaParts
        val artist = filtered.firstOrNull { !it.matches(Regex("\\d+:\\d+")) && !it.endsWith("plays") && !it.endsWith("views") }
            ?: fallbackArtist.ifBlank { "Unknown artist" }
        val artistId = metaRuns.firstOrNull {
            it.obj("navigationEndpoint")?.obj("browseEndpoint")
                ?.obj("browseEndpointContextSupportedConfigs")
                ?.obj("browseEndpointContextMusicConfig")?.str("pageType") == "MUSIC_PAGE_TYPE_ARTIST"
        }?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")

        val albumRun = metaRuns.firstOrNull {
            it.obj("navigationEndpoint")?.obj("browseEndpoint")
                ?.obj("browseEndpointContextSupportedConfigs")
                ?.obj("browseEndpointContextMusicConfig")?.str("pageType") == "MUSIC_PAGE_TYPE_ALBUM"
        }
        val durationStr = r.arr("fixedColumns")?.firstOrNull()
            ?.let { (it as? JsonObject)?.obj("musicResponsiveListItemFixedColumnRenderer")?.obj("text")?.runsText() }
            ?: filtered.lastOrNull { it.matches(Regex("\\d+:\\d+(:\\d+)?")) }.orEmpty()

        val art = bestThumb(r.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")).ifBlank { fallbackArt }

        return Track(
            id = videoId,
            title = title,
            artist = artist,
            artistId = artistId,
            album = albumRun?.str("text") ?: fallbackAlbum,
            albumId = albumRun?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId") ?: fallbackAlbumId,
            artwork = art,
            durationSec = parseDurationSec(durationStr),
            explicit = isExplicit(r),
            isVideo = metaParts.firstOrNull()?.equals("Video", ignoreCase = true) == true,
        )
    }

    private fun isExplicit(r: JsonObject): Boolean =
        collect(r, "musicInlineBadgeRenderer").any {
            it.obj("icon")?.str("iconType") == "MUSIC_EXPLICIT_BADGE"
        }

    private fun flexRuns(cols: List<JsonElement>?, idx: Int): List<JsonObject>? =
        (cols?.getOrNull(idx) as? JsonObject)
            ?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")?.runsList()

    private fun flexText(cols: List<JsonElement>?, idx: Int): String =
        flexRuns(cols, idx)?.joinToString("") { it.str("text").orEmpty() }.orEmpty()

    private fun bestThumb(thumbContainer: JsonObject?): String {
        val list = thumbContainer?.arr("thumbnails") ?: return ""
        val best = list.mapNotNull { it as? JsonObject }.maxByOrNull {
            (it["width"]?.jsonPrimitive?.intOrNull ?: 0) * (it["height"]?.jsonPrimitive?.intOrNull ?: 0)
        }
        return ArtworkUrls.upgrade(best?.str("url"), 544)
    }

    private fun parseDurationSec(raw: String): Int {
        val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    private fun collect(root: JsonElement?, targetKey: String, out: MutableList<JsonObject> = mutableListOf()): List<JsonObject> {
        when (root) {
            is JsonObject -> {
                root[targetKey]?.let { node ->
                    if (node is JsonObject) out += node
                }
                for (value in root.values) collect(value, targetKey, out)
            }
            is JsonArray -> {
                for (item in root) collect(item, targetKey, out)
            }
            else -> Unit
        }
        return out
    }

    private fun JsonElement.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.runsList(): List<JsonObject> = this.arr("runs")?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun JsonObject.runsText(): String =
        this.str("simpleText") ?: runsList().joinToString("") { it.str("text").orEmpty() }
}
