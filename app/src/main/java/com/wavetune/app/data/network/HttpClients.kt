package com.wavetune.app.data.network

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object HttpClients {
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val LYRICS_UA = "WaveTune/0.2 (Android; GPL-3.0)"

    /** Resolved stream URL -> exact User-Agent required by googlevideo.com. */
    @Volatile
    var streamUserAgentProvider: (String) -> String? = { null }

    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val lyrics: OkHttpClient by lazy {
        shared.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Streaming OkHttpClient used by both StreamResolver probes and Media3 ExoPlayer.
     * Dynamically applies the exact User-Agent of the InnerTube client that minted the URL
     * so googlevideo.com doesn't reject playback with HTTP 403 ("Source error").
     */
    val streaming: OkHttpClient by lazy {
        shared.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val matchedUa = streamUserAgentProvider(req.url.toString())
                val nextReq = if (!matchedUa.isNullOrBlank()) {
                    req.newBuilder()
                        .header("User-Agent", matchedUa)
                        .removeHeader("Origin")
                        .removeHeader("Referer")
                        .build()
                } else {
                    req
                }
                chain.proceed(nextReq)
            }
            .build()
    }
}
