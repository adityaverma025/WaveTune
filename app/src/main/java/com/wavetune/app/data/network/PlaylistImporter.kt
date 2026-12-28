package com.wavetune.app.data.network

import com.wavetune.app.data.model.ImportPreview
import com.wavetune.app.data.model.ImportedSong
import com.wavetune.app.data.model.SearchFilter
import com.wavetune.app.data.model.SearchRow
import com.wavetune.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * Port of ByTune's `electron/spotify-web.ts` + `electron/apple-music-web.ts` + plain text list import.
 * No Spotify or Apple sign-in required — reads public embed/share pages and matches on YTM.
 */
object PlaylistImporter {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun parseInput(input: String): ImportPreview? = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return@withContext null

        // Spotify playlist link or URI
        val spotifyId = Regex("""(?:spotify:(?:user:[^:\s]+:)?playlist:|spotify\.com/(?:intl-[a-z-]+/)?playlist/)([A-Za-z0-9]{22})""")
            .find(trimmed)?.groupValues?.get(1)
        if (spotifyId != null) {
            return@withContext fetchSpotifyEmbed(spotifyId)
        }

        // Apple Music shared playlist link
        val appleMatch = Regex("""music\.apple\.com/([a-z]{2}/)?playlist/[^/]+/(pl\.(?:u-)?[A-Za-z0-9]{8,64})""", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (appleMatch != null) {
            val storefront = appleMatch.groupValues[1].trimEnd('/').ifEmpty { "us" }
            val id = appleMatch.groupValues[2]
            return@withContext fetchAppleMusicPage(storefront, id)
        }

        // Plain list: "Artist - Title" one per line
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val songs = lines.mapNotNull { line ->
            val parts = line.split(Regex("""\s[-–—]\s"""), limit = 2)
            if (parts.size == 2) ImportedSong(title = parts[1].trim(), artist = parts[0].trim())
            else ImportedSong(title = line, artist = "")
        }
        if (songs.isNotEmpty()) ImportPreview("Imported list", "Text", songs) else null
    }

    suspend fun matchOnYouTubeMusic(
        songs: List<ImportedSong>,
        onProgress: (matched: Int, total: Int) -> Unit = { _, _ -> },
    ): Pair<List<Track>, List<ImportedSong>> {
        val matched = mutableListOf<Track>()
        val missing = mutableListOf<ImportedSong>()
        songs.forEachIndexed { idx, song ->
            val query = listOf(song.artist, song.title).filter { it.isNotBlank() }.joinToString(" ")
            val res = runCatching { YtmClient.search(query, SearchFilter.SONGS) }.getOrNull()
            val top = (res?.topResult as? SearchRow.SongRow)?.track
                ?: res?.rows?.filterIsInstance<SearchRow.SongRow>()?.firstOrNull()?.track
            if (top != null) matched += top else missing += song
            onProgress(idx + 1, songs.size)
        }
        return matched to missing
    }

    private fun fetchSpotifyEmbed(id: String): ImportPreview? {
        val req = Request.Builder()
            .url("https://open.spotify.com/embed/playlist/$id")
            .header("User-Agent", HttpClients.DESKTOP_UA)
            .build()
        return runCatching {
            HttpClients.shared.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val html = res.body?.string() ?: return@use null
                val jsonText = Regex("""<script id="__NEXT_DATA__" type="application/json">([\s\S]*?)</script>""")
                    .find(html)?.groupValues?.get(1) ?: return@use null
                val entity = json.parseToJsonElement(jsonText).jsonObject["props"]?.jsonObject
                    ?.get("pageProps")?.jsonObject?.get("state")?.jsonObject
                    ?.get("data")?.jsonObject?.get("entity")?.jsonObject ?: return@use null
                val name = entity["name"]?.jsonPrimitive?.contentOrNull
                    ?: entity["title"]?.jsonPrimitive?.contentOrNull ?: "Spotify playlist"
                val songs = entity["trackList"]?.jsonArray?.mapNotNull { el ->
                    val t = el as? JsonObject ?: return@mapNotNull null
                    val title = t["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (title.isEmpty()) return@mapNotNull null
                    val artist = t["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val durMs = t["duration"]?.jsonPrimitive?.intOrNull ?: 0
                    ImportedSong(title = title, artist = artist, durationSec = durMs / 1000)
                }.orEmpty()
                if (songs.isEmpty()) null else ImportPreview(name, "Spotify", songs)
            }
        }.getOrNull()
    }

    private fun fetchAppleMusicPage(storefront: String, id: String): ImportPreview? {
        val req = Request.Builder()
            .url("https://music.apple.com/$storefront/playlist/p/$id")
            .header("User-Agent", HttpClients.DESKTOP_UA)
            .build()
        return runCatching {
            HttpClients.shared.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val html = res.body?.string() ?: return@use null
                val jsonText = Regex("""<script type="application/json" id="serialized-server-data">([\s\S]*?)</script>""")
                    .find(html)?.groupValues?.get(1) ?: return@use null
                val page = json.parseToJsonElement(jsonText).jsonObject["data"]?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("data")?.jsonObject ?: return@use null
                val sections = page["sections"]?.jsonArray.orEmpty()
                val header = sections.firstOrNull {
                    (it as? JsonObject)?.get("itemKind")?.jsonPrimitive?.contentOrNull == "containerDetailHeaderLockup"
                }?.jsonObject?.get("items")?.jsonArray?.firstOrNull()?.jsonObject
                val name = header?.get("title")?.jsonPrimitive?.contentOrNull ?: "Apple Music playlist"
                val trackSection = sections.firstOrNull {
                    (it as? JsonObject)?.get("itemKind")?.jsonPrimitive?.contentOrNull == "trackLockup"
                }?.jsonObject?.get("items")?.jsonArray.orEmpty()
                val songs = trackSection.mapNotNull { el ->
                    val row = el as? JsonObject ?: return@mapNotNull null
                    val title = row["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (title.isEmpty()) return@mapNotNull null
                    val artists = row["subtitleLinks"]?.jsonArray?.mapNotNull {
                        (it as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull
                    }?.joinToString(", ").orEmpty().ifBlank { row["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty() }
                    val durMs = row["duration"]?.jsonPrimitive?.intOrNull ?: 0
                    ImportedSong(title = title, artist = artists, durationSec = durMs / 1000)
                }
                if (songs.isEmpty()) null else ImportPreview(name, "Apple Music", songs)
            }
        }.getOrNull()
    }
}
