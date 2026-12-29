package com.wavetune.app.player

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.wavetune.app.data.model.CanvasHit
import com.wavetune.app.data.model.LyricsResult
import com.wavetune.app.data.model.RepeatMode
import com.wavetune.app.data.model.RoomState
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.CanvasRepository
import com.wavetune.app.data.network.LyricsRepository
import com.wavetune.app.data.network.RoomsClient
import com.wavetune.app.data.network.StreamResolver
import com.wavetune.app.data.network.YtmClient
import com.wavetune.app.data.store.AppStore
import com.wavetune.app.widget.WaveTuneWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val autoplayQueue: List<Track> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val lyrics: LyricsResult? = null,
    val lyricsLoading: Boolean = false,
    val canvas: CanvasHit? = null,
    val sleepTimerRemainingMin: Int? = null,
    val streamInfo: String? = null,
    val eqStatus: String = "Waiting for audio session…",
    val errorMessage: String? = null,
    val toastMessage: String? = null,
)

class PlayerController(
    private val context: Context,
    private val store: AppStore,
    private val rooms: RoomsClient? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var service: PlaybackService? = null
    private var pendingTrack: Pair<Track, Boolean>? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** Isolated high-frequency clock so ticking doesn't recompose the entire NavHost 15-20x/sec! */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private var tickerJob: Job? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var canvasJob: Job? = null
    private var radioJob: Job? = null
    private var sleepJob: Job? = null
    private var toastJob: Job? = null

    private var consecutiveErrors = 0
    private var accumulatedSec = 0f
    private var lastTickMs = 0L
    private var recordedForTrackId: String? = null
    private var applyingRemote = false
    private var savedBeforeRoom: SavedSession? = null

    private data class SavedSession(
        val track: Track?,
        val queue: List<Track>,
        val currentIndex: Int,
        val positionMs: Long,
        val wasPlaying: Boolean,
    )

    init {
        startTicker()
        rooms?.onRoomEntered = { scope.launch { snapshotSessionForRoom() } }
        rooms?.onRoomLeft = { scope.launch { restoreSessionAfterRoom() } }
        rooms?.onRemoteState = { st, serverTimeMs -> scope.launch { applyRemoteRoomState(st, serverTimeMs) } }
    }

    private fun snapshotSessionForRoom() {
        val s = _state.value
        if (savedBeforeRoom == null) {
            savedBeforeRoom = SavedSession(s.currentTrack, s.queue, s.currentIndex, _positionMs.value, s.isPlaying)
        }
    }

    private fun restoreSessionAfterRoom() {
        val saved = savedBeforeRoom ?: return
        savedBeforeRoom = null
        applyingRemote = true
        try {
            val t = saved.track
            if (t != null) {
                playTrack(t, saved.queue.ifEmpty { listOf(t) })
                scope.launch {
                    delay(350L)
                    seekTo(saved.positionMs)
                    if (!saved.wasPlaying) service?.pause()
                }
            }
            showToast("Back to what you were playing")
        } finally {
            applyingRemote = false
        }
    }

    private fun applyRemoteRoomState(st: RoomState, serverTimeMs: Long) {
        val track = st.currentTrack
        if (track == null) return
        val driftMs = if (st.isPlaying) (serverTimeMs - st.updatedAtMs).coerceIn(0L, 15_000L) else 0L
        val targetPos = (st.positionMs + driftMs).coerceAtLeast(0L)
        applyingRemote = true
        try {
            val curr = _state.value.currentTrack
            if (curr?.id != track.id) {
                playTrack(track, st.queue.ifEmpty { listOf(track) })
                scope.launch {
                    delay(500L)
                    if (targetPos > 1500L) service?.seekTo(targetPos)
                    if (!st.isPlaying) service?.pause()
                }
            } else {
                val localPos = _positionMs.value
                if (kotlin.math.abs(localPos - targetPos) > 1500L) {
                    service?.seekTo(targetPos)
                    _positionMs.value = targetPos
                    _state.update { it.copy(positionMs = targetPos) }
                }
                val svc = service
                if (svc != null) {
                    if (st.isPlaying && !svc.isPlaying()) svc.resume()
                    else if (!st.isPlaying && svc.isPlaying()) svc.pause()
                }
            }
        } finally {
            applyingRemote = false
        }
    }

    fun bindService(svc: PlaybackService) {
        service = svc
        pendingTrack?.let { (track, play) ->
            pendingTrack = null
            resolveAndPlay(track, play)
        }
    }

    fun unbindService() {
        service = null
    }

    private fun ensureServiceStarted() {
        val intent = Intent(context, PlaybackService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { runCatching { context.startService(intent) } }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null) {
        if (!applyingRemote && rooms?.inRoom() == true) {
            if (track.isLocal || !track.localUri.isNullOrBlank()) {
                showToast("Local files on this phone can't play in a room")
                return
            }
            if (!rooms.canControl()) {
                showToast("Host controls playback in this room")
                return
            }
        }
        flushListen()
        val q = newQueue?.takeIf { it.isNotEmpty() } ?: listOf(track)
        val idx = q.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update {
            it.copy(
                currentTrack = track,
                queue = q,
                currentIndex = idx,
                positionMs = 0L,
                durationMs = track.durationSec * 1000L,
                isBuffering = true,
                canvas = null,
                errorMessage = null,
            )
        }
        WaveTuneWidgetProvider.updateAll(context, track.title, track.artist, true, track.artwork)
        consecutiveErrors = 0
        accumulatedSec = 0f
        recordedForTrackId = null
        store.recordRecent(track)
        fetchLyricsFor(track)
        fetchCanvasFor(track)
        if (!track.isLocal) fetchAutoplayFor(track)
        ensureServiceStarted()
        if (service == null) {
            pendingTrack = track to true
        } else {
            resolveAndPlay(track, true)
        }
        if (!applyingRemote && rooms?.inRoom() == true) {
            rooms.publishTrack(track, q, 0L, true)
        }
    }

    private fun resolveAndPlay(track: Track, autoPlay: Boolean, skipCache: Boolean = false) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null) }

            // 1. Offline downloaded file or local MediaStore audio
            val localFile = track.localUri ?: store.localPathFor(track.id)?.let { "file://$it" }
            if (!localFile.isNullOrBlank()) {
                _state.update {
                    it.copy(streamInfo = if (track.isLocal) "Local file" else "Offline download", errorMessage = null)
                }
                service?.playResolved(track, localFile, null, null, autoPlay)
                return@launch
            }

            // 2. Remote YouTube Music stream with live Range probe + matching User-Agent
            val maxKbps = store.settings.value.streamingQuality.maxKbps
            val resolved = StreamResolver.resolve(track, maxKbps = maxKbps, skipCache = skipCache)
            if (resolved == null) {
                onPlaybackError("Couldn't find a playable audio source")
                return@launch
            }
            _state.update {
                it.copy(
                    streamInfo = resolved.clientUsed,
                    errorMessage = null,
                )
            }
            service?.playResolved(track, resolved.url, resolved.mimeType, resolved.lufs, autoPlay)
        }
    }

    fun togglePlayPause() {
        val svc = service
        val curr = _state.value.currentTrack ?: return
        if (!applyingRemote && rooms?.inRoom() == true && !rooms.canControl()) {
            showToast("Host controls playback in this room")
            return
        }
        if (svc == null) {
            playTrack(curr, _state.value.queue)
            return
        }
        val willPlay = !svc.isPlaying()
        if (willPlay) svc.resume() else svc.pause()
        if (!applyingRemote && rooms?.inRoom() == true) {
            rooms.publishPlayPause(willPlay, _positionMs.value)
        }
    }

    fun seekTo(positionMs: Long) {
        if (!applyingRemote && rooms?.inRoom() == true && !rooms.canControl()) {
            showToast("Host controls playback in this room")
            return
        }
        val clamped = positionMs.coerceAtLeast(0L)
        service?.seekTo(clamped)
        _positionMs.value = clamped
        _state.update { it.copy(positionMs = clamped) }
        if (!applyingRemote && rooms?.inRoom() == true) {
            rooms.publishSeek(clamped, service?.isPlaying() == true)
        }
    }

    fun next() {
        val nextTrack = peekNextTrack(forceAdvance = true) ?: return
        val s = _state.value
        val inQueueIdx = s.queue.indexOfFirst { it.id == nextTrack.id }
        if (inQueueIdx >= 0) {
            playAtIndex(inQueueIdx)
        } else {
            val newQ = s.queue + nextTrack
            _state.update { it.copy(autoplayQueue = it.autoplayQueue.filterNot { t -> t.id == nextTrack.id }) }
            playTrack(nextTrack, newQ)
        }
    }

    fun previous() {
        val s = _state.value
        if (s.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        if (s.queue.isEmpty()) return
        val prevIdx = if (s.currentIndex > 0) s.currentIndex - 1 else s.queue.lastIndex
        playAtIndex(prevIdx)
    }

    fun playAtIndex(index: Int) {
        val q = _state.value.queue
        if (index !in q.indices) return
        playTrack(q[index], q)
    }

    fun playNext(track: Track) {
        if (_state.value.currentTrack == null) {
            playTrack(track)
            return
        }
        _state.update { s ->
            val cleaned = s.queue.filterIndexed { i, t -> i == s.currentIndex || t.id != track.id }.toMutableList()
            val insertAt = (s.currentIndex + 1).coerceIn(0, cleaned.size)
            cleaned.add(insertAt, track)
            s.copy(queue = cleaned)
        }
        showToast("Playing next")
    }

    fun addToQueue(track: Track) {
        if (_state.value.currentTrack == null) {
            playTrack(track)
            return
        }
        _state.update { s ->
            if (s.queue.any { it.id == track.id }) s else s.copy(queue = s.queue + track)
        }
        if (!applyingRemote && rooms?.inRoom() == true) {
            rooms.publishQueueAdd(track)
        }
        showToast("Added to queue")
    }

    fun removeFromQueue(trackId: String) {
        _state.update { s ->
            val idx = s.queue.indexOfFirst { it.id == trackId }
            if (idx < 0 || idx == s.currentIndex) return@update s
            val newQ = s.queue.toMutableList().also { it.removeAt(idx) }
            val newCurr = if (idx < s.currentIndex) s.currentIndex - 1 else s.currentIndex
            s.copy(queue = newQ, currentIndex = newCurr)
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        _state.update { s ->
            if (from !in s.queue.indices || to !in s.queue.indices || from == to) return@update s
            val list = s.queue.toMutableList()
            val item = list.removeAt(from)
            list.add(to, item)
            val newCurr = list.indexOfFirst { it.id == s.currentTrack?.id }.coerceAtLeast(0)
            s.copy(queue = list, currentIndex = newCurr)
        }
    }

    fun clearQueue() {
        _state.update { s ->
            val curr = s.currentTrack ?: return@update s.copy(queue = emptyList(), currentIndex = -1)
            s.copy(queue = listOf(curr), currentIndex = 0)
        }
        showToast("Queue cleared")
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
        showToast(if (_state.value.shuffle) "Shuffle on" else "Shuffle off")
    }

    fun cycleRepeat() {
        val next = when (_state.value.repeat) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeat = next) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMin = null) }
            showToast("Sleep timer off")
            return
        }
        _state.update { it.copy(sleepTimerRemainingMin = minutes) }
        showToast("Sleep timer set for ${minutes}m")
        sleepJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingMin = if (remaining > 0) remaining else null) }
            }
            service?.pause()
            showToast("Sleep timer paused playback")
        }
    }

    fun showToast(msg: String) {
        toastJob?.cancel()
        _state.update { it.copy(toastMessage = msg) }
        toastJob = scope.launch {
            delay(2500L)
            _state.update { it.copy(toastMessage = null) }
        }
    }

    fun peekNextTrack(forceAdvance: Boolean = false): Track? {
        val s = _state.value
        if (s.repeat == RepeatMode.ONE && !forceAdvance) return s.currentTrack
        if (s.shuffle && s.queue.size > 1) {
            return s.queue.filterIndexed { i, _ -> i != s.currentIndex }.randomOrNull()
        }
        if (s.currentIndex + 1 in s.queue.indices) return s.queue[s.currentIndex + 1]
        if (s.repeat == RepeatMode.ALL && s.queue.isNotEmpty()) return s.queue.first()
        if (store.settings.value.autoplay && s.autoplayQueue.isNotEmpty()) return s.autoplayQueue.first()
        return null
    }

    fun onTrackEnded() {
        flushListen()
        val s = _state.value
        if (s.repeat == RepeatMode.ONE) {
            seekTo(0L)
            service?.resume()
            return
        }
        next()
    }

    fun promoteCrossfadedTrack(track: Track, lufs: Float?) {
        flushListen()
        _state.update { s ->
            val q = if (s.queue.any { it.id == track.id }) s.queue else s.queue + track
            val idx = q.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            s.copy(
                currentTrack = track,
                queue = q,
                currentIndex = idx,
                autoplayQueue = s.autoplayQueue.filterNot { it.id == track.id },
                positionMs = 0L,
                durationMs = track.durationSec * 1000L,
            )
        }
        accumulatedSec = 0f
        recordedForTrackId = null
        store.recordRecent(track)
        fetchLyricsFor(track)
        fetchCanvasFor(track)
        if (!track.isLocal) fetchAutoplayFor(track)
    }

    fun onPlaybackError(message: String) {
        consecutiveErrors++
        val curr = _state.value.currentTrack
        if (consecutiveErrors == 1 && curr != null && curr.localUri == null) {
            StreamResolver.invalidate(curr.id)
            resolveAndPlay(curr, true, skipCache = true)
            return
        }
        // Stop auto-skipping through the queue on repeated errors; show a clear status instead.
        _state.update { it.copy(errorMessage = message, isBuffering = false, isPlaying = false) }
        showToast(message)
    }

    private fun flushListen() {
        val curr = _state.value.currentTrack ?: return
        val secs = accumulatedSec.toInt()
        if (secs >= 30 && recordedForTrackId != curr.id) {
            recordedForTrackId = curr.id
            store.recordListen(curr, secs)
        }
    }

    private fun fetchLyricsFor(track: Track) {
        lyricsJob?.cancel()
        _state.update { it.copy(lyrics = null, lyricsLoading = true) }
        lyricsJob = scope.launch {
            val res = runCatching { LyricsRepository.fetchLyrics(track) }.getOrNull()
            if (_state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(lyrics = res, lyricsLoading = false) }
            }
        }
    }

    private fun fetchCanvasFor(track: Track) {
        if (!store.settings.value.animatedCanvas || track.isLocal) return
        canvasJob?.cancel()
        canvasJob = scope.launch {
            val hit = runCatching { CanvasRepository.findCanvas(track) }.getOrNull()
            if (_state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(canvas = hit) }
            }
        }
    }

    private fun fetchAutoplayFor(track: Track) {
        if (!store.settings.value.autoplay) return
        radioJob?.cancel()
        radioJob = scope.launch {
            val existingIds = (_state.value.queue.map { it.id } + track.id).toSet()
            val seedLang = detectTrackLangBucket(track)
            val rawRadio = runCatching { YtmClient.getRadioTracks(track.id) }.getOrDefault(emptyList())
                .filterNot { it.id in existingIds }
            // Keep AutoPlay queue consistent with the current song's language/vibe without breaking recommendations
            val matching = rawRadio.filter { detectTrackLangBucket(it) == seedLang }
            val ordered = if (matching.size >= 5) {
                matching + rawRadio.filterNot { it in matching }
            } else {
                matching + rawRadio.filterNot { it in matching }
            }
            val radio = ordered.take(25)
            if (radio.isNotEmpty() && _state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(autoplayQueue = radio) }
            }
        }
    }

    private fun detectTrackLangBucket(track: Track): String {
        val text = "${track.title} ${track.artist} ${track.album.orEmpty()}"
        // Check non-Latin Unicode scripts first
        for (ch in text) {
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.DEVANAGARI -> return "hi"
                Character.UnicodeBlock.GURMUKHI -> return "pa"
                Character.UnicodeBlock.TAMIL -> return "ta"
                Character.UnicodeBlock.TELUGU -> return "te"
                Character.UnicodeBlock.KANNADA -> return "kn"
                Character.UnicodeBlock.MALAYALAM -> return "ml"
                Character.UnicodeBlock.BENGALI -> return "bn"
                Character.UnicodeBlock.ARABIC -> return "ar"
                Character.UnicodeBlock.HANGUL_SYLLABLES -> return "ko"
                Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA -> return "ja"
                else -> Unit
            }
        }
        val lower = text.lowercase()
        val southAsianTokens = listOf(
            "tum", "dil", "pyaar", "pyar", "ishq", "tera", "mera", "teri", "meri",
            "hum ", "nahi", "kuch", "kyun", "yaad", "jaan", "zindagi", "mohabbat",
            "saiyaara", "awarapan", "arijit", "pritam", "shreya ghoshal", "vishal mishra",
            "atif aslam", "jubin", "darshan raval", "sachin-jigar", "honey singh",
            "diljit", "karan aujla", "ap dhillon", "badshah", "sidhu moose", "anuv jain",
            "bollywood", "sanam", "sonu nigam", "kk ", "ar rahman", "shankar",
            "tujh", "main ", "hothon", "awaargi", "lamha", "yaadein", "subah",
        )
        return if (southAsianTokens.any { lower.contains(it) }) "indic" else "en"
    }

    private fun startTicker() {
        tickerJob?.cancel()
        lastTickMs = System.currentTimeMillis()
        tickerJob = scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val dtSec = ((now - lastTickMs).coerceIn(0L, 1000L)) / 1000f
                lastTickMs = now

                val svc = service
                if (svc != null) {
                    val playing = svc.isPlaying()
                    val pos = svc.currentPositionMs()
                    val dur = svc.durationMs()
                    val buf = svc.isBuffering()
                    val eqInfo = svc.eqBandSummary()
                    if (playing) {
                        accumulatedSec += dtSec
                        if (accumulatedSec >= 30f && recordedForTrackId != _state.value.currentTrack?.id) {
                            _state.value.currentTrack?.let { t ->
                                recordedForTrackId = t.id
                                store.recordListen(t, accumulatedSec.toInt())
                            }
                        }
                    }
                    _positionMs.value = pos
                    val prevPlaying = _state.value.isPlaying
                    _state.update { s ->
                        if (s.isPlaying == playing && s.isBuffering == buf && s.eqStatus == eqInfo && (dur <= 0 || s.durationMs == dur)) {
                            s
                        } else {
                            s.copy(
                                isPlaying = playing,
                                isBuffering = buf,
                                durationMs = if (dur > 0) dur else s.durationMs,
                                eqStatus = eqInfo,
                            )
                        }
                    }
                    if (prevPlaying != playing) {
                        _state.value.currentTrack?.let { t ->
                            WaveTuneWidgetProvider.updateAll(context, t.title, t.artist, playing, t.artwork)
                        }
                    }
                    delay(if (playing) 80L else 320L)
                } else {
                    delay(300L)
                }
            }
        }
    }
}
