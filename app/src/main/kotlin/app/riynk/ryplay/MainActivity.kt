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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.asImageBitmap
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
import app.riynk.ryplay.data.Track
import app.riynk.ryplay.playback.MusicPlaybackService
import com.moriafly.salt.ui.SaltConfigs
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.bar.FloatingBottomBar
import com.moriafly.salt.ui.bar.FloatingBottomBarItem
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.glass
import com.moriafly.salt.ui.material.glassSource
import com.moriafly.salt.ui.material.rememberGlassSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executor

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

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            isLoading = true
            tracks = MediaStoreMusicRepository.load(context)
            isLoading = false
        }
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
        activeController.setMediaItems(queue.map(::mediaItem), safeIndex, 0L)
        activeController.prepare()
        activeController.play()
    }

    fun togglePlayback() {
        val activeController = controller ?: return
        if (activeController.isPlaying) activeController.pause() else activeController.play()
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
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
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
                    }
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
                    onPlayTrack = { selected -> playTracks(visibleTracks, visibleTracks.indexOf(selected)) },
                    onPlayQueue = { playTracks(tracks, 0) },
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
    onPlayTrack: (Track) -> Unit,
    onPlayQueue: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayback: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(glassSource)
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    BasicText(
                        "RYPLAY",
                        style = TextStyle(
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.sp
                        )
                    )
                    Spacer(Modifier.height(7.dp))
                    BasicText(
                        when (selectedSection) {
                            "Albums" -> "Albums"
                            "Artists" -> "Artists"
                            "Folders" -> "Folders"
                            else -> "Your music"
                        },
                        style = TextStyle(
                            color = mainText,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = onPlayQueue),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText("▶", style = TextStyle(color = mainText, fontSize = 17.sp))
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Songs", "Albums", "Artists", "Folders").forEach { section ->
                    SectionChip(
                        label = section,
                        selected = selectedSection == section,
                        onClick = { onSectionChange(section) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .padding(horizontal = 15.dp, vertical = 13.dp)
            ) {
                if (searchQuery.isBlank()) {
                    BasicText(
                        "Search songs, albums, artists",
                        style = TextStyle(color = mutedText, fontSize = 14.sp)
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = TextStyle(color = mainText, fontSize = 14.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(14.dp))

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
                    message = "Add audio files to your device, then reopen the library."
                )
                selectedSection == "Songs" -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                BasicText(
                                    "${visibleTracks.size} tracks",
                                    style = TextStyle(color = mutedText, fontSize = 12.sp)
                                )
                                BasicText(
                                    "TITLE  ↑",
                                    style = TextStyle(color = mutedText, fontSize = 10.sp, letterSpacing = 1.sp)
                                )
                            }
                        }
                        itemsIndexed(visibleTracks, key = { _, track -> track.id }) { _, track ->
                            TrackRow(
                                track = track,
                                active = currentTrack?.id == track.id,
                                onClick = { onPlayTrack(track) }
                            )
                        }
                    }
                }
                selectedSection == "Albums" -> {
                    val albums = visibleTracks.groupBy { it.album to it.artist }.entries.toList()
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(albums, key = { it.key.first + it.key.second }) { album ->
                            CollectionRow(
                                title = album.key.first,
                                subtitle = "${album.key.second} • ${album.value.size} tracks",
                                artwork = album.value.firstOrNull()?.artworkUri,
                                onClick = { onPlayTrack(album.value.first()) }
                            )
                        }
                    }
                }
                selectedSection == "Artists" -> {
                    val artists = visibleTracks.groupBy { it.artist }.entries.toList()
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(artists, key = { it.key }) { artist ->
                            CollectionRow(
                                title = artist.key,
                                subtitle = "${artist.value.size} tracks",
                                artwork = artist.value.firstOrNull()?.artworkUri,
                                onClick = { onPlayTrack(artist.value.first()) }
                            )
                        }
                    }
                }
                else -> {
                    val folders = visibleTracks.groupBy { it.folder }.entries.toList()
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(folders, key = { it.key }) { folder ->
                            CollectionRow(
                                title = folder.key,
                                subtitle = "${folder.value.size} tracks",
                                artwork = null,
                                onClick = { onPlayTrack(folder.value.first()) }
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (currentTrack != null) {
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

            FloatingBottomBar(
                glassSource = glassSource,
                modifier = Modifier.fillMaxWidth(),
                glassEffect = GlassEffect.Blur
            ) {
                FloatingBottomBarItem(
                    selected = selectedSection == "Songs",
                    onClick = { onSectionChange("Songs") },
                    icon = { BasicText("♫", style = TextStyle(fontSize = 20.sp, color = mainText)) },
                    label = { BasicText("Library", style = TextStyle(fontSize = 10.sp, color = mainText)) }
                )
                FloatingBottomBarItem(
                    selected = selectedSection == "Albums",
                    onClick = { onSectionChange("Albums") },
                    icon = { BasicText("▦", style = TextStyle(fontSize = 19.sp, color = mainText)) },
                    label = { BasicText("Albums", style = TextStyle(fontSize = 10.sp, color = mainText)) }
                )
                FloatingBottomBarItem(
                    selected = selectedSection == "Artists",
                    onClick = { onSectionChange("Artists") },
                    icon = { BasicText("♙", style = TextStyle(fontSize = 19.sp, color = mainText)) },
                    label = { BasicText("Artists", style = TextStyle(fontSize = 10.sp, color = mainText)) }
                )
                FloatingBottomBarItem(
                    selected = selectedSection == "Folders",
                    onClick = { onSectionChange("Folders") },
                    icon = { BasicText("▤", style = TextStyle(fontSize = 19.sp, color = mainText)) },
                    label = { BasicText("Folders", style = TextStyle(fontSize = 10.sp, color = mainText)) }
                )
            }
        }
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
private fun TrackRow(track: Track, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Color.White.copy(alpha = 0.075f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(track.artworkUri, Modifier.size(50.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = if (active) accentColor else mainText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                "${track.artist}  •  ${track.album}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = mutedText, fontSize = 11.sp)
            )
        }
        Spacer(Modifier.width(8.dp))
        BasicText(
            formatTime(track.durationMs),
            style = TextStyle(color = mutedText, fontSize = 10.sp)
        )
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
        BasicText("›", style = TextStyle(color = mutedText, fontSize = 24.sp))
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

    Box(modifier = Modifier.fillMaxWidth().height(76.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .glass(
                    source = glassSource,
                    shape = RoundedCornerShape(24.dp),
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
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(track.artworkUri, Modifier.size(54.dp))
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
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    if (isPlaying) "Ⅱ" else "▶",
                    style = TextStyle(color = mainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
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
        BasicText("♫", style = TextStyle(color = accentColor, fontSize = 38.sp))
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
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val artworkTint = rememberArtworkTint(track.artworkUri)
    val playerBackground = Color(
        red = 0.88f + artworkTint.red * 0.11f,
        green = 0.87f + artworkTint.green * 0.11f,
        blue = 0.85f + artworkTint.blue * 0.13f
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        playerBackground,
                        Color(0xFFF4F1EB),
                        Color(
                            red = (playerBackground.red * 0.96f).coerceIn(0f, 1f),
                            green = (playerBackground.green * 0.96f).coerceIn(0f, 1f),
                            blue = (playerBackground.blue * 0.96f).coerceIn(0f, 1f)
                        )
                    )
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
                    BasicText(
                        "⌄",
                        style = TextStyle(
                            color = Color(0xFF24252A),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Light
                        )
                    )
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
                TransportButton("|◀", size = 48.dp, onClick = onPrevious)
                TransportButton(
                    if (isPlaying) "Ⅱ" else "▶",
                    size = 62.dp,
                    prominent = true,
                    onClick = onToggle
                )
                TransportButton("▶|", size = 48.dp, onClick = onNext)
            }

            Spacer(Modifier.height(15.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerActionButton(
                    symbol = "⤨",
                    active = shuffleEnabled,
                    description = "Shuffle",
                    onClick = onToggleShuffle
                )
                PlayerActionButton(
                    symbol = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> "↻¹"
                        Player.REPEAT_MODE_ALL -> "↻"
                        else -> "↻"
                    },
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    description = "Repeat",
                    onClick = onCycleRepeat
                )
            }

            Spacer(Modifier.height(12.dp))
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
        BasicText(
            symbol,
            style = TextStyle(
                color = if (active) Color(0xFF202127) else Color(0xFF85858A),
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium
            )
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
            .background(if (prominent) accentColor else Color.White.copy(alpha = 0.07f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            symbol,
            style = TextStyle(
                color = if (prominent) pageBackground else mainText,
                fontSize = if (prominent) 22.sp else 17.sp,
                fontWeight = FontWeight.SemiBold
            )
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
