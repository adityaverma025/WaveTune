package com.wavetune.app.data.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.wavetune.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class UpdateInfo(
    val version: String,
    val tag: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val notes: String,
)

/**
 * Lightweight GitHub Releases updater for WaveTune.
 * Checks `https://api.github.com/repos/adityaverma025/WaveTune/releases/latest`,
 * compares against [BuildConfig.VERSION_NAME], downloads the APK into `cacheDir/updates/`,
 * and launches Android's package installer via FileProvider.
 */
object AppUpdater {
    private const val LATEST_API = "https://api.github.com/repos/adityaverma025/WaveTune/releases/latest"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    val availableUpdate: StateFlow<UpdateInfo?> = _availableUpdate.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    suspend fun checkForUpdates(manual: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        if (manual) _statusMessage.value = "Checking for updates…"
        val result = runCatching {
            val req = Request.Builder()
                .url(LATEST_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "WaveTune/${BuildConfig.VERSION_NAME}")
                .build()
            HttpClients.shared.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val root = json.parseToJsonElement(res.body.string()).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.content ?: return@use null
                val remoteVer = tag.removePrefix("v").removePrefix("V").trim()
                val htmlUrl = root["html_url"]?.jsonPrimitive?.content
                    ?: "https://github.com/adityaverma025/WaveTune/releases/latest"
                val notes = root["body"]?.jsonPrimitive?.content.orEmpty()
                val assets = root["assets"]?.jsonArray
                val apkUrl = assets?.firstNotNullOfOrNull { el ->
                    val obj = el.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                    if (name.endsWith(".apk", ignoreCase = true)) obj["browser_download_url"]?.jsonPrimitive?.content
                    else null
                }
                if (isNewerVersion(remoteVer, BuildConfig.VERSION_NAME)) {
                    UpdateInfo(remoteVer, tag, htmlUrl, apkUrl, notes)
                } else null
            }
        }.getOrNull()

        _availableUpdate.value = result
        if (manual) {
            _statusMessage.value = if (result != null) {
                "Update available: v${result.version}"
            } else {
                "You're on the latest version (v${BuildConfig.VERSION_NAME})"
            }
        }
        result
    }

    suspend fun downloadAndInstall(context: Context, info: UpdateInfo): Boolean = withContext(Dispatchers.IO) {
        val url = info.apkUrl
        if (url.isNullOrBlank()) {
            _statusMessage.value = "No APK found — tap What's new to download from GitHub"
            return@withContext false
        }
        _downloadProgress.value = 0f
        _statusMessage.value = "Downloading WaveTune v${info.version}…"
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(dir, "wavetune-${info.version}.apk")
        val ok = runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "WaveTune/${BuildConfig.VERSION_NAME}").build()
            HttpClients.shared.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val body = res.body
                val total = body.contentLength()
                var read = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            read += n
                            if (total > 0L) {
                                _downloadProgress.value = (read.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    }
                }
            }
            true
        }.getOrElse { e ->
            _statusMessage.value = "Download failed: ${e.message ?: "error"}"
            false
        }
        _downloadProgress.value = null
        if (!ok) return@withContext false

        _statusMessage.value = "Opening installer…"
        withContext(Dispatchers.Main) {
            runCatching {
                val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.onFailure {
                _statusMessage.value = "Couldn't open installer — check 'Install unknown apps' permission"
            }
        }
        true
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val r = remote.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val c = current.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val len = maxOf(r.size, c.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}
