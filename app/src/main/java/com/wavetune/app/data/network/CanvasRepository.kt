package com.wavetune.app.data.network

import android.util.LruCache
import com.wavetune.app.data.model.CanvasHit
import com.wavetune.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

/**
 * Animated looping video artwork (Canvas) ported from ByTune's `electron/canvas.ts`.
 * Checks Tidal embed video covers and the ViviMusic community manifest, with match verification
 * and LRU-64 caching (including negative misses).
 */
object CanvasRepository {
    private const val COMMUNITY_MANIFEST = "https://vivimusicanvas.mkmdevilmi.workers.dev/canvas.json"
    private const val TIDAL_SEARCH = "https://api.tidal.com/v1/search"
    private const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = LruCache<String, CanvasHit>(64)
    private val missed = mutableSetOf<String>()

    private data class CommunityEntry(val song: String, val artist: String, val url: String)
    @Volatile private var communityEntries: List<CommunityEntry> = emptyList()
    @Volatile private var communityFetchedAtMs = 0L

    suspend fun findCanvas(track: Track): CanvasHit? {
        if (track.isLocal) return null
        val key = "${track.artist.lowercase()}|${track.title.lowercase()}"
        cache.get(key)?.let { return it }
        if (key in missed) return null

        val hit = withContext(Dispatchers.IO) {
            findTidal(track.title, track.artist) ?: findCommunity(track.title, track.artist)
        }
        if (hit != null) cache.put(key, hit) else missed.add(key)
        return hit
    }

    private fun findTidal(title: String, artist: String): CanvasHit? {
        val wantTitle = norm(title)
        val wantArtist = norm(artist.substringBefore(",").substringBefore("&"))
        val q = URLEncoder.encode("$wantArtist $wantTitle", "UTF-8")
        val req = Request.Builder()
            .url("$TIDAL_SEARCH?query=$q&limit=8&types=TRACKS&countryCode=US")
            .header("X-Tidal-Token", TIDAL_TOKEN)
            .header("User-Agent", HttpClients.DESKTOP_UA)
            .build()
        return runCatching {
            HttpClients.lyrics.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val items = json.parseToJsonElement(res.body?.string() ?: return@use null)
                    .jsonObject["tracks"]?.jsonObject?.get("items")?.jsonArray ?: return@use null
                for (el in items) {
                    val obj = el as? JsonObject ?: continue
                    val gotTitle = norm(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val gotArtist = norm(obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty())
                    if (gotTitle != wantTitle || (!gotArtist.contains(wantArtist) && !wantArtist.contains(gotArtist))) continue
                    val coverId = obj["album"]?.jsonObject?.get("videoCover")?.jsonPrimitive?.contentOrNull ?: continue
                    val parts = coverId.split("-")
                    if (parts.size == 5) {
                        return@use CanvasHit("https://resources.tidal.com/videos/${parts.joinToString("/")}/1280x1280.mp4", "Tidal")
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun findCommunity(title: String, artist: String): CanvasHit? {
        val now = System.currentTimeMillis()
        if (communityEntries.isEmpty() || now - communityFetchedAtMs > 30 * 60_000L) {
            communityFetchedAtMs = now
            runCatching {
                val req = Request.Builder().url(COMMUNITY_MANIFEST).header("User-Agent", HttpClients.DESKTOP_UA).build()
                HttpClients.lyrics.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val arr = json.parseToJsonElement(res.body?.string() ?: return@use).jsonArray
                    communityEntries = arr.mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        val s = o["song"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val a = o["artist"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val u = o["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (s.isNotBlank() && a.isNotBlank() && u.startsWith("https://")) CommunityEntry(s, a, u) else null
                    }
                }
            }
        }
        val wt = norm(title)
        val wa = norm(artist)
        val hit = communityEntries.firstOrNull { e ->
            val s = norm(e.song); val a = norm(e.artist)
            s.isNotEmpty() && a.isNotEmpty() && (wt.contains(s) || s.contains(wt)) && (wa.contains(a) || a.contains(wa))
        }
        return hit?.let { CanvasHit(it.url, "Community") }
    }

    private fun norm(s: String): String = s.lowercase()
        .replace(Regex("""\(.*?\)|\[.*?]"""), " ")
        .replace(Regex("""\b(feat|ft|featuring|official|video|audio|lyrics)\b.*"""), "")
        .replace(Regex("""[^a-z0-9 ]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}
