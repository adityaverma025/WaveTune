package com.wavetune.app.data.network

import android.util.Base64
import com.wavetune.app.data.model.LyricsResult
import com.wavetune.app.data.model.SyncedLyricLine
import com.wavetune.app.data.model.SyncedLyricWord
import com.wavetune.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Full concurrent multi-source lyrics engine ported from ByTune's `electron/lyrics.ts`.
 * Sources raced:
 *   lrc.red (via BiniLyrics ISRC) · BetterLyrics (TTML) · Portato (QQ karaoke) ·
 *   LyricsPlus (6 mirrors) · Unison · YouTube Music timed lyrics · KuGou · LRCLIB ·
 *   Musixmatch · Genius (plain fallback).
 * Priority: word-synced > line-synced > plain text (ties broken by provider priority).
 */
object LyricsRepository {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cache = ConcurrentHashMap<String, LyricsResult>()
    @Volatile private var musixmatchToken: String? = null
    @Volatile private var musixmatchBlocked = false

    private val lyricsPlusMirrors = listOf(
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus-seven.vercel.app",
        "https://lyrics-plus-backend.vercel.app",
    )

    private val providerRank = mapOf(
        "lrc.red" to 100,
        "BetterLyrics" to 90,
        "Portato" to 85,
        "LyricsPlus" to 80,
        "Unison" to 75,
        "YouTube Music" to 70,
        "KuGou" to 65,
        "LRCLIB" to 60,
        "Musixmatch" to 55,
        "Genius" to 10,
    )

    suspend fun fetchLyrics(track: Track): LyricsResult? {
        cache[track.id]?.let { return it }
        val title = cleanQueryTitle(track.title)
        val artist = cleanArtist(track.artist)
        val dur = track.durationSec

        val isrc = runCatching { fetchBiniIsrc(title, artist) }.getOrNull()

        val candidates = coroutineScope {
            val lrcRed = async { isrc?.let { fetchLrcRed(it) } }
            val bl = async { fetchBetterLyrics(title, artist, track.album, dur) }
            val portato = async { fetchPortato(title, artist, dur) }
            val lp = async { fetchLyricsPlus(title, artist, track.album, dur, isrc) }
            val unison = async { fetchUnison(title, artist, dur) }
            val ytm = async { if (!track.isLocal) fetchYtmLyrics(track.id) else null }
            val kugou = async { fetchKuGou(title, artist, dur) }
            val lrclib = async { fetchLrclib(title, artist, track.album, dur) }
            val mx = async { fetchMusixmatch(title, artist, dur) }
            listOfNotNull(
                lrcRed.await(), bl.await(), portato.await(), lp.await(),
                unison.await(), ytm.await(), kugou.await(), lrclib.await(), mx.await(),
            )
        }

        val bestTimedOrPlain = candidates.maxByOrNull { result ->
            val tier = when {
                result.wordSynced && result.lines.isNotEmpty() -> 3_000
                result.lines.isNotEmpty() -> 2_000
                !result.plainText.isNullOrBlank() -> 1_000
                else -> 0
            }
            tier + (providerRank[result.source] ?: 0)
        }

        val finalResult = bestTimedOrPlain ?: runCatching { fetchGenius(title, artist) }.getOrNull()
        if (finalResult != null) cache[track.id] = finalResult
        return finalResult
    }

    private suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val b = Request.Builder()
                    .url(url)
                    .header("User-Agent", HttpClients.LYRICS_UA)
                    .header("Accept", "application/json, text/plain, */*")
                headers.forEach { (k, v) -> b.header(k, v) }
                HttpClients.lyrics.newCall(b.build()).execute().use { res ->
                    if (res.isSuccessful) res.body?.string() else null
                }
            }.getOrNull()
        }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private suspend fun fetchBiniIsrc(title: String, artist: String): String? {
        val raw = getText("https://lyrics-api.binimum.org/?title=${enc(title)}&artist=${enc(artist)}") ?: return null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["isrc"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length >= 10 }
        }.getOrNull()
    }

    private suspend fun fetchLrcRed(isrc: String): LyricsResult? {
        val ttml = getText("https://lrc.red/s/${enc(isrc)}.ttml") ?: return null
        return parseTtml(ttml, "lrc.red")
    }

    private suspend fun fetchBetterLyrics(title: String, artist: String, album: String?, durationSec: Int): LyricsResult? {
        val url = buildString {
            append("https://lyrics-api.boidu.dev/getLyrics?s=${enc(title)}&a=${enc(artist)}")
            if (!album.isNullOrBlank()) append("&al=${enc(album)}")
            if (durationSec > 0) append("&d=$durationSec")
        }
        val raw = getText(url) ?: return null
        val ttml = runCatching { json.parseToJsonElement(raw).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: return null
        return parseTtml(ttml, "BetterLyrics")
    }

    private suspend fun fetchPortato(title: String, artist: String, durationSec: Int): LyricsResult? {
        val url = buildString {
            append("https://lyrics-api.boidu.dev/qq/getLyrics?s=${enc(title)}&a=${enc(artist)}")
            if (durationSec > 0) append("&d=$durationSec")
        }
        val raw = getText(url) ?: return null
        val ttml = runCatching { json.parseToJsonElement(raw).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        if (!ttml.isNullOrBlank()) return parseTtml(ttml, "Portato")
        val lrc = runCatching { json.parseToJsonElement(raw).jsonObject["lyrics"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return lrc?.let { parseLrcResult(it, "Portato") }
    }

    private suspend fun fetchUnison(title: String, artist: String, durationSec: Int): LyricsResult? {
        val url = buildString {
            append("https://unison.boidu.dev/lyrics?title=${enc(title)}&artist=${enc(artist)}")
            if (durationSec > 0) append("&duration=$durationSec")
        }
        val raw = getText(url) ?: return null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["ttml"]?.jsonPrimitive?.contentOrNull?.let { return parseTtml(it, "Unison") }
            obj["lrc"]?.jsonPrimitive?.contentOrNull?.let { return parseLrcResult(it, "Unison") }
            obj["lyrics"]?.jsonPrimitive?.contentOrNull?.let { return parseLrcResult(it, "Unison") }
            null
        }.getOrNull()
    }

    private suspend fun fetchLyricsPlus(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int,
        isrc: String?,
    ): LyricsResult? {
        for (mirror in lyricsPlusMirrors) {
            val url = buildString {
                append("$mirror/v2/lyrics/get?title=${enc(title)}&artist=${enc(artist)}")
                if (!album.isNullOrBlank()) append("&album=${enc(album)}")
                if (durationSec > 0) append("&duration=$durationSec")
                if (!isrc.isNullOrBlank()) append("&isrc=${enc(isrc)}")
            }
            val raw = getText(url) ?: continue
            val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: continue
            val arr = parsed["lyrics"]?.jsonArray ?: continue
            val lines = mutableListOf<SyncedLyricLine>()
            var hasWords = false
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val startMs = obj["time"]?.jsonPrimitive?.doubleOrNull ?: continue
                val durMs = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty()) continue
                val words = obj["syllabus"]?.jsonArray?.mapNotNull { wEl ->
                    val w = wEl as? JsonObject ?: return@mapNotNull null
                    val wt = w["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val ws = w["time"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val wd = w["duration"]?.jsonPrimitive?.doubleOrNull ?: 200.0
                    SyncedLyricWord(wt, ws / 1000.0, (ws + wd) / 1000.0)
                }.orEmpty()
                if (words.isNotEmpty()) hasWords = true
                lines += SyncedLyricLine(startMs / 1000.0, if (durMs > 0) (startMs + durMs) / 1000.0 else null, text, words)
            }
            if (lines.isNotEmpty()) {
                return LyricsResult("LyricsPlus", wordSynced = hasWords, lines = lines.sortedBy { it.timeSec })
            }
        }
        return null
    }

    private suspend fun fetchKuGou(title: String, artist: String, durationSec: Int): LyricsResult? {
        val durMs = (durationSec.coerceAtLeast(1)) * 1000
        val searchRaw = getText("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${enc("$artist $title")}&duration=$durMs")
            ?: return null
        val cand = runCatching {
            json.parseToJsonElement(searchRaw).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
        }.getOrNull() ?: return null
        val id = cand["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val key = cand["accesskey"]?.jsonPrimitive?.contentOrNull ?: return null
        val dlRaw = getText("https://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$key&fmt=lrc&charset=utf8")
            ?: return null
        val b64 = runCatching { json.parseToJsonElement(dlRaw).jsonObject["content"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            ?: return null
        val lrc = runCatching { String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull() ?: return null
        return parseLrcResult(lrc, "KuGou")
    }

    private suspend fun fetchLrclib(title: String, artist: String, album: String?, durationSec: Int): LyricsResult? {
        val directUrl = buildString {
            append("https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}")
            if (!album.isNullOrBlank()) append("&album_name=${enc(album)}")
            if (durationSec > 0) append("&duration=$durationSec")
        }
        val directRaw = getText(directUrl)
        val obj = if (!directRaw.isNullOrBlank()) {
            runCatching { json.parseToJsonElement(directRaw).jsonObject }.getOrNull()
        } else {
            val searchRaw = getText("https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}")
            runCatching {
                val arr = json.parseToJsonElement(searchRaw ?: return null).jsonArray.mapNotNull { it as? JsonObject }
                arr.filter { c ->
                    val d = c["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    durationSec <= 0 || d <= 0 || abs(d - durationSec) <= maxOf(12.0, durationSec * 0.08)
                }.firstOrNull { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() } ?: arr.firstOrNull()
            }.getOrNull()
        } ?: return null

        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
        if (!synced.isNullOrBlank()) {
            parseLrcResult(synced, "LRCLIB", plain)?.let { return it }
        }
        return if (!plain.isNullOrBlank()) LyricsResult("LRCLIB", plainText = plain) else null
    }

    private suspend fun fetchMusixmatch(title: String, artist: String, durationSec: Int): LyricsResult? {
        if (musixmatchBlocked) return null
        val headers = mapOf("User-Agent" to HttpClients.DESKTOP_UA, "Cookie" to "x-mxm-token-guid=")
        val token = musixmatchToken ?: runCatching {
            val raw = getText("https://apic.musixmatch.com/ws/1.1/token.get?app_id=web-desktop-app-v1.0", headers)
            if (raw == null) {
                musixmatchBlocked = true
                return@runCatching null
            }
            val msg = json.parseToJsonElement(raw).jsonObject["message"]?.jsonObject
            val code = msg?.get("header")?.jsonObject?.get("status_code")?.jsonPrimitive?.contentOrNull
            if (code != "200") {
                musixmatchBlocked = true
                return@runCatching null
            }
            msg["body"]?.jsonObject?.get("user_token")?.jsonPrimitive?.contentOrNull?.also { musixmatchToken = it }
        }.getOrNull() ?: return null

        val durParam = if (durationSec > 0) "&q_duration=$durationSec&s_track_rating=desc" else ""
        val raw = getText(
            "https://apic.musixmatch.com/ws/1.1/macro.subtitles.get?app_id=web-desktop-app-v1.0&usertoken=${enc(token)}&q_track=${enc(title)}&q_artist=${enc(artist)}$durParam",
            headers,
        ) ?: return null

        return runCatching {
            val calls = json.parseToJsonElement(raw).jsonObject["message"]?.jsonObject
                ?.get("body")?.jsonObject?.get("macro_calls")?.jsonObject ?: return@runCatching null
            val subBody = calls["track.subtitles.get"]?.jsonObject?.get("message")?.jsonObject
                ?.get("body")?.jsonObject?.get("subtitle_list")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("subtitle")?.jsonObject?.get("subtitle_body")?.jsonPrimitive?.contentOrNull
            if (!subBody.isNullOrBlank()) {
                return@runCatching parseLrcResult(subBody, "Musixmatch")
            }
            val plain = calls["track.lyrics.get"]?.jsonObject?.get("message")?.jsonObject
                ?.get("body")?.jsonObject?.get("lyrics")?.jsonObject
                ?.get("lyrics_body")?.jsonPrimitive?.contentOrNull
                ?.substringBefore("*******")
                ?.trim()
            if (!plain.isNullOrBlank()) LyricsResult("Musixmatch", plainText = plain) else null
        }.getOrNull()
    }

    private suspend fun fetchGenius(title: String, artist: String): LyricsResult? {
        val searchRaw = getText(
            "https://genius.com/api/search/multi?q=${enc("$artist $title")}",
            mapOf("User-Agent" to HttpClients.DESKTOP_UA),
        ) ?: return null
        val path = runCatching {
            val sections = json.parseToJsonElement(searchRaw).jsonObject["response"]?.jsonObject
                ?.get("sections")?.jsonArray.orEmpty()
            sections.firstOrNull { (it as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull == "song" }
                ?.jsonObject?.get("hits")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("result")?.jsonObject?.get("path")?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null

        val html = getText("https://genius.com$path", mapOf("User-Agent" to HttpClients.DESKTOP_UA)) ?: return null
        val containerRegex = Regex("""data-lyrics-container="true"[^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE)
        val joined = containerRegex.findAll(html).joinToString("\n") { m ->
            m.groupValues[1]
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), "")
        }
        val clean = decodeEntities(joined).lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        return if (clean.length > 40) LyricsResult("Genius", plainText = clean) else null
    }

    private suspend fun fetchYtmLyrics(videoId: String): LyricsResult? {
        val pair = YtmClient.getTrackLyrics(videoId) ?: return null
        val (synced, plain) = pair
        return when {
            !synced.isNullOrEmpty() -> LyricsResult("YouTube Music", wordSynced = false, lines = synced)
            !plain.isNullOrBlank() -> LyricsResult("YouTube Music", plainText = plain)
            else -> null
        }
    }

    private fun parseLrcResult(lrc: String, source: String, plainFallback: String? = null): LyricsResult? {
        val lineRegex = Regex("""^\[(\d+):(\d+)[.:](\d+)](.*)$""")
        val wordRegex = Regex("""<(\d+):(\d+)[.:](\d+)>([^<]*)""")
        val lines = mutableListOf<SyncedLyricLine>()
        var wordSynced = false

        for (rawLine in lrc.lines()) {
            val match = lineRegex.find(rawLine.trim()) ?: continue
            val timeSec = stampToSec(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            val body = match.groupValues[4]
            val wmList = wordRegex.findAll(body).toList()
            if (wmList.isNotEmpty()) {
                wordSynced = true
                val words = wmList.mapIndexed { idx, wm ->
                    val ws = stampToSec(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
                    val nextStart = wmList.getOrNull(idx + 1)?.let {
                        stampToSec(it.groupValues[1], it.groupValues[2], it.groupValues[3])
                    } ?: (ws + 0.5)
                    SyncedLyricWord(wm.groupValues[4], ws, maxOf(ws + 0.08, nextStart))
                }
                val cleanText = words.joinToString("") { it.text }.trim()
                if (cleanText.isNotEmpty()) lines += SyncedLyricLine(timeSec, words.last().endSec, cleanText, words)
            } else {
                val cleanText = body.trim()
                if (cleanText.isNotEmpty()) lines += SyncedLyricLine(timeSec, null, cleanText)
            }
        }
        val sorted = lines.sortedBy { it.timeSec }
        return if (sorted.any { it.timeSec > 0.0 }) {
            LyricsResult(source, wordSynced = wordSynced, lines = sorted, plainText = plainFallback)
        } else null
    }

    private fun parseTtml(ttml: String, source: String): LyricsResult? {
        val pRegex = Regex("""<p[^>]*begin="([^"]+)"[^>]*end="([^"]+)"[^>]*>([\s\S]*?)</p>""", RegexOption.IGNORE_CASE)
        val spanRegex = Regex("""<span[^>]*begin="([^"]+)"[^>]*end="([^"]+)"[^>]*>([\s\S]*?)</span>""", RegexOption.IGNORE_CASE)
        val lines = mutableListOf<SyncedLyricLine>()
        var hasWords = false

        for (m in pRegex.findAll(ttml)) {
            val start = parseTtmlTime(m.groupValues[1]) ?: continue
            val end = parseTtmlTime(m.groupValues[2])
            val inner = m.groupValues[3]
            val words = spanRegex.findAll(inner).mapNotNull { sm ->
                val ws = parseTtmlTime(sm.groupValues[1]) ?: return@mapNotNull null
                val we = parseTtmlTime(sm.groupValues[2]) ?: (ws + 0.3)
                val wt = decodeEntities(sm.groupValues[3].replace(Regex("<[^>]+>"), ""))
                if (wt.isBlank()) null else SyncedLyricWord(wt, ws, we)
            }.toList()
            if (words.isNotEmpty()) hasWords = true
            val text = decodeEntities(inner.replace(Regex("<[^>]+>"), " ")).replace(Regex("\\s+"), " ").trim()
            if (text.isNotEmpty()) lines += SyncedLyricLine(start, end, text, words)
        }
        return if (lines.isNotEmpty()) LyricsResult(source, wordSynced = hasWords, lines = lines.sortedBy { it.timeSec }) else null
    }

    private fun parseTtmlTime(raw: String): Double? {
        val s = raw.trim()
        if (s.endsWith("ms")) return s.dropLast(2).toDoubleOrNull()?.div(1000.0)
        if (s.endsWith("s")) return s.dropLast(1).toDoubleOrNull()
        val parts = s.split(":")
        return when (parts.size) {
            3 -> (parts[0].toDoubleOrNull() ?: 0.0) * 3600 + (parts[1].toDoubleOrNull() ?: 0.0) * 60 + (parts[2].toDoubleOrNull() ?: 0.0)
            2 -> (parts[0].toDoubleOrNull() ?: 0.0) * 60 + (parts[1].toDoubleOrNull() ?: 0.0)
            else -> s.toDoubleOrNull()
        }
    }

    private fun stampToSec(min: String, sec: String, frac: String): Double {
        val m = min.toInt()
        val s = sec.toInt()
        val ms = frac.padEnd(3, '0').take(3).toInt()
        return m * 60.0 + s + ms / 1000.0
    }

    private fun decodeEntities(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&amp;", "&").replace("&#x27;", "'")

    private fun cleanArtist(artist: String): String =
        artist.replace(Regex("\\s+-\\s+Topic\\s*$", RegexOption.IGNORE_CASE), "").trim()

    private fun cleanQueryTitle(title: String): String {
        val base = title
            .replace(Regex("\\((official\\s+)?(music\\s+)?(lyric[s]?\\s+)?(video|audio|visualizer?|mv)\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[(official\\s+)?(music\\s+)?(lyric[s]?\\s+)?(video|audio|hd|4k)]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return base.ifEmpty { title.trim() }
    }
}
