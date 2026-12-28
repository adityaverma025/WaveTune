package com.wavetune.app.data.store

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.wavetune.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Scans device audio files via MediaStore with ByTune's non-music filter (≥30s, hides voice notes). */
object LocalMusicRepository {
    private val NON_MUSIC_PATHS = listOf(
        "whatsapp audio", "whatsapp voice", "call recording", "recordings", "voice recorder", "podcasts", "alarms", "ringtones", "notifications",
    )

    suspend fun scan(context: Context, filterNonMusic: Boolean = true): List<Track> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 30000"
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val durMs = c.getLong(durCol)
                    val path = if (dataCol >= 0) c.getString(dataCol).orEmpty().lowercase() else ""
                    if (filterNonMusic) {
                        if (durMs < 30_000L) continue
                        if (NON_MUSIC_PATHS.any { path.contains(it) }) continue
                    }
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val albumId = c.getLong(albumIdCol)
                    val artUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId,
                    ).toString()

                    out += Track(
                        id = "local_$id",
                        title = c.getString(titleCol).orEmpty().ifBlank { "Unknown" },
                        artist = c.getString(artistCol)?.takeIf { it != "<unknown>" }.orEmpty().ifBlank { "Local Artist" },
                        album = c.getString(albumCol)?.takeIf { it != "<unknown>" },
                        artwork = artUri,
                        durationSec = (durMs / 1000L).toInt(),
                        localUri = contentUri.toString(),
                        isLocal = true,
                    )
                }
            }
        }
        out
    }
}
