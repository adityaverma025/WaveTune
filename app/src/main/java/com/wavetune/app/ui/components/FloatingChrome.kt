package com.wavetune.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavetune.app.data.model.Track
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveIcons
import com.wavetune.app.ui.theme.WaveMotion
import com.wavetune.app.ui.theme.WaveRadii
import com.wavetune.app.ui.theme.liquidGlass

/** 4 clean primary tabs: Home · Search (Explore fused inside) · Library · Room. */
enum class NavTab(val route: String, val label: String, val icon: ImageVector, val activeIcon: ImageVector) {
    HOME("home", "Home", WaveIcons.Home, WaveIcons.HomeFilled),
    SEARCH("search", "Search", WaveIcons.Search, WaveIcons.Search),
    LIBRARY("library", "Library", WaveIcons.Library, WaveIcons.Library),
    ROOM("rooms", "Room", WaveIcons.Room, WaveIcons.Room),
}

@Composable
fun FloatingBottomChrome(
    currentRoute: String?,
    currentTrack: Track?,
    isPlaying: Boolean,
    progressFraction: Float,
    inRoom: Boolean = false,
    onSelectTab: (NavTab) -> Unit,
    onSearchDoubleTap: () -> Unit,
    onExpandNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastSearchTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.65f),
                    1.0f to Color.Black.copy(alpha = 0.92f),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = currentTrack != null,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260, easing = WaveMotion.Standard)) { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 },
            ) {
                if (currentTrack != null) {
                    MiniPlayerBar(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        progressFraction = progressFraction,
                        onClick = onExpandNowPlaying,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                    )
                }
            }

            // Sleek 4-tab floating Liquid-Glass pill (Home · Search · Library · Room)
            val pillShape = RoundedCornerShape(WaveRadii.Pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .liquidGlass(shape = pillShape, blurRadius = 14.dp, topHighlightAlpha = 0.36f)
                    .padding(5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavTab.entries.forEach { tab ->
                    val selected = when (tab) {
                        NavTab.HOME -> currentRoute == NavTab.HOME.route
                        NavTab.SEARCH -> currentRoute == NavTab.SEARCH.route
                        NavTab.LIBRARY -> currentRoute in listOf("library", "liked", "downloads", "local_music", "replay", "import") ||
                            currentRoute?.startsWith("local_playlist") == true
                        NavTab.ROOM -> currentRoute == NavTab.ROOM.route
                    }
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (pressed) 0.92f else 1f,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                        label = "tabScale",
                    )
                    val tint by animateColorAsState(
                        if (selected) WaveColors.InkHi else WaveColors.InkDim,
                        tween(160, easing = WaveMotion.Standard),
                        label = "tabTint",
                    )
                    val bg by animateColorAsState(
                        if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                        tween(180, easing = WaveMotion.Standard),
                        label = "tabBg",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(RoundedCornerShape(WaveRadii.Pill))
                            .background(bg)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (tab == NavTab.SEARCH) {
                                    val now = System.currentTimeMillis()
                                    val isDoubleTap = (now - lastSearchTapMs) < 340L
                                    lastSearchTapMs = if (isDoubleTap) 0L else now
                                    onSelectTab(tab)
                                    if (isDoubleTap) onSearchDoubleTap()
                                } else {
                                    onSelectTab(tab)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (selected) tab.activeIcon else tab.icon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(21.dp),
                                )
                                if (tab == NavTab.ROOM && inRoom) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                }
                            }
                            Text(
                                text = tab.label,
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    progressFraction: Float,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .liquidGlass(shape = shape, blurRadius = 14.dp, topHighlightAlpha = 0.38f)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArtwork(
                url = track.artwork,
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(9.dp),
                targetPx = 192,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = WaveColors.InkHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, fontSize = 12.sp, color = WaveColors.InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (isPlaying) WaveIcons.Pause else WaveIcons.Play, if (isPlaying) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(21.dp))
            }
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onNext),
                contentAlignment = Alignment.Center,
            ) {
                Icon(WaveIcons.SkipNext, "Next", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(Color.White),
            )
        }
    }
}
