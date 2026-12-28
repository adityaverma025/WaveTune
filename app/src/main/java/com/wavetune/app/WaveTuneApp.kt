package com.wavetune.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.wavetune.app.data.network.HttpClients
import com.wavetune.app.data.network.RoomsClient
import com.wavetune.app.data.store.AppStore
import com.wavetune.app.data.store.OfflineDownloadManager
import com.wavetune.app.player.PlayerController

class WaveTuneApp : Application(), SingletonImageLoader.Factory {
    lateinit var store: AppStore
        private set
    lateinit var playerController: PlayerController
        private set
    lateinit var downloads: OfflineDownloadManager
        private set
    lateinit var rooms: RoomsClient
        private set

    override fun onCreate() {
        super.onCreate()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                java.io.File(cacheDir, "last_crash.txt").writeText(
                    "${java.util.Date()}\n${throwable.stackTraceToString()}",
                )
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
        store = AppStore(this)
        downloads = OfflineDownloadManager(this, store)
        rooms = RoomsClient(store)
        playerController = PlayerController(this, store, rooms)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { HttpClients.shared }))
            }
            .crossfade(true)
            .build()
}
