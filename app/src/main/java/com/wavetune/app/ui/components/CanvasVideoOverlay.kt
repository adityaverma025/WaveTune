package com.wavetune.app.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/** Muted looping video canvas overlay for animated artwork in Now Playing. */
@OptIn(UnstableApi::class)
@Composable
fun CanvasVideoOverlay(
    videoUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
            prepare()
            playWhenReady = isPlaying
        }
    }

    DisposableEffect(isPlaying) {
        player.playWhenReady = isPlaying
        onDispose {}
    }

    DisposableEffect(videoUrl) {
        onDispose {
            runCatching {
                player.setVideoTextureView(null)
                player.stop()
                player.release()
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).also { tv ->
                player.setVideoTextureView(tv)
            }
        },
        modifier = modifier.alpha(0.9f),
    )
}
