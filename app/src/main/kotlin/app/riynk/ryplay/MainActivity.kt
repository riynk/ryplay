package app.riynk.ryplay

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.riynk.ryplay.data.MediaStoreMusicRepository
import app.riynk.ryplay.data.MusicPlaylist
import app.riynk.ryplay.data.PlaylistRepository
import app.riynk.ryplay.data.Track
import app.riynk.ryplay.playback.MusicPlaybackService
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.glass
import com.moriafly.salt.ui.material.glassSource
import com.moriafly.salt.ui.material.rememberGlassSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SaltTheme(configs = SaltConfigs.default(isDarkTheme = true)) {
                RYPLAYApp()
            }
        }
    }
}

private val pageBackground = Color(0xFF0B0D12)
private val mainText = Color(0xFFF4F5FA)
private val mutedText = Color(0xFF9BA2B3)
private val accentColor = Color(0xFFB7C5FF)

@OptIn(UnstableSaltUiApi::class, UnstableApi::class)
@Composable
private fun RYPLAYApp() {
    val context = LocalContext.current
    val glassSource = rememberGlassSource()
    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var playlists by remember(context) { mutableStateOf(PlaylistRepository.load(context)) }
    val coroutineScope = rememberCoroutineScope()
    var permissionDenied by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf("Songs") }
    var searchQuery by remember { mutableStateOf("") }
    var nowPlayingOpen by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(audioPermission)
    }

    fun refreshLibrary() {
        if (!hasPermission) return
        coroutineScope.launch {
            isLoading = true
            try {
                tracks = MediaStoreMusicRepository.load(context)
            } finally {
                isLoading = false
            }
        }
    }

    fun savePlaylists(updated: List<MusicPlaylist>) {
        playlists = updated
        PlaylistRepository.save(context, updated)
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) refreshLibrary()
    }

    val sessionToken = remember(context) {
        SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
    }
    val controllerFuture = remember(sessionToken) {
        MediaController.Builder(context, sessionToken).buildAsync()
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(controllerFuture) {
        controllerFuture.addListener(
            { controller = runCatching { controllerFuture.get() }.getOrNull() },
            ContextCompat.getMainExecutor(context)
        )
        onDispose { MediaController.releaseFuture(controllerFuture) }
    }

    var currentMediaId by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    var activeQueue by remember { mutableStateOf<List<Track>>(emptyList()) }
    var sleepTimerActive by remember { mutableStateOf(false) }
    var sleepTimerJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(controller) {
        val activeController = controller
        if (activeController == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    currentMediaId = player.currentMediaItem?.mediaId
                    isPlaying = player.isPlaying
                    durationMs = player.duration.coerceAtLeast(0L)
                    positionMs = player.currentPosition.coerceAtLeast(0L)
                    shuffleEnabled = player.shuffleModeEnabled
                    repeatMode = player.repeatMode
                }

                override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                    isPlaying = isPlayingNow
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabledNow: Boolean) {
                    shuffleEnabled = shuffleModeEnabledNow
                }

                override fun onRepeatModeChanged(repeatModeNow: Int) {
                    repeatMode = repeatModeNow
                }
            }
            activeController.addListener(listener)
            currentMediaId = activeController.currentMediaItem?.mediaId
            isPlaying = activeController.isPlaying
            durationMs = activeController.duration.coerceAtLeast(0L)
            shuffleEnabled = activeController.shuffleModeEnabled
            repeatMode = activeController.repeatMode
            onDispose { activeController.removeListener(listener) }
        }
    }

    LaunchedEffect(controller, currentMediaId) {
        while (controller != null) {
            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            delay(350)
        }
    }

    val currentTrack = tracks.firstOrNull { it.id.toString() == currentMediaId }
    val visibleTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.artist.contains(searchQuery, ignoreCase = true) ||
                it.album.contains(searchQuery, ignoreCase = true)
        }
    }

    fun mediaItem(track: Track): MediaItem = MediaItem.Builder()
        .setMediaId(track.id.toString())
        .setUri(track.contentUri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.artworkUri)
                .build()
        )
        .build()

    fun playTracks(queue: List<Track>, startIndex: Int) {
        val activeController = controller ?: return
        if (queue.isEmpty()) return
        val safeIndex = startIndex.coerceIn(queue.indices)
        activeQueue = queue
        activeController.setMediaItems(queue.map(::mediaItem), safeIndex, 0L)
        activeController.prepare()
        activeController.play()
    }

    fun togglePlayback() {
        val activeController = controller ?: return
        if (activeController.isPlaying) activeController.pause() else activeController.play()
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerActive = minutes != null
        if (minutes != null) {
            sleepTimerJob = coroutineScope.launch {
                delay(minutes * 60_000L)
                controller?.pause()
                sleepTimerActive = false
                sleepTimerJob = null
            }
        }
    }

    BackHandler(enabled = nowPlayingOpen) {
        nowPlayingOpen = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF151A29), pageBackground, Color(0xFF090A0F))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        AnimatedContent(
            targetState = nowPlayingOpen && currentTrack != null,
            transitionSpec = {
                if (targetState) {
                    (slideInVertically(
                        initialOffsetY = { height -> height / 4 },
                        animationSpec = tween(320)
                    ) + fadeIn(animationSpec = tween(240))) togetherWith
                        fadeOut(animationSpec = tween(160))
                } else {
                    fadeIn(animationSpec = tween(240)) togetherWith
                        (slideOutVertically(
                            targetOffsetY = { height -> height / 4 },
                            animationSpec = tween(320)
                        ) + fadeOut(animationSpec = tween(180)))
                }
            },
            label = "player-screen-transition"
        ) { showNowPlaying ->
            if (showNowPlaying && currentTrack != null) {
                NowPlayingScreen(
                    track = currentTrack,
                    queue = activeQueue,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    sleepTimerActive = sleepTimerActive,
                    onBack = { nowPlayingOpen = false },
                    onToggle = ::togglePlayback,
                    onPrevious = { controller?.seekToPreviousMediaItem() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onSeek = { value -> controller?.seekTo(value) },
                    onToggleShuffle = {
                        controller?.let { active -> active.shuffleModeEnabled = !active.shuffleModeEnabled }
                    },
                    onCycleRepeat = {
                        controller?.let { active ->
                            active.repeatMode = when (active.repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                        }
                    },
                    onSelectQueueItem = { index ->
                        controller?.let { active ->
                            active.seekTo(index, 0L)
                            active.play()
                        }
                    },
                    onSetSleepTimer = ::setSleepTimer
                )
            } else {
                LibraryScreen(
                    glassSource = glassSource,
                    tracks = tracks,
                    visibleTracks = visibleTracks,
                    currentTrack = currentTrack,
                    selectedSection = selectedSection,
                    searchQuery = searchQuery,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isLoading = isLoading,
                    hasPermission = hasPermission,
                    permissionDenied = permissionDenied,
                    onRequestPermission = { permissionLauncher.launch(audioPermission) },
                    onSectionChange = { selectedSection = it },
                    onSearchChange = { searchQuery = it },
                    playlists = playlists,
                    onPlayTracks = { queue, startIndex -> playTracks(queue, startIndex) },
                    onRescan = ::refreshLibrary,
                    onCreatePlaylist = { rawName ->
                        val name = rawName.trim()
                        if (name.isNotEmpty() && playlists.none { it.name.equals(name, ignoreCase = true) }) {
                            savePlaylists(playlists + MusicPlaylist(UUID.randomUUID().toString(), name, emptyList()))
                            selectedSection = "Playlists"
                        }
                    },
                    onAddTrackToPlaylist = { track, playlistId ->
                        val updated = playlists.map { playlist ->
                            if (playlist.id == playlistId && track.id !in playlist.trackIds) {
                                playlist.copy(trackIds = playlist.trackIds + track.id)
                            } else playlist
                        }
                        savePlaylists(updated)
                    },
                    onPlayPlaylist = { playlist ->
                        val byId = tracks.associateBy { it.id }
                        val queue = playlist.trackIds.mapNotNull { byId[it] }
                        if (queue.isNotEmpty()) playTracks(queue, 0)
                    },
                    onOpenNowPlaying = { nowPlayingOpen = true },
                    onTogglePlayback = ::togglePlayback
                )
            }
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun LibraryScreen(
    glassSource: com.moriafly.salt.ui.material.GlassSource,
    tracks: List<Track>,
    visibleTracks: List<Track>,
    currentTrack: Track?,
    selectedSection: String,
    searchQuery: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isLoading: Boolean,
    hasPermission: Boolean,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
    onSectionChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    playlists: List<MusicPlaylist>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onRescan: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (Track, String) -> Unit,
    onPlayPlaylist: (MusicPlaylist) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayback: () -> Unit
) {
    var drawerOpen by remember { mutableStateOf(false) }
    var createPlaylistOpen by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    val trackById = remember(tracks) { tracks.associateBy { it.id } }
    var sortMode by remember { mutableStateOf("Title") }
    val sortModes = listOf("Title", "Artist", "Album", "Duration")
    val sortedTracks = remember(visibleTracks, sortMode) {
        when (sortMode) {
            "Artist" -> visibleTracks.sortedBy { it.artist.lowercase() }
            "Album" -> visibleTracks.sortedBy { it.album.lowercase() }
            "Duration" -> visibleTracks.sortedBy { it.durationMs }
            else -> visibleTracks.sortedBy { it.title.lowercase() }
        }
    }
    val albums = remember(visibleTracks) {
        visibleTracks.groupBy { it.album to it.artist }.toList()
    }
    val artists = remember(visibleTracks) {
        visibleTracks.groupBy { it.artist }.toList()
    }
    val folders = remember(visibleTracks) {
        visibleTracks.groupBy { it.folder }.toList()
    }
    val sectionTitle = when (selectedSection) {
        "Albums" -> "Albums"
        "Artists" -> "Artists"
        "Folders" -> "Folders"
        "Playlists" -> "Playlists"
        else -> "Songs"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(glassSource)
                .padding(start = 18.dp, top = 15.dp, end = 18.dp, bottom = 96.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryIconButton(symbol = "menu", onClick = { drawerOpen = true })
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        "RYPLAY",
                        style = TextStyle(
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.2.sp
                        )
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        sectionTitle,
                        style = TextStyle(
                            color = mainText,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                LibraryIconButton(symbol = "refresh", onClick = onRescan)
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(15.dp))
                    .background(Color.White.copy(alpha = 0.065f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RyplayIcon(name = "search", color = mutedText, size = 19.dp)
                Spacer(Modifier.width(9.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isBlank()) {
                        BasicText(
                            "Search songs, albums, artists",
                            style = TextStyle(color = mutedText, fontSize = 13.sp)
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = mainText, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    when (selectedSection) {
                        "Albums" -> "${albums.size} albums"
                        "Artists" -> "${artists.size} artists"
                        "Folders" -> "${folders.size} folders"
                        else -> "${sortedTracks.size} songs"
                    },
                    style = TextStyle(color = mutedText, fontSize = 11.sp)
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val next = (sortModes.indexOf(sortMode) + 1) % sortModes.size
                            sortMode = sortModes[next]
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    BasicText(
                        "↕  $sortMode",
                        style = TextStyle(color = mutedText, fontSize = 11.sp)
                    )
                }
            }

            Spacer(Modifier.height(5.dp))

            when {
                !hasPermission -> {
                    EmptyLibraryState(
                        title = if (permissionDenied) "Audio access is off" else "Allow music access",
                        message = "RYPLAY needs audio permission to read songs stored on this device.",
                        action = "Grant permission",
                        onAction = onRequestPermission
                    )
                }
                isLoading -> EmptyLibraryState(
                    title = "Scanning your music",
                    message = "Reading audio files and album information from this device."
                )
                tracks.isEmpty() -> EmptyLibraryState(
                    title = "No music found",
                    message = "Add audio files to your device, then scan your library again.",
                    action = "Scan music",
                    onAction = onRescan
                )
                selectedSection == "Songs" -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(sortedTracks, key = { _, track -> track.id }) { index, track ->
                            TrackRow(
                                track = track,
                                active = currentTrack?.id == track.id,
                                onClick = { onPlayTracks(sortedTracks, index) },
                                onMore = { trackForPlaylist = track }
                            )
                        }
                    }
                }
                selectedSection == "Albums" -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(albums, key = { it.first.first + it.first.second }) { album ->
                            CollectionRow(
                                title = album.first.first,
                                subtitle = "${album.first.second}  •  ${album.second.size} tracks",
                                artwork = album.second.firstOrNull()?.artworkUri,
                                onClick = { onPlayTracks(album.second, 0) }
                            )
                        }
                    }
                }
                selectedSection == "Artists" -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(artists, key = { it.first }) { artist ->
                            CollectionRow(
                                title = artist.first,
                                subtitle = "${artist.second.size} tracks",
                                artwork = artist.second.firstOrNull()?.artworkUri,
                                onClick = { onPlayTracks(artist.second, 0) }
                            )
                        }
                    }
                }
                selectedSection == "Playlists" -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable { createPlaylistOpen = true }
                                    .padding(horizontal = 9.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText("+", style = TextStyle(color = accentColor, fontSize = 22.sp))
                                Spacer(Modifier.width(12.dp))
                                BasicText(
                                    "Create playlist",
                                    style = TextStyle(color = mainText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                        items(playlists, key = { it.id }) { playlist ->
                            val artwork = playlist.trackIds.firstNotNullOfOrNull { trackById[it]?.artworkUri }
                            CollectionRow(
                                title = playlist.name,
                                subtitle = "${playlist.trackIds.size} tracks",
                                artwork = artwork,
                                onClick = { onPlayPlaylist(playlist) }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(folders, key = { it.first }) { folder ->
                            CollectionRow(
                                title = folder.first.substringAfterLast('/').ifBlank { folder.first },
                                subtitle = "${folder.second.size} tracks",
                                artwork = folder.second.firstOrNull()?.artworkUri,
                                onClick = { onPlayTracks(folder.second, 0) }
                            )
                        }
                    }
                }
            }
        }

        if (currentTrack != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                MiniPlayer(
                    glassSource = glassSource,
                    track = currentTrack,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onOpen = onOpenNowPlaying,
                    onToggle = onTogglePlayback
                )
            }
        }

        if (createPlaylistOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { createPlaylistOpen = false }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.86f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF171C27))
                    .padding(20.dp)
            ) {
                BasicText(
                    "New playlist",
                    style = TextStyle(color = mainText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(14.dp))
                BasicTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = mainText, fontSize = 14.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .padding(horizontal = 13.dp, vertical = 12.dp)
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionChip(
                        label = "Cancel",
                        selected = false,
                        onClick = { createPlaylistOpen = false }
                    )
                    SectionChip(
                        label = "Create",
                        selected = true,
                        onClick = {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            createPlaylistOpen = false
                        }
                    )
                }
            }
        }

        if (trackForPlaylist != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { trackForPlaylist = null }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.86f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF171C27))
                    .padding(18.dp)
            ) {
                BasicText(
                    "Add to playlist",
                    style = TextStyle(color = mainText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(13.dp))
                if (playlists.isEmpty()) {
                    BasicText(
                        "Create a playlist first to save this song.",
                        style = TextStyle(color = mutedText, fontSize = 13.sp)
                    )
                    Spacer(Modifier.height(12.dp))
                    SectionChip(
                        label = "Create playlist",
                        selected = true,
                        onClick = {
                            trackForPlaylist = null
                            createPlaylistOpen = true
                            onSectionChange("Playlists")
                        }
                    )
                } else {
                    playlists.forEach { playlist ->
                        LibraryDrawerItem("♫", playlist.name, false) {
                            trackForPlaylist?.let { onAddTrackToPlaylist(it, playlist.id) }
                            trackForPlaylist = null
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionChip(
                    label = "Cancel",
                    selected = false,
                    onClick = { trackForPlaylist = null }
                )
            }
        }

        if (drawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable { drawerOpen = false }
            )
            Column(
                modifier = Modifier
                    .width(292.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF11151D))
                    .padding(horizontal = 18.dp, vertical = 24.dp)
            ) {
                BasicText(
                    "RYPLAY",
                    style = TextStyle(
                        color = mainText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                )
                Spacer(Modifier.height(5.dp))
                BasicText(
                    "Your local music",
                    style = TextStyle(color = mutedText, fontSize = 12.sp)
                )
                Spacer(Modifier.height(26.dp))

                LibraryDrawerItem("music", "Songs", selectedSection == "Songs") {
                    onSectionChange("Songs")
                    drawerOpen = false
                }
                LibraryDrawerItem("album", "Albums", selectedSection == "Albums") {
                    onSectionChange("Albums")
                    drawerOpen = false
                }
                LibraryDrawerItem("artist", "Artists", selectedSection == "Artists") {
                    onSectionChange("Artists")
                    drawerOpen = false
                }
                LibraryDrawerItem("folder", "Folders", selectedSection == "Folders") {
                    onSectionChange("Folders")
                    drawerOpen = false
                }
                LibraryDrawerItem("playlist", "Playlists", selectedSection == "Playlists") {
                    onSectionChange("Playlists")
                    drawerOpen = false
                }

                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable {
                            drawerOpen = false
                            onRescan()
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RyplayIcon(name = "refresh", color = accentColor, size = 18.dp)
                        Spacer(Modifier.width(12.dp))
                        BasicText(
                            "Scan music",
                            style = TextStyle(color = mainText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                BasicText(
                    "RYPLAY • Offline music",
                    style = TextStyle(color = mutedText.copy(alpha = 0.7f), fontSize = 10.sp)
                )
            }
        }
    }
}

@Composable
private fun RyplayIcon(
    name: String,
    color: Color,
    size: androidx.compose.ui.unit.Dp = 24.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val unit = this.size.minDimension
        val strokeWidth = unit * 0.085f
        val line = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        fun point(x: Float, y: Float) = Offset(unit * x, unit * y)
        fun strokePath(points: List<Offset>) {
            if (points.size < 2) return
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, color, style = line)
        }
        fun filledPath(points: List<Offset>) {
            if (points.size < 3) return
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(path, color)
        }

        when (name) {
            "menu" -> {
                listOf(0.25f, 0.5f, 0.75f).forEach { y ->
                    drawLine(color, point(0.18f, y), point(0.82f, y), strokeWidth, cap = line.cap)
                }
            }
            "search" -> {
                drawCircle(color, unit * 0.27f, point(0.42f, 0.42f), style = line)
                drawLine(color, point(0.62f, 0.62f), point(0.84f, 0.84f), strokeWidth, cap = line.cap)
            }
            "play" -> filledPath(listOf(point(0.34f, 0.2f), point(0.78f, 0.5f), point(0.34f, 0.8f)))
            "pause" -> {
                drawRoundRect(color, point(0.25f, 0.2f), androidx.compose.ui.geometry.Size(unit * 0.18f, unit * 0.6f), androidx.compose.ui.geometry.CornerRadius(unit * 0.04f))
                drawRoundRect(color, point(0.57f, 0.2f), androidx.compose.ui.geometry.Size(unit * 0.18f, unit * 0.6f), androidx.compose.ui.geometry.CornerRadius(unit * 0.04f))
            }
            "previous" -> {
                drawLine(color, point(0.22f, 0.22f), point(0.22f, 0.78f), strokeWidth, cap = line.cap)
                filledPath(listOf(point(0.75f, 0.2f), point(0.38f, 0.5f), point(0.75f, 0.8f)))
            }
            "next" -> {
                drawLine(color, point(0.78f, 0.22f), point(0.78f, 0.78f), strokeWidth, cap = line.cap)
                filledPath(listOf(point(0.25f, 0.2f), point(0.62f, 0.5f), point(0.25f, 0.8f)))
            }
            "more" -> {
                listOf(0.25f, 0.5f, 0.75f).forEach { y -> drawCircle(color, unit * 0.075f, point(0.5f, y)) }
            }
            "shuffle" -> {
                strokePath(listOf(point(0.17f, 0.28f), point(0.32f, 0.28f), point(0.68f, 0.72f), point(0.83f, 0.72f)))
                strokePath(listOf(point(0.17f, 0.72f), point(0.31f, 0.72f), point(0.68f, 0.28f), point(0.83f, 0.28f)))
                strokePath(listOf(point(0.68f, 0.17f), point(0.83f, 0.28f), point(0.68f, 0.39f)))
                strokePath(listOf(point(0.68f, 0.61f), point(0.83f, 0.72f), point(0.68f, 0.83f)))
            }
            "repeat", "repeat-one" -> {
                strokePath(listOf(point(0.25f, 0.38f), point(0.25f, 0.27f), point(0.74f, 0.27f), point(0.84f, 0.38f)))
                strokePath(listOf(point(0.75f, 0.62f), point(0.75f, 0.73f), point(0.26f, 0.73f), point(0.16f, 0.62f)))
                strokePath(listOf(point(0.73f, 0.17f), point(0.84f, 0.38f), point(0.63f, 0.38f)))
                strokePath(listOf(point(0.27f, 0.83f), point(0.16f, 0.62f), point(0.37f, 0.62f)))
                if (name == "repeat-one") {
                    drawLine(color, point(0.5f, 0.4f), point(0.5f, 0.61f), strokeWidth * 0.85f, cap = line.cap)
                    drawCircle(color, unit * 0.035f, point(0.5f, 0.34f))
                }
            }
            "timer" -> {
                drawCircle(color, unit * 0.34f, point(0.5f, 0.55f), style = line)
                drawLine(color, point(0.5f, 0.55f), point(0.5f, 0.34f), strokeWidth, cap = line.cap)
                drawLine(color, point(0.5f, 0.55f), point(0.66f, 0.62f), strokeWidth, cap = line.cap)
                drawLine(color, point(0.4f, 0.12f), point(0.6f, 0.12f), strokeWidth, cap = line.cap)
                drawLine(color, point(0.5f, 0.12f), point(0.5f, 0.2f), strokeWidth, cap = line.cap)
            }
            "queue", "playlist" -> {
                listOf(0.29f, 0.5f, 0.71f).forEach { y ->
                    drawCircle(color, unit * 0.045f, point(0.2f, y))
                    drawLine(color, point(0.34f, y), point(0.82f, y), strokeWidth, cap = line.cap)
                }
            }
            "refresh" -> {
                drawArc(color, 200f, 280f, false, point(0.18f, 0.18f), androidx.compose.ui.geometry.Size(unit * 0.64f, unit * 0.64f), style = line)
                strokePath(listOf(point(0.19f, 0.28f), point(0.2f, 0.12f), point(0.37f, 0.17f)))
                strokePath(listOf(point(0.81f, 0.72f), point(0.8f, 0.88f), point(0.63f, 0.83f)))
            }
            "album" -> {
                drawRoundRect(color, point(0.18f, 0.18f), androidx.compose.ui.geometry.Size(unit * 0.64f, unit * 0.64f), androidx.compose.ui.geometry.CornerRadius(unit * 0.07f), style = line)
                drawCircle(color, unit * 0.11f, point(0.5f, 0.5f), style = line)
            }
            "artist" -> {
                drawCircle(color, unit * 0.16f, point(0.5f, 0.32f), style = line)
                drawArc(color, 200f, 140f, false, point(0.18f, 0.4f), androidx.compose.ui.geometry.Size(unit * 0.64f, unit * 0.5f), style = line)
            }
            "folder" -> {
                strokePath(listOf(point(0.13f, 0.32f), point(0.13f, 0.23f), point(0.43f, 0.23f), point(0.52f, 0.34f), point(0.87f, 0.34f), point(0.8f, 0.77f), point(0.18f, 0.77f), point(0.13f, 0.32f)))
            }
            "music" -> {
                drawLine(color, point(0.62f, 0.18f), point(0.62f, 0.7f), strokeWidth, cap = line.cap)
                drawLine(color, point(0.62f, 0.18f), point(0.82f, 0.14f), strokeWidth, cap = line.cap)
                drawLine(color, point(0.62f, 0.36f), point(0.82f, 0.32f), strokeWidth, cap = line.cap)
                drawOval(color, point(0.2f, 0.62f), androidx.compose.ui.geometry.Size(unit * 0.34f, unit * 0.2f), style = line)
                drawOval(color, point(0.55f, 0.68f), androidx.compose.ui.geometry.Size(unit * 0.34f, unit * 0.2f), style = line)
            }
            "chevron-down" -> strokePath(listOf(point(0.23f, 0.38f), point(0.5f, 0.65f), point(0.77f, 0.38f)))
            "chevron-right" -> strokePath(listOf(point(0.38f, 0.2f), point(0.65f, 0.5f), point(0.38f, 0.8f)))
            else -> drawCircle(color, unit * 0.25f, point(0.5f, 0.5f), style = line)
        }
    }
}

@Composable
private fun LibraryIconButton(
    symbol: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        RyplayIcon(name = symbol, color = mainText, size = 19.dp)
    }
}
@Composable
private fun LibraryDrawerItem(
    symbol: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) Color(0xFF283247) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RyplayIcon(
            name = symbol,
            color = if (selected) accentColor else mutedText,
            size = 19.dp
        )
        Spacer(Modifier.width(15.dp))
        BasicText(
            label,
            style = TextStyle(
                color = if (selected) mainText else Color(0xFFD1D5DF),
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}
@Composable
private fun SectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) accentColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.055f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp)
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = if (selected) accentColor else mutedText,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}

@Composable
private fun TrackRow(
    track: Track,
    active: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color.White.copy(alpha = 0.065f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track.artworkUri, Modifier.size(46.dp))
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = if (active) accentColor else mainText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(Modifier.height(3.dp))
            BasicText(
                "${track.artist}  •  ${track.album}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = mutedText, fontSize = 10.sp)
            )
        }
        Spacer(Modifier.width(6.dp))
        BasicText(
            formatTime(track.durationMs),
            style = TextStyle(color = mutedText, fontSize = 10.sp)
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onMore),
            contentAlignment = Alignment.Center
        ) {
            RyplayIcon(name = "more", color = mutedText, size = 18.dp)
        }
    }
}
@Composable
private fun CollectionRow(
    title: String,
    subtitle: String,
    artwork: Uri?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(artwork, Modifier.size(58.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = mainText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(Modifier.height(4.dp))
            BasicText(subtitle, style = TextStyle(color = mutedText, fontSize = 11.sp))
        }
        RyplayIcon(name = "chevron-right", color = mutedText, size = 18.dp)
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun MiniPlayer(
    glassSource: com.moriafly.salt.ui.material.GlassSource,
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onToggle: () -> Unit
) {
    val totalDuration = durationMs.takeIf { it > 0L } ?: track.durationMs
    val progress = if (totalDuration > 0L) {
        (positionMs.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(modifier = Modifier.fillMaxWidth().height(66.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .glass(
                    source = glassSource,
                    shape = RoundedCornerShape(34.dp),
                    effect = GlassEffect.Blur
                )
                .clickable(onClick = onOpen)
                .pointerInput(onOpen) {
                    var dragDistance = 0f
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragDistance < -36f) onOpen()
                            dragDistance = 0f
                        },
                        onDragCancel = { dragDistance = 0f }
                    ) { change, dragAmount ->
                        dragDistance += dragAmount
                        change.consume()
                    }
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(track.artworkUri, Modifier.size(48.dp))
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = mainText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(3.dp))
                BasicText(
                    track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = mutedText, fontSize = 11.sp)
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                RyplayIcon(
                    name = if (isPlaying) "pause" else "play",
                    color = mainText,
                    size = 21.dp
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 19.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxSize()
                    .background(accentColor)
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    title: String,
    message: String,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 54.dp, start = 18.dp, end = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RyplayIcon(name = "music", color = accentColor, size = 38.dp)
        Spacer(Modifier.height(16.dp))
        BasicText(title, style = TextStyle(color = mainText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(8.dp))
        BasicText(
            message,
            style = TextStyle(color = mutedText, fontSize = 13.sp),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        if (action != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            SectionChip(label = action, selected = true, onClick = onAction)
        }
    }
}

@Composable
private fun NowPlayingScreen(
    track: Track,
    queue: List<Track>,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    sleepTimerActive: Boolean,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectQueueItem: (Int) -> Unit,
    onSetSleepTimer: (Int?) -> Unit
) {
    var queueSheetOpen by remember { mutableStateOf(false) }
    var sleepTimerSheetOpen by remember { mutableStateOf(false) }
    val artworkTint = rememberArtworkTint(track.artworkUri)
    // Keep the album artwork's hue visible in the player wallpaper. A light
    // blend preserves contrast while avoiding the previous near-white wash.
    val playerBackground = Color(
        red = (0.45f + artworkTint.red * 0.48f).coerceIn(0f, 1f),
        green = (0.45f + artworkTint.green * 0.48f).coerceIn(0f, 1f),
        blue = (0.45f + artworkTint.blue * 0.48f).coerceIn(0f, 1f)
    )
    val playerBackgroundLower = Color(
        red = (playerBackground.red * 0.93f).coerceIn(0f, 1f),
        green = (playerBackground.green * 0.93f).coerceIn(0f, 1f),
        blue = (playerBackground.blue * 0.93f).coerceIn(0f, 1f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(playerBackground, playerBackgroundLower)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    RyplayIcon(name = "chevron-down", color = Color(0xFF24252A), size = 20.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = Color(0xFF202127),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(3.dp))
                    BasicText(
                        track.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = Color(0xFF6C6D73), fontSize = 12.sp)
                    )
                }
                Spacer(Modifier.size(38.dp))
            }

            Spacer(Modifier.height(20.dp))

            AlbumArt(
                track.artworkUri,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(13.dp))
            )

            Spacer(Modifier.height(22.dp))

            val safeDuration = durationMs.takeIf { it > 0L } ?: track.durationMs
            val progress = if (safeDuration > 0L) {
                (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color(0x3321242A))
                        .pointerInput(safeDuration) {
                            detectTapGestures { offset ->
                                if (size.width > 0 && safeDuration > 0L) {
                                    val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                                    onSeek((safeDuration * fraction).toLong())
                                }
                            }
                        }
                        .pointerInput(safeDuration) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    if (size.width > 0 && safeDuration > 0L) {
                                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                                        onSeek((safeDuration * fraction).toLong())
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    if (size.width > 0 && safeDuration > 0L) {
                                        val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                        onSeek((safeDuration * fraction).toLong())
                                    }
                                    change.consume()
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxSize()
                            .background(Color(0xFF27282D))
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BasicText(
                        formatTime(positionMs),
                        style = TextStyle(color = Color(0xFF73747A), fontSize = 10.sp)
                    )
                    BasicText(
                        formatTime(safeDuration),
                        style = TextStyle(color = Color(0xFF73747A), fontSize = 10.sp)
                    )
                }
            }

            Spacer(Modifier.height(19.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportButton("previous", size = 48.dp, onClick = onPrevious)
                TransportButton(
                    if (isPlaying) "pause" else "play",
                    size = 62.dp,
                    prominent = true,
                    onClick = onToggle
                )
                TransportButton("next", size = 48.dp, onClick = onNext)
            }

            Spacer(Modifier.height(15.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerActionButton(
                    symbol = "shuffle",
                    active = shuffleEnabled,
                    description = "Shuffle",
                    onClick = onToggleShuffle
                )
                PlayerActionButton(
                    symbol = "timer",
                    active = sleepTimerActive,
                    description = "Sleep timer",
                    onClick = { sleepTimerSheetOpen = true }
                )
                PlayerActionButton(
                    symbol = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> "repeat-one"
                        Player.REPEAT_MODE_ALL -> "repeat"
                        else -> "repeat"
                    },
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    description = "Repeat",
                    onClick = onCycleRepeat
                )
                PlayerActionButton(
                    symbol = "queue",
                    active = queueSheetOpen,
                    description = "Queue",
                    onClick = { queueSheetOpen = true }
                )
            }

            Spacer(Modifier.height(12.dp))
        }

        if (queueSheetOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { queueSheetOpen = false }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xFFF2F0EB))
                    .padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 24.dp)
            ) {
                BasicText(
                    "Playing queue",
                    style = TextStyle(color = Color(0xFF202127), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(4.dp))
                BasicText(
                    "${queue.size} songs",
                    style = TextStyle(color = Color(0xFF76767B), fontSize = 11.sp)
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 390.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    itemsIndexed(queue, key = { _, queuedTrack -> queuedTrack.id }) { index, queuedTrack ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (queuedTrack.id == track.id) Color(0x1F202127)
                                    else Color.Transparent
                                )
                                .clickable {
                                    onSelectQueueItem(index)
                                    queueSheetOpen = false
                                }
                                .padding(horizontal = 7.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(queuedTrack.artworkUri, Modifier.size(42.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                BasicText(
                                    queuedTrack.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        color = Color(0xFF202127),
                                        fontSize = 12.sp,
                                        fontWeight = if (queuedTrack.id == track.id) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                )
                                Spacer(Modifier.height(2.dp))
                                BasicText(
                                    queuedTrack.artist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(color = Color(0xFF77777D), fontSize = 10.sp)
                                )
                            }
                            if (queuedTrack.id == track.id) {
                                BasicText("Playing", style = TextStyle(color = Color(0xFF565C6A), fontSize = 10.sp))
                            }
                        }
                    }
                }
            }
        }

        if (sleepTimerSheetOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { sleepTimerSheetOpen = false }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0xFFF2F0EB))
                    .padding(20.dp)
            ) {
                BasicText(
                    "Sleep timer",
                    style = TextStyle(color = Color(0xFF202127), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(5.dp))
                BasicText(
                    if (sleepTimerActive) "A timer is currently active" else "Pause playback after",
                    style = TextStyle(color = Color(0xFF77777D), fontSize = 12.sp)
                )
                Spacer(Modifier.height(15.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { minutes ->
                        SectionChip(
                            label = "${minutes}m",
                            selected = false,
                            onClick = {
                                onSetSleepTimer(minutes)
                                sleepTimerSheetOpen = false
                            }
                        )
                    }
                }
                if (sleepTimerActive) {
                    Spacer(Modifier.height(12.dp))
                    SectionChip(
                        label = "Cancel timer",
                        selected = true,
                        onClick = {
                            onSetSleepTimer(null)
                            sleepTimerSheetOpen = false
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                SectionChip(
                    label = "Close",
                    selected = false,
                    onClick = { sleepTimerSheetOpen = false }
                )
            }
        }
    }
}

@Composable
private fun PlayerActionButton(
    symbol: String,
    active: Boolean,
    description: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        RyplayIcon(
            name = symbol,
            color = if (active) Color(0xFF202127) else Color(0xFF85858A),
            size = 21.dp
        )
    }
}
@Composable
private fun rememberArtworkTint(uri: Uri?): Color {
    val context = LocalContext.current
    val tint by produceState(initialValue = Color(0xFFE1DCD3), key1 = uri) {
        value = if (uri == null) {
            Color(0xFFE1DCD3)
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val options = BitmapFactory.Options().apply { inSampleSize = 12 }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bitmap = BitmapFactory.decodeStream(input, null, options)
                            ?: return@use Color(0xFFE1DCD3)
                        var red = 0L
                        var green = 0L
                        var blue = 0L
                        var count = 0L
                        val stepX = (bitmap.width / 12).coerceAtLeast(1)
                        val stepY = (bitmap.height / 12).coerceAtLeast(1)
                        for (x in 0 until bitmap.width step stepX) {
                            for (y in 0 until bitmap.height step stepY) {
                                val pixel = bitmap.getPixel(x, y)
                                red += android.graphics.Color.red(pixel)
                                green += android.graphics.Color.green(pixel)
                                blue += android.graphics.Color.blue(pixel)
                                count++
                            }
                        }
                        if (count == 0L) {
                            Color(0xFFE1DCD3)
                        } else {
                            Color(
                                red = (red / count) / 255f,
                                green = (green / count) / 255f,
                                blue = (blue / count) / 255f
                            )
                        }
                    } ?: Color(0xFFE1DCD3)
                }.getOrDefault(Color(0xFFE1DCD3))
            }
        }
    }
    return tint
}
@Composable
private fun TransportButton(
    symbol: String,
    size: androidx.compose.ui.unit.Dp,
    prominent: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        RyplayIcon(
            name = symbol,
            color = Color(0xFF202127),
            size = if (prominent) 25.dp else 19.dp
        )
    }
}
@Composable
private fun AlbumArt(uri: Uri?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = "Album artwork",
            modifier = modifier.clip(RoundedCornerShape(16.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF6476A8), Color(0xFF242B41), Color(0xFFB08B9F))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            BasicText("♫", style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 34.sp))
        }
    }
}

private fun formatTime(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
