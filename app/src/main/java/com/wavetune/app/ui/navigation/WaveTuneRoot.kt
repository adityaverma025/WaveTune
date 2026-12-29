package com.wavetune.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wavetune.app.data.model.DownloadStatus
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.network.AppUpdater
import com.wavetune.app.data.network.RoomsClient
import com.wavetune.app.data.network.YtmClient
import com.wavetune.app.data.store.AppStore
import com.wavetune.app.data.store.OfflineDownloadManager
import com.wavetune.app.player.PlayerController
import com.wavetune.app.ui.components.FloatingBottomChrome
import com.wavetune.app.ui.components.LaunchIntro
import com.wavetune.app.ui.components.NavTab
import com.wavetune.app.ui.components.OfflineBanner
import com.wavetune.app.ui.components.QueueSheet
import com.wavetune.app.ui.components.SongActionsSheet
import com.wavetune.app.ui.components.rememberIsOnline
import com.wavetune.app.ui.screens.AlbumScreen
import com.wavetune.app.ui.screens.ArtistScreen
import com.wavetune.app.ui.screens.CollectionDetailScreen
import com.wavetune.app.ui.screens.DownloadsScreen
import com.wavetune.app.ui.screens.HomeScreen
import com.wavetune.app.ui.screens.LibraryScreen
import com.wavetune.app.ui.screens.LocalMusicScreen
import com.wavetune.app.ui.screens.NowPlayingSheet
import com.wavetune.app.ui.screens.PlaylistImportScreen
import com.wavetune.app.ui.screens.RemotePlaylistScreen
import com.wavetune.app.ui.screens.ReplayScreen
import com.wavetune.app.ui.screens.RoomsScreen
import com.wavetune.app.ui.screens.SearchScreen
import com.wavetune.app.ui.screens.SettingsScreen
import com.wavetune.app.ui.theme.LocalHazeState
import com.wavetune.app.ui.theme.WaveColors
import com.wavetune.app.ui.theme.WaveMotion
import com.wavetune.app.ui.theme.WaveRadii
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.net.URLDecoder
import java.net.URLEncoder

@Composable
fun WaveTuneRoot(
    store: AppStore,
    player: PlayerController,
    downloads: OfflineDownloadManager,
    rooms: RoomsClient,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val settings by store.settings.collectAsState()
    val liked by store.liked.collectAsState()
    val playlists by store.playlists.collectAsState()
    val recents by store.recents.collectAsState()
    val history by store.history.collectAsState()
    val recentSearches by store.recentSearches.collectAsState()
    val downloadItems by store.downloads.collectAsState()
    val roomState by rooms.room.collectAsState()
    val roomMode by rooms.mode.collectAsState()
    val roomHostAddress by rooms.hostAddress.collectAsState()
    val isRoomHost by rooms.isHost.collectAsState()
    val roomStatus by rooms.status.collectAsState()
    val playback by player.state.collectAsState()
    val positionMs by player.positionMs.collectAsState()
    val availableUpdate by AppUpdater.availableUpdate.collectAsState()

    val hazeState = rememberHazeState()
    var showIntro by remember { mutableStateOf(true) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var actionsTrack by remember { mutableStateOf<Track?>(null) }
    var pendingSearchQuery by remember { mutableStateOf<String?>(null) }
    var searchFocusSignal by remember { mutableStateOf(0) }
    val isOnline = rememberIsOnline()
    var offlineBannerDismissed by remember(isOnline) { mutableStateOf(false) }

    // Warm up YouTube Music moods & covers in the background so Search's vinyl canvas opens instant!
    LaunchedEffect(Unit) {
        runCatching { AppUpdater.checkForUpdates(manual = false) }
        runCatching { YtmClient.getExploreMoods() }
    }

    BackHandler(enabled = showNowPlaying) { showNowPlaying = false }

    fun enc(id: String) = URLEncoder.encode(id, "UTF-8")
    fun dec(id: String) = runCatching { URLDecoder.decode(id, "UTF-8") }.getOrDefault(id)

    fun openTab(tab: NavTab) {
        if (tab == NavTab.HOME) {
            // Always return straight to Home even from nested screens like Replay / Downloads / Album!
            val popped = navController.popBackStack(NavTab.HOME.route, inclusive = false)
            if (!popped) {
                navController.navigate(NavTab.HOME.route) {
                    popUpTo(navController.graph.startDestinationId) { inclusive = false }
                    launchSingleTop = true
                }
            }
            return
        }
        navController.navigate(tab.route) {
            popUpTo(NavTab.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val progressFraction = if (playback.durationMs > 0) (positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
    val savedCount = downloadItems.count { it.status == DownloadStatus.DONE }

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(modifier = Modifier.fillMaxSize().background(WaveColors.Base)) {
            NavHost(
                navController = navController,
                startDestination = NavTab.HOME.route,
                modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
            ) {
                composable(NavTab.HOME.route) {
                    HomeScreen(
                        recents = recents,
                        liked = liked,
                        history = history,
                        currentTrack = playback.currentTrack,
                        isPlaying = playback.isPlaying,
                        updateAvailable = availableUpdate != null,
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onOpenAlbum = { id -> navController.navigate("album/${enc(id)}") },
                        onOpenArtist = { id -> navController.navigate("artist/${enc(id)}") },
                        onOpenPlaylist = { id -> navController.navigate("playlist/${enc(id)}") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenReplay = { navController.navigate("replay") },
                        onSearchMood = { q -> pendingSearchQuery = q; openTab(NavTab.SEARCH) },
                    )
                }

                composable(NavTab.SEARCH.route) {
                    SearchScreen(
                        initialQuery = pendingSearchQuery,
                        focusSignal = searchFocusSignal,
                        recentSearches = recentSearches,
                        recents = recents,
                        history = history,
                        onConsumeInitialQuery = { pendingSearchQuery = null },
                        onRecordSearch = store::recordSearch,
                        onRemoveRecent = store::removeRecentSearch,
                        onClearRecents = store::clearRecentSearches,
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onOpenAlbum = { id -> navController.navigate("album/${enc(id)}") },
                        onOpenArtist = { id -> navController.navigate("artist/${enc(id)}") },
                        onOpenPlaylist = { id -> navController.navigate("playlist/${enc(id)}") },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable(NavTab.LIBRARY.route) {
                    LibraryScreen(
                        liked = liked,
                        playlists = playlists,
                        recents = recents,
                        downloadCount = savedCount,
                        updateAvailable = availableUpdate != null,
                        onOpenLiked = { navController.navigate("liked") },
                        onOpenDownloads = { navController.navigate("downloads") },
                        onOpenLocalMusic = { navController.navigate("local_music") },
                        onOpenReplay = { navController.navigate("replay") },
                        onOpenImport = { navController.navigate("import") },
                        onOpenRooms = { navController.navigate("rooms") },
                        onOpenLocalPlaylist = { id -> navController.navigate("local_playlist/${enc(id)}") },
                        onCreatePlaylist = { name -> store.createPlaylist(name) },
                        onDeletePlaylist = { id -> store.deletePlaylist(id) },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onOpenSettings = { navController.navigate("settings") },
                    )
                }

                composable("downloads") {
                    DownloadsScreen(
                        downloads = downloadItems,
                        onBack = { navController.popBackStack() },
                        onPlayOffline = { t, q -> player.playTrack(t, q) },
                        onCancelOrRemove = { id -> downloads.remove(id) },
                        onRetry = { t -> downloads.enqueue(t) },
                    )
                }

                composable("local_music") {
                    LocalMusicScreen(
                        filterNonMusic = settings.filterNonMusicAudio,
                        onToggleFilter = { v -> store.updateSettings { it.copy(filterNonMusicAudio = v) } },
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                    )
                }

                composable("replay") {
                    ReplayScreen(
                        computeReplay = store::computeReplay,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("import") {
                    PlaylistImportScreen(
                        onCreatePlaylist = { name, tracks -> store.createPlaylist(name, tracks) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("rooms") {
                    RoomsScreen(
                        room = roomState,
                        modeLabel = roomMode?.label,
                        hostAddress = roomHostAddress,
                        isHost = isRoomHost,
                        status = roomStatus,
                        currentTrack = playback.currentTrack,
                        onCreate = { hostOnly ->
                            rooms.startRoom(
                                hostOnly = hostOnly,
                                currentTrack = playback.currentTrack,
                                queue = playback.queue,
                                positionMs = positionMs,
                                isPlaying = playback.isPlaying,
                            )
                        },
                        onJoin = rooms::joinRoom,
                        onToggleHostOnly = rooms::setHostOnly,
                        onLeave = { rooms.leaveRoom() },
                        onBack = null,
                    )
                }

                composable("liked") {
                    CollectionDetailScreen(
                        title = "Liked Songs",
                        subtitle = "${liked.size} songs",
                        artworkUrl = liked.firstOrNull()?.artwork,
                        tracks = liked,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onShufflePlay = { list -> val s = list.shuffled(); player.playTrack(s.first(), s) },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable("local_playlist/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val id = dec(entry.arguments?.getString("id").orEmpty())
                    val pl = playlists.firstOrNull { it.id == id }
                    CollectionDetailScreen(
                        title = pl?.name ?: "Playlist",
                        subtitle = "${pl?.tracks?.size ?: 0} songs",
                        artworkUrl = pl?.tracks?.firstOrNull()?.artwork,
                        tracks = pl?.tracks.orEmpty(),
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onShufflePlay = { list -> val s = list.shuffled(); player.playTrack(s.first(), s) },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable("album/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val id = dec(entry.arguments?.getString("id").orEmpty())
                    AlbumScreen(
                        albumId = id,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onShufflePlay = { list -> val s = list.shuffled(); player.playTrack(s.first(), s) },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable("artist/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val id = dec(entry.arguments?.getString("id").orEmpty())
                    ArtistScreen(
                        artistId = id,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onOpenAlbum = { aid -> navController.navigate("album/${enc(aid)}") },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable("playlist/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    val id = dec(entry.arguments?.getString("id").orEmpty())
                    RemotePlaylistScreen(
                        playlistId = id,
                        onBack = { navController.popBackStack() },
                        onPlayTrack = { t, q -> player.playTrack(t, q) },
                        onShufflePlay = { list -> val s = list.shuffled(); player.playTrack(s.first(), s) },
                        onTrackMore = { actionsTrack = it },
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        settings = settings,
                        eqStatus = playback.eqStatus,
                        onUpdate = store::updateSettings,
                        onExportBackup = store::exportBackupJson,
                        onImportBackup = store::importBackupJson,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            if (currentRoute != "settings") {
                FloatingBottomChrome(
                    currentRoute = currentRoute,
                    currentTrack = playback.currentTrack,
                    isPlaying = playback.isPlaying,
                    progressFraction = progressFraction,
                    inRoom = roomState != null,
                    onSelectTab = ::openTab,
                    onSearchDoubleTap = { searchFocusSignal++ },
                    onExpandNowPlaying = { showNowPlaying = true },
                    onTogglePlayPause = player::togglePlayPause,
                    onNext = player::next,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            AnimatedVisibility(
                visible = showNowPlaying && playback.currentTrack != null,
                enter = slideInVertically(tween(340, easing = WaveMotion.Handover)) { it } + fadeIn(tween(240)),
                exit = slideOutVertically(tween(280, easing = WaveMotion.Standard)) { it } + fadeOut(tween(180)),
            ) {
                NowPlayingSheet(
                    state = playback.copy(positionMs = positionMs),
                    isLiked = store.isLiked(playback.currentTrack?.id),
                    autoplayEnabled = settings.autoplay,
                    onDismiss = { showNowPlaying = false },
                    onTogglePlayPause = player::togglePlayPause,
                    onPrev = player::previous,
                    onNext = player::next,
                    onSeek = player::seekTo,
                    onToggleLike = { playback.currentTrack?.let(store::toggleLike) },
                    onToggleShuffle = player::toggleShuffle,
                    onCycleRepeat = player::cycleRepeat,
                    onToggleAutoplay = { store.updateSettings { it.copy(autoplay = !it.autoplay) } },
                    onOpenQueue = { showQueue = true },
                    onOpenMore = { actionsTrack = playback.currentTrack },
                    onOpenAlbum = { albumId ->
                        showNowPlaying = false
                        if (!albumId.isNullOrBlank()) {
                            navController.navigate("album/${enc(albumId)}")
                        } else {
                            playback.currentTrack?.let { t ->
                                pendingSearchQuery = "${t.title} ${t.artist}"
                                openTab(NavTab.SEARCH)
                            }
                        }
                    },
                    onOpenArtist = { idOrName, isId ->
                        showNowPlaying = false
                        if (isId) {
                            navController.navigate("artist/${enc(idOrName)}")
                        } else {
                            pendingSearchQuery = idOrName
                            openTab(NavTab.SEARCH)
                        }
                    },
                )
            }

            OfflineBanner(
                visible = !isOnline && !offlineBannerDismissed && currentRoute !in listOf("downloads", "local_music") && !showNowPlaying,
                onOpenDownloads = { offlineBannerDismissed = true; navController.navigate("downloads") },
                onOpenLocalMusic = { offlineBannerDismissed = true; navController.navigate("local_music") },
                onDismiss = { offlineBannerDismissed = true },
                modifier = Modifier.align(Alignment.TopCenter),
            )

            AnimatedVisibility(
                visible = playback.toastMessage != null,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it },
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp),
            ) {
                playback.toastMessage?.let { msg ->
                    Box(modifier = Modifier.clip(RoundedCornerShape(WaveRadii.Pill)).background(Color(0xE8242428)).padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(msg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }

            if (showQueue) {
                QueueSheet(
                    state = playback,
                    onDismiss = { showQueue = false },
                    onPlayIndex = { player.playAtIndex(it) },
                    onMove = player::moveQueueItem,
                    onRemove = player::removeFromQueue,
                    onClear = player::clearQueue,
                    onPlayTrack = { t -> player.playTrack(t, listOf(t) + playback.autoplayQueue.filterNot { it.id == t.id }) },
                )
            }

            actionsTrack?.let { track ->
                SongActionsSheet(
                    track = track,
                    isLiked = store.isLiked(track.id),
                    isDownloaded = store.localPathFor(track.id) != null,
                    playlists = playlists,
                    onDismiss = { actionsTrack = null },
                    onToggleLike = { store.toggleLike(track) },
                    onDownload = {
                        downloads.enqueue(track)
                        player.showToast("Downloading for offline playback…")
                    },
                    onPlayNext = { player.playNext(track) },
                    onAddToQueue = { player.addToQueue(track) },
                    onAddToPlaylist = { pid -> store.addTrackToPlaylist(pid, track); player.showToast("Added to playlist") },
                    onCreatePlaylistWithTrack = { store.createPlaylist(track.title, listOf(track)); player.showToast("Created playlist") },
                    onGoToArtist = track.artistId?.let { aid -> { showNowPlaying = false; navController.navigate("artist/${enc(aid)}") } },
                    onGoToAlbum = track.albumId?.let { albid -> { showNowPlaying = false; navController.navigate("album/${enc(albid)}") } },
                    onSetSleepTimer = player::setSleepTimer,
                )
            }
            if (showIntro) {
                LaunchIntro(
                    reduceMotion = settings.reduceAnimation,
                    onFinished = { showIntro = false },
                )
            }
        }
    }
}
