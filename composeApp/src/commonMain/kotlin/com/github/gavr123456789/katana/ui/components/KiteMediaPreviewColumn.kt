package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.github.gavr123456789.katana.models.PreviewEntry
import io.github.yuroyami.kiteplayer.StreamThumbnail
import io.github.yuroyami.kiteplayer.SubtitleSource
import io.github.yuroyami.kiteplayer.TrackId
import io.github.yuroyami.kiteplayer.TrackKind
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kiteplayer.MediaItem
import io.github.yuroyami.kiteplayer.PlaybackStatus
import io.github.yuroyami.kiteplayer.compose.KitePlayerVideo
import io.github.yuroyami.kiteplayer.compose.KiteRenderPath
import io.github.yuroyami.kiteplayer.compose.rememberKitePlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun KiteMediaPreviewColumn(
    path: String,
    fileName: String,
    isVideo: Boolean,
    isExpanded: Boolean = false,
    fileSystemProvider: FileSystemProvider,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    keyboardShortcutsEnabled: Boolean,
    initialPlaybackPositionMs: Long = 0L,
    savedMediaProgress: Map<String, MediaProgress> = emptyMap(),
    onMediaProgressChanged: (String, MediaProgress) -> Unit = { _, _ -> },
    onPlaybackPositionChanged: (Long) -> Unit = {},
    onPlaybackPositionFinalized: (Long) -> Unit = onPlaybackPositionChanged
) {
    val player = rememberKitePlayer()
    val snapshot by player.state.collectAsState()
    val progress by player.progress.collectAsState()
    val focusRequester = remember(path) { FocusRequester() }
    var isLoading by remember(path) { mutableStateOf(true) }
    var isSeeking by remember(path) { mutableStateOf(false) }
    var seekPositionMs by remember(path) { mutableStateOf(0f) }
    var playbackError by remember(path) { mutableStateOf<String?>(null) }
    var fileIdentity by remember(path) { mutableStateOf<String?>(null) }
    var lastPersistedPositionMs by remember(path) {
        mutableStateOf(initialPlaybackPositionMs.coerceAtLeast(0L))
    }
    val positionChangedCallback = rememberUpdatedState(onPlaybackPositionChanged)
    val positionFinalizedCallback = rememberUpdatedState(onPlaybackPositionFinalized)
    val mediaProgressCallback = rememberUpdatedState(onMediaProgressChanged)

    val persistPosition: (Long) -> Unit = { positionMs ->
        val safePositionMs = positionMs.coerceAtLeast(0L)
        lastPersistedPositionMs = safePositionMs
        positionChangedCallback.value(safePositionMs)
        fileIdentity?.let { identity ->
            mediaProgressCallback.value(identity, MediaProgress(audioPositionMs = safePositionMs))
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val chapterFocusRequester = remember(path) { FocusRequester() }
    var showChapterPane by remember(path) { mutableStateOf(false) }
    var showSubtitleDialog by remember(path) { mutableStateOf(false) }
    var showMetadataDialog by remember(path) { mutableStateOf(false) }
    val coverArt by player.coverArt.collectAsState()
    val coverImage = remember(coverArt) { coverArt?.let { decodeImageBitmap(it.bytes) } }
    val chapters = snapshot.chapters
    val chapterEntries = remember(chapters) {
        chapters.map { chapter ->
            PreviewEntry(
                id = mediaChapterEntryId(chapter.index),
                title = chapter.title ?: "chapter ${chapter.index + 1}",
                subtitle = formatMediaTime(chapter.start.inWholeMilliseconds)
            )
        }
    }
    val activeChapterId = chapters.firstOrNull { chapter ->
        val chapterEnd = chapter.end
        progress.position >= chapter.start && (chapterEnd == null || progress.position < chapterEnd)
    }?.let { mediaChapterEntryId(it.index) }
    val onChapterClick: (PreviewEntry) -> Unit = { entry ->
        chapters.firstOrNull { mediaChapterEntryId(it.index) == entry.id }?.let { chapter ->
            val targetMs = chapter.start.inWholeMilliseconds
            player.requestSeek(targetMs.milliseconds)
            persistPosition(targetMs)
        }
    }
    val selectSubtitle: (TrackId?) -> Unit = { id ->
        coroutineScope.launch {
            runCatching { player.selectTrack(TrackKind.Subtitle, id) }
        }
    }
    val addExternalSubtitle: (String) -> Unit = { subtitlePath ->
        coroutineScope.launch {
            runCatching {
                player.addExternalSubtitle(
                    SubtitleSource(uri = subtitlePath, selectImmediately = true)
                )
            }
        }
    }
    val onVolumeChange: (Float) -> Unit = { value ->
        player.setVolume(value.coerceIn(0f, 1f))
    }
    val onToggleMute: () -> Unit = {
        player.setMuted(!snapshot.muted)
    }
    val onSpeedChange: (Double) -> Unit = { value ->
        player.setSpeed(value)
    }
    val requestPreview = rememberMediaPreviewLoader(player, path, fileName)

    val togglePlayback: () -> Unit = {
        when (snapshot.status) {
            PlaybackStatus.Playing, PlaybackStatus.Buffering -> player.pause()
            else -> {
                val duration = snapshot.duration
                if (duration != null && progress.position >= duration) {
                    player.requestSeek(0.milliseconds)
                }
                player.play()
            }
        }
    }

    val seekBy: (Long) -> Unit = { offsetMs ->
        val duration = snapshot.duration
        if (snapshot.seekable && duration != null) {
            val target = (progress.position.inWholeMilliseconds + offsetMs)
                .coerceIn(0L, duration.inWholeMilliseconds)
            player.requestSeek(target.milliseconds)
            persistPosition(target)
        }
    }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else if (event.key == Key.Delete || event.key == Key.Backspace) {
            onDeleteRequest()
            true
        } else {
            when (previewColumnKeyboardCommand(
                key = event.key,
                shiftPressed = event.isShiftPressed,
                ctrlPressed = event.isCtrlPressed,
                metaPressed = event.isMetaPressed,
                altPressed = event.isAltPressed,
                isAudioPreview = true
            )) {
                PreviewColumnKeyboardCommand.PREVIOUS -> {
                    if (canNavigatePrevious) onNavigatePrevious()
                    true
                }
                PreviewColumnKeyboardCommand.NEXT -> {
                    if (canNavigateNext) onNavigateNext()
                    true
                }
                PreviewColumnKeyboardCommand.SEEK_BACKWARD -> {
                    seekBy(-5_000L)
                    true
                }
                PreviewColumnKeyboardCommand.SEEK_FORWARD -> {
                    seekBy(5_000L)
                    true
                }
                PreviewColumnKeyboardCommand.TOGGLE_PLAYBACK -> {
                    togglePlayback()
                    true
                }
                PreviewColumnKeyboardCommand.CLOSE -> {
                    onCloseRequest()
                    true
                }
                PreviewColumnKeyboardCommand.TOGGLE_EXPANSION -> {
                    onExpandClick()
                    true
                }
                null -> false
            }
        }
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus) {
        if (shouldRequestKeyboardFocus) {
            focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    LaunchedEffect(path, player) {
        isLoading = true
        val identityDeferred = async(Dispatchers.Default) {
            runCatching { fileSystemProvider.contentIdentity(path) }.getOrNull()
        }
        val identity = identityDeferred.await()
        fileIdentity = identity
        val savedPosition = identity?.let { savedMediaProgress[it]?.audioPositionMs }
            ?: initialPlaybackPositionMs
        val resumePositionMs = savedPosition.coerceAtLeast(0L)
        val result = runCatching {
            val currentStatus = player.state.value.status
            if (currentStatus !in setOf(PlaybackStatus.Idle, PlaybackStatus.Ended, PlaybackStatus.Failed)) {
                player.stop()
            }
            player.open(
                MediaItem(
                    uri = path,
                    title = fileName,
                    startPosition = if (resumePositionMs > 0L) resumePositionMs.milliseconds else null
                )
            )
            player.setPreservePitch(true)
            player.play()
        }
        playbackError = result.exceptionOrNull()?.message
        isLoading = false
        focusRequester.requestFocus()
    }

    LaunchedEffect(path, player) {
        while (true) {
            delay(200)
            val positionMs = progress.position.inWholeMilliseconds
            val isPlaying = snapshot.status.isActive
            val deltaSinceSave = positionMs - lastPersistedPositionMs
            if (positionMs != lastPersistedPositionMs &&
                (!isPlaying || deltaSinceSave >= 1_000L)
            ) {
                persistPosition(positionMs)
            }
        }
    }

    DisposableEffect(path) {
        onDispose {
            val finalPositionMs = player.progress.value.position.inWholeMilliseconds
            if (finalPositionMs != lastPersistedPositionMs) {
                persistPosition(finalPositionMs)
            }
            positionFinalizedCallback.value(finalPositionMs)
        }
    }

    val hasVideo = snapshot.videoSize != null
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent(onPreviewKeyEvent)
            .focusable(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            Surface(
                modifier = Modifier.fillMaxWidth().treeHeaderReorderDrag(treeIndex, onTreeDragChanged),
                color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = dimensions.scrollbarClearance),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(path) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press) {
                                            focusRequester.requestFocus()
                                            if (event.buttons.isSecondaryPressed) {
                                                onHeaderRightClick()
                                            } else if (event.buttons.isPrimaryPressed) {
                                                onHeaderClick()
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = dimensions.rowHorizontalPadding,
                                vertical = dimensions.rowVerticalPadding
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Filled.VideoFile else Icons.Filled.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                            Text(
                                text = fileName,
                                modifier = Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                                maxLines = 1
                            )
                        }
                    }
                    WithTooltip("Previous preview") {
                        IconButton(
                            onClick = onNavigatePrevious,
                            enabled = canNavigatePrevious,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.ChevronLeft,
                                contentDescription = "Previous preview",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    WithTooltip("Next preview") {
                        IconButton(
                            onClick = onNavigateNext,
                            enabled = canNavigateNext,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = "Next preview",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    var volumeHovered by remember { mutableStateOf(false) }
                    val volumeSliderWidth by animateDpAsState(
                        targetValue = if (volumeHovered) 90.dp else 0.dp,
                        label = "volume slider width"
                    )
                    Row(
                        modifier = Modifier
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        when (event.type) {
                                            PointerEventType.Exit -> {
                                                if (event.changes.none { it.pressed }) {
                                                    volumeHovered = false
                                                }
                                            }
                                            PointerEventType.Release -> {
                                                val inside = event.changes.firstOrNull()?.position
                                                    ?.let { position ->
                                                        position.x >= 0f && position.x <= size.width &&
                                                            position.y >= 0f && position.y <= size.height
                                                    } ?: true
                                                if (!inside) volumeHovered = false
                                            }
                                            else -> volumeHovered = true
                                        }
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WithTooltip(if (snapshot.muted) "Unmute" else "Mute") {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = if (snapshot.muted || snapshot.volume <= 0f) Icons.AutoMirrored.Filled.VolumeOff
                                    else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (snapshot.muted) "Unmute" else "Mute",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                        if (volumeSliderWidth > 0.dp) {
                            MediaVolumeBar(
                                value = if (snapshot.muted) 0f else snapshot.volume,
                                onValueChange = onVolumeChange,
                                modifier = Modifier.width(volumeSliderWidth).height(24.dp)
                            )
                        }
                    }
                    WithTooltip("Playback speed") {
                        Surface(
                            modifier = Modifier
                                .height(dimensions.headerButtonSize)
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            if (event.type == PointerEventType.Press) {
                                                val currentIndex = ((snapshot.speed - 1.0) / 0.25).roundToInt()
                                                    .coerceIn(0, mediaSpeedSteps.lastIndex)
                                                val nextIndex = if (event.buttons.isSecondaryPressed) {
                                                    (currentIndex - 1 + mediaSpeedSteps.size) % mediaSpeedSteps.size
                                                } else {
                                                    (currentIndex + 1) % mediaSpeedSteps.size
                                                }
                                                onSpeedChange(mediaSpeedSteps[nextIndex])
                                            }
                                        }
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = "${snapshot.speed}x",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = dimensions.headerTextSize)
                                )
                            }
                        }
                    }
                    WithTooltip("Subtitles") {
                        IconButton(
                            onClick = { showSubtitleDialog = true },
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.Subtitles,
                                contentDescription = "Subtitles",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    if (chapters.isNotEmpty()) {
                        WithTooltip(if (showChapterPane) "Hide chapters" else "Show chapters") {
                            IconButton(
                                onClick = { showChapterPane = !showChapterPane },
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.List,
                                    contentDescription = if (showChapterPane) "Hide chapters" else "Show chapters",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    }
                    WithTooltip("Media info") {
                        IconButton(
                            onClick = { showMetadataDialog = true },
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = "Media info",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    WithTooltip(if (isExpanded) "Collapse preview" else "Expand preview") {
                        IconButton(
                            onClick = onExpandClick,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                                contentDescription = if (isExpanded) "Collapse preview" else "Expand preview",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val mediaContent: @Composable BoxScope.() -> Unit = {
                    if (hasVideo) {
                        KitePlayerVideo(
                            player = player,
                            modifier = Modifier.fillMaxSize(),
                            path = KiteRenderPath.ComposeCanvas
                        )
                        MediaControls(
                            positionMs = if (isSeeking) seekPositionMs.toLong() else progress.position.inWholeMilliseconds,
                            durationMs = snapshot.duration?.inWholeMilliseconds ?: 0L,
                            isPlaying = snapshot.status == PlaybackStatus.Playing,
                            enabled = snapshot.seekable && snapshot.duration != null,
                            showHoverPreview = true,
                            requestPreview = requestPreview,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            onTogglePlayback = togglePlayback,
                            onSeekFraction = { fraction ->
                                val durationMs = snapshot.duration?.inWholeMilliseconds ?: return@MediaControls
                                val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                                isSeeking = true
                                seekPositionMs = target.toFloat()
                                player.requestSeek(target.milliseconds)
                                persistPosition(target)
                            },
                            onSeekFinished = {
                                isSeeking = false
                                focusRequester.requestFocus()
                            },
                            onToggleFinished = focusRequester::requestFocus
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(160.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                val cover = coverImage
                                if (cover != null) {
                                    Image(
                                        bitmap = cover,
                                        contentDescription = "Cover art",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Audio file",
                                            modifier = Modifier.size(44.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = playbackError ?: if (isLoading) "Opening media…" else "Media preview",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (playbackError != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 3
                            )
                        }
                        MediaControls(
                            positionMs = if (isSeeking) seekPositionMs.toLong() else progress.position.inWholeMilliseconds,
                            durationMs = snapshot.duration?.inWholeMilliseconds ?: 0L,
                            isPlaying = snapshot.status == PlaybackStatus.Playing,
                            enabled = snapshot.seekable && snapshot.duration != null,
                            showHoverPreview = false,
                            requestPreview = null,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            onTogglePlayback = togglePlayback,
                            onSeekFraction = { fraction ->
                                val durationMs = snapshot.duration?.inWholeMilliseconds ?: return@MediaControls
                                val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                                isSeeking = true
                                seekPositionMs = target.toFloat()
                                player.requestSeek(target.milliseconds)
                                persistPosition(target)
                            },
                            onSeekFinished = {
                                isSeeking = false
                                focusRequester.requestFocus()
                            },
                            onToggleFinished = focusRequester::requestFocus
                        )
                    }
                }
                if (showChapterPane && chapterEntries.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        EntryPane(
                            entries = chapterEntries,
                            collapsedEntryIds = emptySet(),
                            selectedEntryId = null,
                            activeEntryId = activeChapterId,
                            isKeyboardTarget = false,
                            focusRequester = chapterFocusRequester,
                            onStageFocused = {},
                            onFocusedEntryChanged = {},
                            onEntryActivated = {},
                            onNavigateLeft = {},
                            width = if (isExpanded) 300.dp else 220.dp,
                            dimensions = dimensions,
                            onToggleCollapsed = {},
                            onEntryClick = onChapterClick
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            mediaContent()
                        }
                    }
                } else {
                    mediaContent()
                }
            }
            if (showSubtitleDialog) {
                MediaSubtitleDialog(
                    tracks = snapshot.tracks.subtitles,
                    selectedId = snapshot.tracks.selectedSubtitle,
                    mediaPath = path,
                    fileSystemProvider = fileSystemProvider,
                    onSelect = { id ->
                        selectSubtitle(id)
                        showSubtitleDialog = false
                    },
                    onPickExternal = { subtitlePath ->
                        addExternalSubtitle(subtitlePath)
                        showSubtitleDialog = false
                    },
                    onDismiss = { showSubtitleDialog = false }
                )
            }
            if (showMetadataDialog) {
                MediaMetadataDialog(
                    fileName = fileName,
                    metadata = snapshot.metadata,
                    onDismiss = { showMetadataDialog = false }
                )
            }
        }
    }
}


private val mediaSpeedSteps = listOf(1.0, 1.25, 1.5, 1.75, 2.0)

@Composable
private fun MediaControls(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onToggleFinished: () -> Unit,
    showHoverPreview: Boolean = false,
    requestPreview: (suspend (Long) -> MediaPreviewFrame?)? = null
) {
    val positionColor = MaterialTheme.colorScheme.primary
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var hoverPreview by remember { mutableStateOf<MediaPreviewFrame?>(null) }
    val hoverPositionMs = hoverFraction?.let { fraction ->
        (durationMs * fraction).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
    }

    LaunchedEffect(hoverPositionMs, showHoverPreview) {
        if (!showHoverPreview || hoverPositionMs == null || durationMs <= 0) {
            hoverPreview = null
            return@LaunchedEffect
        }
        delay(140)
        hoverPreview = requestPreview?.invoke(hoverPositionMs)
    }

    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (showHoverPreview && durationMs > 0 && hoverPositionMs != null) {
            Surface(
                modifier = Modifier.padding(bottom = 4.dp).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(6.dp),
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    val preview = hoverPreview
                    if (preview != null) {
                        val thumbnail = preview.thumbnail
                        if (thumbnail != null) {
                            MediaThumbnailPreview(
                                bitmap = preview.bitmap,
                                thumbnail = thumbnail,
                                modifier = Modifier.fillMaxWidth().height(100.dp)
                            )
                        } else {
                            Image(
                                bitmap = preview.bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(100.dp)
                            )
                        }
                    }
                    Text(
                        text = formatMediaTime(hoverPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable {
                        onTogglePlayback()
                        onToggleFinished()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = formatMediaTime(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(16.dp)
                    .pointerInput(enabled, durationMs) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        if (event.changes.isNotEmpty() && size.width > 0) {
                                            hoverFraction = (event.changes.first().position.x / size.width)
                                                .coerceIn(0f, 1f)
                                        }
                                    }
                                    PointerEventType.Exit -> hoverFraction = null
                                    else -> {}
                                }
                            }
                        }
                    }
                    .pointerInput(enabled, durationMs) {
                        detectTapGestures { offset ->
                            if (enabled && size.width > 0) {
                                onSeekFraction(offset.x / size.width)
                                onSeekFinished()
                            }
                        }
                    }
                    .pointerInput(enabled, durationMs) {
                        detectHorizontalDragGestures(
                            onDragEnd = onSeekFinished,
                            onDragCancel = onSeekFinished
                        ) { change, _ ->
                            if (enabled && size.width > 0) {
                                onSeekFraction(change.position.x / size.width)
                            }
                        }
                    }
            ) {
                val fraction = if (durationMs > 0) {
                    (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val y = size.height / 2f
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = positionColor,
                    start = Offset(0f, y),
                    end = Offset(size.width * fraction, y),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            Text(
                text = formatMediaTime(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MediaThumbnailPreview(
    bitmap: ImageBitmap,
    thumbnail: StreamThumbnail,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .background(Color.Black)
    ) {
        val regionWidth = if (thumbnail.width > 0) thumbnail.width else bitmap.width
        val regionHeight = if (thumbnail.height > 0) thumbnail.height else bitmap.height
        val scale = if (boxSize.width > 0 && boxSize.height > 0 && regionWidth > 0 && regionHeight > 0) {
            min(
                boxSize.width.toFloat() / regionWidth,
                boxSize.height.toFloat() / regionHeight
            )
        } else {
            0f
        }
        if (scale > 0f) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(
                        with(density) { (bitmap.width * scale).toDp() },
                        with(density) { (bitmap.height * scale).toDp() }
                    )
                    .offset {
                        IntOffset(
                            -(thumbnail.x * scale).roundToInt(),
                            -(thumbnail.y * scale).roundToInt()
                        )
                    }
            )
        }
    }
}


private fun mediaChapterEntryId(index: Int): String = "chapter-$index"

private fun formatMediaTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0L) / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

@Composable
private fun MediaVolumeBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (size.width > 0) {
                            onValueChange((offset.x / size.width).coerceIn(0f, 1f))
                        }
                    },
                    onDragEnd = {},
                    onDragCancel = {}
                ) { change, _ ->
                    if (size.width > 0) {
                        onValueChange((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onValueChange((offset.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val y = size.height / 2f
        val thumbRadius = 5.dp.toPx()
        val inset = thumbRadius + 1.dp.toPx()
        val trackStart = inset
        val trackEnd = size.width - inset
        val thumbX = trackStart + (trackEnd - trackStart) * value.coerceIn(0f, 1f)
        drawLine(
            color = inactiveColor,
            start = Offset(trackStart, y),
            end = Offset(trackEnd, y),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = activeColor,
            start = Offset(trackStart, y),
            end = Offset(thumbX, y),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = activeColor,
            radius = thumbRadius,
            center = Offset(thumbX, y)
        )
    }
}
