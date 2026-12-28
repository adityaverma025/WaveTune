package com.wavetune.app.data.store

import android.content.Context
import android.os.Environment
import com.wavetune.app.data.model.DownloadItem
import com.wavetune.app.data.model.DownloadStatus
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.HttpClients
import com.wavetune.app.data.network.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/** Real offline downloader storing `.m4a` / `.webm` tracks in app Music dir with progress & cancel. */
class OfflineDownloadManager(
    private val context: Context,
    private val store: AppStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private fun downloadsDir(): File =
        (context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(context.filesDir, "downloads")).apply {
            if (!exists()) mkdirs()
        }

    fun enqueue(track: Track) {
        if (track.isLocal || activeJobs.containsKey(track.id)) return
        if (store.localPathFor(track.id) != null) return

        val queued = DownloadItem(track = track, status = DownloadStatus.QUEUED)
        store.upsertDownload(queued)

        val job = scope.launch {
            try {
                store.upsertDownload(queued.copy(status = DownloadStatus.DOWNLOADING, progress = 0f))
                val maxKbps = store.settings.value.streamingQuality.maxKbps
                val resolved = StreamResolver.resolve(track, maxKbps = maxKbps)
                    ?: throw IllegalStateException("No downloadable stream found")

                val ext = if (resolved.mimeType.contains("webm", true)) "webm" else "m4a"
                val safeName = track.title.replace(Regex("""[^a-zA-Z0-9._ -]"""), "").take(48).trim().ifEmpty { track.id }
                val targetFile = File(downloadsDir(), "${track.id}_$safeName.$ext")

                val req = Request.Builder()
                    .url(resolved.url)
                    .header("User-Agent", resolved.userAgent)
                    .build()

                HttpClients.streaming.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                    val body = res.body ?: throw IllegalStateException("Empty body")
                    val total = body.contentLength().takeIf { it > 0 } ?: resolved.contentLength
                    var done = 0L
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                done += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 250L) {
                                    lastEmit = now
                                    val p = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0.5f
                                    store.upsertDownload(
                                        queued.copy(
                                            status = DownloadStatus.DOWNLOADING,
                                            progress = p,
                                            bytesDone = done,
                                            bytesTotal = total,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    store.upsertDownload(
                        queued.copy(
                            status = DownloadStatus.DONE,
                            progress = 1f,
                            filePath = targetFile.absolutePath,
                            bytesDone = done,
                            bytesTotal = if (total > 0) total else done,
                        ),
                    )
                }
            } catch (e: Exception) {
                store.upsertDownload(
                    queued.copy(
                        status = DownloadStatus.FAILED,
                        error = e.message ?: "Download failed",
                    ),
                )
            } finally {
                activeJobs.remove(track.id)
            }
        }
        activeJobs[track.id] = job
    }

    fun cancel(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        store.removeDownload(trackId)
    }

    fun remove(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        store.removeDownload(trackId)
    }
}
