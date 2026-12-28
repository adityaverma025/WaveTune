package com.wavetune.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.wavetune.app.data.model.ReplaySummary
import java.io.File
import java.io.FileOutputStream

/** Generates ByTune's 1080×1920 Replay story card and opens Android's Share Sheet. */
object ReplayCardGenerator {
    fun shareCard(context: Context, summary: ReplaySummary) {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        // Deep monochrome + violet/crimson ambient gradient background
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(Color.parseColor("#0B0B0F"), Color.parseColor("#1D1333"), Color.parseColor("#050507")),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, 900f, Color.argb(65, 139, 92, 246), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawCircle(240f, 340f, 520f, glow)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 96f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A1A1AA")
            textSize = 36f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 112f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            textSize = 34f
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 255, 255, 255)
        }

        c.drawText("WAVETUNE REPLAY", 88f, 170f, labelPaint)
        c.drawText(summary.period.label, 88f, 285f, titlePaint)

        // Minutes card
        c.drawRoundRect(RectF(80f, 360f, 1000f, 640f), 42f, 42f, cardPaint)
        c.drawText("MINUTES LISTENED", 130f, 445f, labelPaint)
        c.drawText("${summary.totalMinutes}", 130f, 580f, statValPaint)
        c.drawText("${summary.totalPlays} plays • ${summary.streakDays}d streak", 520f, 565f, subPaint)

        // Top Songs
        var y = 760f
        c.drawText("TOP SONGS", 88f, y, labelPaint)
        y += 70f
        summary.topSongs.take(5).forEachIndexed { idx, s ->
            c.drawText("${idx + 1}.  ${s.title.take(26)}", 88f, y, rowPaint)
            c.drawText("${s.subtitle.take(32)} • ${s.plays} plays", 156f, y + 48f, subPaint)
            y += 126f
        }

        // Top Artists
        y += 40f
        c.drawText("TOP ARTISTS", 88f, y, labelPaint)
        y += 70f
        summary.topArtists.take(3).forEachIndexed { idx, a ->
            c.drawText("${idx + 1}.  ${a.title.take(26)}", 88f, y, rowPaint)
            c.drawText("${a.minutes} min", 840f, y, subPaint)
            y += 88f
        }

        c.drawText("wavetune • open source", 88f, 1820f, subPaint)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "wavetune_replay_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share WaveTune Replay"))
    }
}
