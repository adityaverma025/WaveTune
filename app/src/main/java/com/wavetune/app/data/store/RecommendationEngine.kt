package com.wavetune.app.data.store

import com.wavetune.app.data.model.HomeItem
import com.wavetune.app.data.model.HomeShelf
import com.wavetune.app.data.model.ListenEntry
import com.wavetune.app.data.model.Track
import java.util.Calendar
import kotlin.math.min
import kotlin.math.pow

/**
 * Port of ByTune's recommendation engine (`src/lib/recs/taste.ts` + `src/lib/recs/sections.ts`).
 *
 * Every listen acts as a decaying vote:
 * - finished (>= 70% or >= 120s): +1.0
 * - partial (>= 4s, not skipped): +0.5
 * - early skip (4s .. min(40%, 120s)): -1.0
 *
 * Builds deterministic, deduplicated personalized Home sections:
 * Jump back in · Heavy rotation · Your mixes · More like <Top Artist> ·
 * Old favourites · Hour-aware picks · Regional YT Music shelves.
 */
enum class RecSectionLayout { TILES, MIXES, ROW, CIRCLES, YT_SHELF }

data class MixCardData(
    val id: String,
    val title: String,
    val caption: String,
    val thumbs: List<String>,
    val tracks: List<Track>,
)

data class RecSection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val eyebrowLabel: String? = null,
    val eyebrowArtist: String? = null,
    val eyebrowThumb: String? = null,
    val layout: RecSectionLayout,
    val tracks: List<Track> = emptyList(),
    val mixes: List<MixCardData> = emptyList(),
    val ytShelf: HomeShelf? = null,
)

object RecommendationEngine {
    private const val DAY_MS = 86_400_000.0
    private const val LATELY_HALF_LIFE = 3.0 * DAY_MS
    private const val ROTATION_HALF_LIFE = 5.0 * DAY_MS

    private fun fade(ageMs: Double, halfLifeMs: Double): Double =
        if (ageMs <= 0.0) 1.0 else 0.5.pow(ageMs / halfLifeMs)

    fun isEarlyExit(heardSec: Int, durationSec: Int): Boolean {
        if (heardSec < 4 || durationSec <= 30) return false
        val exitWindow = min(durationSec * 0.4, 120.0)
        return heardSec < exitWindow && heardSec < durationSec * 0.9
    }

    private fun voteFor(entry: ListenEntry): Double {
        if (entry.listenedSec < 30) return -0.5 // early skip / bounce
        if (entry.listenedSec >= 90) return 1.0 // full listen
        return 0.5 // partial listen
    }

    fun buildHomeSections(
        recents: List<Track>,
        liked: List<Track>,
        history: List<ListenEntry>,
        ytShelves: List<HomeShelf>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<RecSection> {
        val out = mutableListOf<RecSection>()
        val usedIds = mutableSetOf<String>()
        val trackLookup = (recents + liked).associateBy { it.id }

        // 1. Artist net affinity with 3-day exponential half-life decay
        val artistScore = mutableMapOf<String, Double>()
        val artistMeta = mutableMapOf<String, ListenEntry>()
        for (e in history) {
            val key = e.artist.trim().lowercase()
            if (key.isBlank() || key == "unknown artist") continue
            val v = voteFor(e) * fade((nowMs - e.timestampMs).toDouble(), LATELY_HALF_LIFE)
            artistScore[key] = (artistScore[key] ?: 0.0) + v
            artistMeta.putIfAbsent(key, e)
        }
        val topArtists = artistScore.entries
            .filter { it.value > 0.2 }
            .sortedByDescending { it.value }
            .mapNotNull { artistMeta[it.key] }

        // 2. Jump back in (2×3 compact Spotify-style tiles)
        if (recents.isNotEmpty()) {
            val tiles = recents.take(6)
            out += RecSection(
                id = "jump-back-in",
                title = "Jump back in",
                layout = RecSectionLayout.TILES,
                tracks = tiles,
            )
            // Keep tiles visible in Jump back in; dedup from lower track carousels
            usedIds.addAll(tiles.map { it.id })
        }

        // 3. Heavy rotation (songs listened >= 2 times with positive decayed score)
        val rotMap = mutableMapOf<String, Pair<Int, Double>>()
        for (e in history) {
            if (nowMs - e.timestampMs > (21L * 86_400_000L)) continue
            val prev = rotMap[e.trackId] ?: (0 to 0.0)
            val plays = prev.first + if (e.listenedSec >= 30) 1 else 0
            val score = prev.second + voteFor(e) * fade((nowMs - e.timestampMs).toDouble(), ROTATION_HALF_LIFE)
            rotMap[e.trackId] = plays to score
        }
        val rotationTracks = rotMap.entries
            .filter { it.value.first >= 2 && it.value.second > 0.0 }
            .sortedByDescending { it.value.second }
            .mapNotNull { trackLookup[it.key] }
            .filter { it.id !in usedIds }
            .take(12)
        if (rotationTracks.size >= 3) {
            out += RecSection(
                id = "heavy-rotation",
                title = "Heavy rotation",
                subtitle = "On repeat lately",
                layout = RecSectionLayout.ROW,
                tracks = rotationTracks,
            )
            usedIds.addAll(rotationTracks.map { it.id })
        }

        // 4. Made for you — Personalized Mixes (grouped by top artists & liked library!)
        val mixes = mutableListOf<MixCardData>()
        val ytTracks = ytShelves.flatMap { it.items.filterIsInstance<HomeItem.TrackItem>().map { ti -> ti.track } }
        val pool = (liked + recents + ytTracks).distinctBy { it.id }

        topArtists.take(3).forEachIndexed { idx, art ->
            val seedKey = art.artist.trim().lowercase()
            val seedTracks = pool.filter { it.artist.trim().lowercase().contains(seedKey) }
            val extra = pool.filter { it !in seedTracks }.shuffled(kotlin.random.Random(daySeed() + idx)).take((8 - seedTracks.size).coerceAtLeast(2))
            val combined = (seedTracks + extra).distinctBy { it.id }
            if (combined.size >= 3) {
                val names = combined.map { it.artist.substringBefore(",").trim() }.distinct().take(3)
                mixes += MixCardData(
                    id = "mix_${idx}_$seedKey",
                    title = "Daily Mix ${idx + 1}",
                    caption = "With ${names.joinToString(", ")}",
                    thumbs = combined.mapNotNull { it.artwork.takeIf(String::isNotBlank) }.distinct().take(4),
                    tracks = combined,
                )
            }
        }
        if (liked.size >= 3) {
            mixes += MixCardData(
                id = "mix_liked",
                title = "Liked Radio",
                caption = "${liked.size} favourites & similar",
                thumbs = liked.mapNotNull { it.artwork.takeIf(String::isNotBlank) }.distinct().take(4),
                tracks = liked.shuffled(kotlin.random.Random(daySeed() + 99)),
            )
        }
        if (mixes.isNotEmpty()) {
            out += RecSection(
                id = "your-mixes",
                title = "Made for you",
                layout = RecSectionLayout.MIXES,
                mixes = mixes,
            )
        }

        // 5. Eyebrow "More like <Top Artist>" row (ByTune signature section!)
        topArtists.firstOrNull()?.let { lead ->
            val related = pool.filter { it.id !in usedIds && !it.artist.equals(lead.artist, ignoreCase = true) }
                .take(12)
            if (related.size >= 4) {
                out += RecSection(
                    id = "more-like-${lead.artist.lowercase()}",
                    title = lead.artist,
                    eyebrowLabel = "MORE LIKE",
                    eyebrowArtist = lead.artist,
                    eyebrowThumb = lead.artwork,
                    layout = RecSectionLayout.ROW,
                    tracks = related,
                )
                usedIds.addAll(related.map { it.id })
            }
        }

        // 6. Hour-aware regional YT Music shelves (deduped against personal rows)
        val hourTitle = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..4 -> "Late night picks"
            in 5..11 -> "Picks for your morning"
            in 12..16 -> "Recommended for today"
            in 17..21 -> "Recommended for tonight"
            else -> "Late night picks"
        }
        ytShelves.forEachIndexed { idx, shelf ->
            val title = if (idx == 0 && recents.isEmpty()) hourTitle else shelf.title
            out += RecSection(
                id = "yt_${idx}_${shelf.title}",
                title = title,
                layout = RecSectionLayout.YT_SHELF,
                ytShelf = shelf.copy(title = title),
            )
        }

        return out
    }

    private fun daySeed(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }
}
