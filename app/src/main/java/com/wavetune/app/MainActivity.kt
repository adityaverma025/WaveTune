package com.wavetune.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.wavetune.app.ui.navigation.WaveTuneRoot
import com.wavetune.app.ui.theme.WaveTuneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val app = application as WaveTuneApp
        setContent {
            val settings by app.store.settings.collectAsState()
            WaveTuneTheme(settings = settings) {
                WaveTuneRoot(
                    store = app.store,
                    player = app.playerController,
                    downloads = app.downloads,
                    rooms = app.rooms,
                )
            }
        }
    }
}
