package com.wavetune.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import com.wavetune.app.MainActivity
import com.wavetune.app.R
import com.wavetune.app.WaveTuneApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URL

class WaveTuneWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? WaveTuneApp
        val st = app?.playerController?.state?.value
        updateAll(
            context = context,
            title = st?.currentTrack?.title ?: "WaveTune",
            artist = st?.currentTrack?.artist ?: "Tap to play music",
            isPlaying = st?.isPlaying == true,
            artworkUrl = st?.currentTrack?.artwork,
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? WaveTuneApp ?: return
        val pc = app.playerController
        when (intent.action) {
            ACTION_TOGGLE -> pc.togglePlayPause()
            ACTION_NEXT -> pc.next()
            ACTION_PREV -> pc.previous()
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.wavetune.app.WIDGET_TOGGLE"
        const val ACTION_NEXT = "com.wavetune.app.WIDGET_NEXT"
        const val ACTION_PREV = "com.wavetune.app.WIDGET_PREV"

        @Volatile
        private var lastArtUrl: String? = null

        @Volatile
        private var lastArtBitmap: Bitmap? = null

        fun updateAll(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            artworkUrl: String?,
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, WaveTuneWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val views = buildViews(context, title, artist, isPlaying, if (artworkUrl == lastArtUrl) lastArtBitmap else null)
            ids.forEach { mgr.updateAppWidget(it, views) }

            if (!artworkUrl.isNullOrBlank() && artworkUrl != lastArtUrl && artworkUrl.startsWith("http")) {
                CoroutineScope(Dispatchers.IO).launch {
                    val bmp = runCatching {
                        URL(artworkUrl).openStream().use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    if (bmp != null) {
                        lastArtUrl = artworkUrl
                        lastArtBitmap = bmp
                        val updated = buildViews(context, title, artist, isPlaying, bmp)
                        ids.forEach { mgr.updateAppWidget(it, updated) }
                    }
                }
            }
        }

        private fun buildViews(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            artwork: Bitmap?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_wavetune)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            )
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_art, artwork)
            } else {
                views.setImageViewResource(R.id.widget_art, R.mipmap.ic_launcher_round)
            }

            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, ACTION_PREV, 1))
            views.setOnClickPendingIntent(R.id.widget_play_pause, actionIntent(context, ACTION_TOGGLE, 2))
            views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 3))
            return views
        }

        private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, WaveTuneWidgetProvider::class.java).apply { this.action = action },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
