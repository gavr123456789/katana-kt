package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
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
                    modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(88.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Audio file",
                                    modifier = Modifier.size(44.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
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
        }
    }
}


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
    onToggleFinished: () -> Unit
) {
    val trackColor = Color.White.copy(alpha = 0.28f)
    val positionColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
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

private fun formatMediaTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0L) / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
