package com.wavetune.app.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wavetune.app.MainActivity
import com.wavetune.app.WaveTuneApp
import com.wavetune.app.data.model.AppSettings
import com.wavetune.app.data.model.EqConstants
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.HttpClients
import com.wavetune.app.data.network.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Media3 foreground playback service implementing ByTune's audio architecture:
 * - DefaultDataSource wrapping dynamic-User-Agent OkHttpDataSource (plays BOTH remote YTM streams
 *   with exact client User-Agent AND local/offline `file://` / `content://` audio!)
 * - Explicit MIME hints (`audio/webm`, `audio/mp4`) for extensionless googlevideo URLs
 * - Dual-deck ExoPlayer for true equal-power crossfade (`out·cosθ + in·sinθ`)
 * - Hardware Equalizer & LoudnessEnhancer attached to BOTH decks
 * - Native Skip Silence & pitch-preserving playback speed (0.5x–2.0x)
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var deckA: ExoPlayer
    private lateinit var deckB: ExoPlayer
    private var mainDeck = 0
    private var mediaSession: MediaSession? = null

    private val equalizers = arrayOfNulls<Equalizer>(2)
    private val enhancers = arrayOfNulls<LoudnessEnhancer>(2)
    private var currentLufs: Float? = null
    private var latestSettings = AppSettings()

    private var crossfadeJob: Job? = null
    private var monitorJob: Job? = null
    private var armedTrackId: String? = null
    private var isFading = false

    private val activePlayer: ExoPlayer get() = if (mainDeck == 0) deckA else deckB
    private val standbyPlayer: ExoPlayer get() = if (mainDeck == 0) deckB else deckA

    companion object {
        private const val CHANNEL_ID = "wavetune_playback"
        private const val NOTIF_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        promoteToForeground("Ready to play", "WaveTune")
        // Do NOT hardcode a desktop User-Agent — HttpClients.streaming injects each URL's matching client UA!
        val okHttpFactory = OkHttpDataSource.Factory(HttpClients.streaming)
        val dataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        fun makePlayer(idx: Int): ExoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build().also { p ->
                p.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (idx == mainDeck && playbackState == Player.STATE_ENDED && !isFading) {
                            (application as WaveTuneApp).playerController.onTrackEnded()
                        }
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                            attachEffects(idx, audioSessionId)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (idx == mainDeck) {
                            val codeName = PlaybackException.getErrorCodeName(error.errorCode)
                            (application as WaveTuneApp).playerController.onPlaybackError("$codeName: ${error.message ?: "Source error"}")
                        }
                    }
                })
            }

        deckA = makePlayer(0)
        deckB = makePlayer(1)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, deckA)
            .setSessionActivity(sessionActivity)
            .setCallback(SessionCallback())
            .build()

        val app = application as WaveTuneApp
        serviceScope.launch {
            app.store.settings.collectLatest { settings ->
                latestSettings = settings
                applySettings(settings)
            }
        }
        startMonitorLoop()
        app.playerController.bindService(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val curr = (application as WaveTuneApp).playerController.state.value.currentTrack
        promoteToForeground(curr?.title ?: "WaveTune", curr?.artist ?: "Loading audio…")
        return super.onStartCommand(intent, flags, startId)
    }

    private fun promoteToForeground(title: String, subtitle: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Now Playing", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    description = "WaveTune background audio playback"
                }
                nm.createNotificationChannel(ch)
            }
            val openIntent = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(openIntent)
                .setOngoing(true)
                .setSilent(true)
                .build()
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else 0
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
        }
    }

    private fun attachEffects(deckIdx: Int, sessionId: Int) {
        runCatching { equalizers[deckIdx]?.release() }
        runCatching { enhancers[deckIdx]?.release() }
        equalizers[deckIdx] = runCatching { Equalizer(0, sessionId) }.getOrNull()
        enhancers[deckIdx] = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        applySettings(latestSettings)
    }

    private fun applySettings(s: AppSettings) {
        val params = PlaybackParameters(s.playbackSpeed.coerceIn(0.5f, 2.0f), 1.0f)
        deckA.playbackParameters = params
        deckB.playbackParameters = params
        deckA.skipSilenceEnabled = s.skipSilence
        deckB.skipSilenceEnabled = s.skipSilence

        equalizers.forEach { eq ->
            eq ?: return@forEach
            runCatching {
                eq.enabled = s.eqEnabled
                val range = eq.bandLevelRange
                val minMb = range[0].toFloat()
                val maxMb = range[1].toFloat()
                val bands = eq.numberOfBands.toInt()
                for (b in 0 until bands) {
                    val centerHz = eq.getCenterFreq(b.toShort()) / 1000.0
                    val gainDb = sampleTenBandGain(s.eqGainsDb, centerHz)
                    val mb = (gainDb * 100f).coerceIn(minMb, maxMb).toInt().toShort()
                    eq.setBandLevel(b.toShort(), mb)
                }
            }
        }

        enhancers.forEach { le ->
            le ?: return@forEach
            runCatching {
                val target = s.loudnessLevel.targetLufs
                if (target == null) {
                    le.enabled = false
                } else {
                    val measured = currentLufs ?: -14f
                    val boostDb = (target - measured).coerceIn(-6f, 9f)
                    le.setTargetGain((boostDb * 100f).toInt())
                    le.enabled = true
                }
            }
        }
    }

    private fun sampleTenBandGain(gains: List<Float>, freqHz: Double): Float {
        if (gains.isEmpty()) return 0f
        val freqs = EqConstants.FREQUENCIES_HZ
        var closest = 0
        var bestDist = Double.MAX_VALUE
        for (i in freqs.indices) {
            val d = kotlin.math.abs(kotlin.math.ln(freqHz.coerceAtLeast(20.0) / freqs[i]))
            if (d < bestDist) {
                bestDist = d
                closest = i
            }
        }
        return gains.getOrElse(closest) { 0f }.coerceIn(-EqConstants.RANGE_DB, EqConstants.RANGE_DB)
    }

    fun eqBandSummary(): String = runCatching {
        val eq = equalizers[mainDeck] ?: return "Waiting for audio session…"
        val bands = eq.numberOfBands.toInt()
        val r = eq.bandLevelRange
        "Active • $bands hardware bands (${r[0] / 100}..+${r[1] / 100} dB)"
    }.getOrDefault("Unavailable on this output")

    fun playResolved(
        track: Track,
        url: String,
        mimeType: String? = null,
        lufs: Float? = null,
        autoPlay: Boolean = true,
    ) {
        cancelCrossfade()
        currentLufs = lufs
        val item = buildMediaItem(track, url, mimeType)
        activePlayer.volume = 1f
        activePlayer.setMediaItem(item)
        activePlayer.prepare()
        activePlayer.playWhenReady = autoPlay
        applySettings(latestSettings)
    }

    fun pause() {
        activePlayer.pause()
        standbyPlayer.pause()
    }

    fun resume() {
        activePlayer.play()
    }

    fun seekTo(positionMs: Long) {
        cancelCrossfade()
        activePlayer.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun isPlaying(): Boolean = activePlayer.isPlaying
    fun isBuffering(): Boolean = activePlayer.playbackState == Player.STATE_BUFFERING
    fun currentPositionMs(): Long = activePlayer.currentPosition.coerceAtLeast(0L)
    fun durationMs(): Long = activePlayer.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L

    private fun buildMediaItem(track: Track, streamUrl: String, rawMime: String?): MediaItem {
        val resolvedMime = when {
            rawMime == null -> null
            rawMime.contains("webm", ignoreCase = true) -> MimeTypes.AUDIO_WEBM
            rawMime.contains("mp4", ignoreCase = true) -> MimeTypes.AUDIO_MP4
            rawMime.contains("mpeg", ignoreCase = true) -> MimeTypes.AUDIO_MPEG
            rawMime.contains("flac", ignoreCase = true) -> MimeTypes.AUDIO_FLAC
            rawMime.contains("ogg", ignoreCase = true) -> MimeTypes.AUDIO_OGG
            else -> null
        }
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(streamUrl))
            .apply { if (resolvedMime != null) setMimeType(resolvedMime) }
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artwork.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .build(),
            )
            .build()
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                delay(400L)
                val fadeSec = latestSettings.crossfadeSeconds
                if (fadeSec > 0 && activePlayer.isPlaying && !isFading) {
                    val dur = durationMs()
                    val pos = currentPositionMs()
                    val remaining = dur - pos
                    val leadMs = fadeSec * 1000L
                    if (dur > leadMs + 4000L && remaining in 800L..leadMs) {
                        val controller = (application as WaveTuneApp).playerController
                        val next = controller.peekNextTrack()
                        if (next != null && armedTrackId != next.id) {
                            armedTrackId = next.id
                            beginEqualPowerCrossfade(next, fadeSec * 1000L)
                        }
                    }
                }
            }
        }
    }

    private fun beginEqualPowerCrossfade(nextTrack: Track, durMs: Long) {
        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            val localUri = nextTrack.localUri
            val streamUrl: String
            val mime: String?
            val lufs: Float?
            if (!localUri.isNullOrBlank()) {
                streamUrl = localUri
                mime = null
                lufs = null
            } else {
                val resolved = StreamResolver.resolve(nextTrack, latestSettings.streamingQuality.maxKbps)
                    ?: return@launch
                streamUrl = resolved.url
                mime = resolved.mimeType
                lufs = resolved.lufs
            }
            isFading = true
            val outgoing = activePlayer
            val incoming = standbyPlayer
            incoming.volume = 0f
            incoming.setMediaItem(buildMediaItem(nextTrack, streamUrl, mime))
            incoming.prepare()
            incoming.play()

            val steps = 32
            val stepMs = (durMs / steps).coerceAtLeast(40L)
            var crossed = false
            for (i in 1..steps) {
                if (!isFading) break
                val t = i.toFloat() / steps
                val theta = (t * PI / 2.0).toFloat()
                outgoing.volume = cos(theta)
                incoming.volume = sin(theta)
                if (!crossed && t >= 0.5f) {
                    crossed = true
                    (application as WaveTuneApp).playerController.promoteCrossfadedTrack(nextTrack, lufs)
                }
                delay(stepMs)
            }

            if (isFading) {
                outgoing.stop()
                outgoing.volume = 1f
                incoming.volume = 1f
                mainDeck = if (mainDeck == 0) 1 else 0
                currentLufs = lufs
                mediaSession?.player = activePlayer
                isFading = false
                armedTrackId = null
            }
        }
    }

    private fun cancelCrossfade() {
        if (isFading || crossfadeJob?.isActive == true) {
            isFading = false
            armedTrackId = null
            crossfadeJob?.cancel()
            standbyPlayer.stop()
            standbyPlayer.volume = 1f
            activePlayer.volume = 1f
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> = Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        (application as WaveTuneApp).playerController.unbindService()
        monitorJob?.cancel()
        crossfadeJob?.cancel()
        equalizers.forEach { runCatching { it?.release() } }
        enhancers.forEach { runCatching { it?.release() } }
        mediaSession?.release()
        deckA.release()
        deckB.release()
        serviceScope.cancel()
        super.onDestroy()
    }
}
