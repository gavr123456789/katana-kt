package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.github.gavr123456789.katana.AudioPlayback
import com.github.gavr123456789.katana.AudioTrackInfo
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AudioPreviewColumn(
    path: String,
    fileSystemProvider: FileSystemProvider,
    fileName: String,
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
    onPlaybackPositionChanged: (Long) -> Unit = {},
    onPlaybackPositionFinalized: (Long) -> Unit = onPlaybackPositionChanged,
    onMediaProgressChanged: (String, MediaProgress) -> Unit = { _, _ -> }
) {
    val playback = remember(path) { AudioPlayback() }
    val focusRequester = remember(path) { FocusRequester() }
    val scope = rememberCoroutineScope()
    var track by remember(path) { mutableStateOf(AudioTrackInfo()) }
    var positionMs by remember(path) { mutableFloatStateOf(0f) }
    var isSeeking by remember(path) { mutableStateOf(false) }
    var isLoading by remember(path) { mutableStateOf(true) }
    var isPlaying by remember(path) { mutableStateOf(false) }
    var playbackError by remember(path) { mutableStateOf<String?>(null) }
    var fileIdentity by remember(path) { mutableStateOf<String?>(null) }
    var lastPersistedPositionMs by remember(path) {
        mutableLongStateOf(initialPlaybackPositionMs.coerceAtLeast(0L))
    }
    val positionChangeCallback = rememberUpdatedState(onPlaybackPositionChanged)
    val positionFinalizedCallback = rememberUpdatedState(onPlaybackPositionFinalized)
    val mediaProgressCallback = rememberUpdatedState(onMediaProgressChanged)
    val persistPosition: (Long) -> Unit = { position ->
        val safePosition = position.coerceAtLeast(0L)
        lastPersistedPositionMs = safePosition
        positionChangeCallback.value(safePosition)
        fileIdentity?.let { identity ->
            mediaProgressCallback.value(identity, MediaProgress(audioPositionMs = safePosition))
        }
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus) {
        if (shouldRequestKeyboardFocus) {
            focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    val togglePlayback: () -> Unit = {
        if (isPlaying) {
            playback.pause()
            isPlaying = false
            persistPosition(playback.positionMs())
        } else if (!isLoading && playbackError == null && track.durationMs > 0) {
            scope.launch {
                if (playback.positionMs() >= track.durationMs) {
                    playback.seekTo(0)
                    positionMs = 0f
                    persistPosition(0)
                }
                playbackError = withContext(Dispatchers.Default) { playback.play() }
                isPlaying = playbackError == null && playback.isPlaying()
            }
        }
    }

    val seekBy: (Long) -> Unit = { offsetMs ->
        if (playbackError == null && track.durationMs > 0) {
            val target = (playback.positionMs() + offsetMs).coerceIn(0L, track.durationMs)
            playback.seekTo(target)
            positionMs = target.toFloat()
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
                    seekBy(-AUDIO_SEEK_STEP_MS)
                    true
                }
                PreviewColumnKeyboardCommand.SEEK_FORWARD -> {
                    seekBy(AUDIO_SEEK_STEP_MS)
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

    LaunchedEffect(path, playback) {
        isLoading = true
        val identityDeferred = async(Dispatchers.Default) {
            runCatching { fileSystemProvider.contentIdentity(path) }.getOrNull()
        }
        val loaded = withContext(Dispatchers.Default) { playback.load(path) }
        val identity = identityDeferred.await()
        fileIdentity = identity
        track = loaded
        isLoading = false
        playbackError = loaded.error
        if (loaded.error == null && loaded.durationMs > 0) {
            val identityPosition = identity?.let { savedMediaProgress[it]?.audioPositionMs }
            val restoredPositionMs = (identityPosition ?: initialPlaybackPositionMs).coerceIn(0L, loaded.durationMs)
            val resumePositionMs = if (restoredPositionMs >= loaded.durationMs) 0L else restoredPositionMs
            playback.seekTo(resumePositionMs)
            positionMs = resumePositionMs.toFloat()
            persistPosition(resumePositionMs)
            playbackError = withContext(Dispatchers.Default) { playback.play() }
            isPlaying = playbackError == null && playback.isPlaying()
        }
    }

    LaunchedEffect(path, playback) {
        while (true) {
            delay(200)
            val currentPositionMs = playback.positionMs().coerceIn(0L, track.durationMs.coerceAtLeast(0L))
            val currentlyPlaying = playback.isPlaying()
            if (!isSeeking) positionMs = currentPositionMs.toFloat()
            isPlaying = currentlyPlaying
            val deltaSinceSave = currentPositionMs - lastPersistedPositionMs
            if (currentPositionMs != lastPersistedPositionMs &&
                (!currentlyPlaying || deltaSinceSave >= AUDIO_POSITION_CHECKPOINT_MS)
            ) {
                persistPosition(currentPositionMs)
            }
            if (!isPlaying && track.durationMs > 0 && positionMs >= track.durationMs) {
                positionMs = track.durationMs.toFloat()
            }
        }
    }

    DisposableEffect(playback) {
        onDispose {
            val finalPositionMs = playback.positionMs()
                .coerceIn(0L, track.durationMs.coerceAtLeast(0L))
            if (track.durationMs > 0) {
                if (finalPositionMs != lastPersistedPositionMs) persistPosition(finalPositionMs)
                positionFinalizedCallback.value(finalPositionMs)
            }
            playback.close()
        }
    }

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
                                            if (event.buttons.isSecondaryPressed) {
                                                focusRequester.requestFocus()
                                                onHeaderRightClick()
                                            } else if (event.buttons.isPrimaryPressed) {
                                                focusRequester.requestFocus()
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
                                imageVector = Icons.Filled.MusicNote,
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
                }
            }

            HorizontalDivider()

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
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "Audio file",
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = playbackError ?: if (isLoading) "Loading audio…" else "Audio preview",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (playbackError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 3
                )

                Spacer(Modifier.height(12.dp))
                Slider(
                    value = positionMs,
                    onValueChange = {
                        isSeeking = true
                        positionMs = it
                    },
                    onValueChangeFinished = {
                        val seekPositionMs = positionMs.toLong()
                        playback.seekTo(seekPositionMs)
                        isSeeking = false
                        persistPosition(seekPositionMs)
                    },
                    valueRange = 0f..track.durationMs.coerceAtLeast(1).toFloat(),
                    enabled = !isLoading && playbackError == null && track.durationMs > 0,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatAudioTime(positionMs.toLong()), style = MaterialTheme.typography.labelSmall)
                    Text(formatAudioTime(track.durationMs), style = MaterialTheme.typography.labelSmall)
                }

                Spacer(Modifier.height(8.dp))
                IconButton(
                    onClick = togglePlayback,
                    enabled = !isLoading && playbackError == null && track.durationMs > 0,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}

private const val AUDIO_SEEK_STEP_MS = 5_000L
private const val AUDIO_POSITION_CHECKPOINT_MS = 1_000L

private fun formatAudioTime(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0) / 1000)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
