package com.wavetune.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.wavetune.app.data.model.ArtworkUrls
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveRadii

/** Cover art with automatic URL upgrading and ByTune's 1px white@15% hairline border. */
@Composable
fun CoverArtwork(
    url: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(WaveRadii.Card),
    targetPx: Int = 544,
    showBorder: Boolean = true,
) {
    val upgraded = ArtworkUrls.upgrade(url, targetPx)
    Box(
        modifier = modifier
            .clip(shape)
            .background(WaveColors.Panel)
            .then(
                if (showBorder) Modifier.border(0.75.dp, WaveColors.ArtworkHairline, shape)
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (upgraded.isNotBlank()) {
            AsyncImage(
                model = upgraded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = WaveIcons.Sparkles,
                contentDescription = null,
                tint = WaveColors.InkGhost,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun TrackRowArtwork(url: String?, size: Dp = 52.dp, radius: Dp = WaveRadii.Row) {
    CoverArtwork(
        url = url,
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(radius),
        targetPx = 256,
    )
}
