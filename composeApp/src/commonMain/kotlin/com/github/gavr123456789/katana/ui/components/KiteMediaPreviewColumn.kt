package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.ContentScale
import com.github.gavr123456789.katana.models.PreviewEntry
import io.github.yuroyami.kiteplayer.SubtitleSource
import io.github.yuroyami.kiteplayer.TrackId
import io.github.yuroyami.kiteplayer.TrackKind
import kotlinx.coroutines.launch
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.MediaPlaybackSession
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kiteplayer.PlaybackStatus
import io.github.yuroyami.kiteplayer.compose.KitePlayerVideo
import io.github.yuroyami.kiteplayer.compose.KiteRenderPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun KiteMediaPreviewColumn(
    session: MediaPlaybackSession,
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
    autoNextEnabled: Boolean = false,
    onToggleAutoNext: () -> Unit = {}
) {
    val player = session.player ?: return
    val (path, fileName, _, isVideo) = session.source
    val snapshot by player.state.collectAsState()
    val progress by player.progress.collectAsState()
    val focusRequester = remember(path) { FocusRequester() }
    var seekPositionMs by remember(path) { mutableStateOf<Long?>(null) }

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
            session.seekTo(chapter.start.inWholeMilliseconds)
        }
    }
    val selectSubtitle: (TrackId?) -> Unit = { id ->
        coroutineScope.launch {
            runCatching { player.selectTrack(TrackKind.Subtitle, id) }.onFailure {
                if (it is CancellationException) {
                    ensureActive()
                }
            }
        }
    }
    val addExternalSubtitle: (String) -> Unit = { subtitlePath ->
        coroutineScope.launch {
            runCatching {
                player.addExternalSubtitle(
                    SubtitleSource(uri = subtitlePath, selectImmediately = true)
                )
            }.onFailure {
                if (it is CancellationException) {
                    ensureActive()
                }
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
                    session.seekBy(-5_000L)
                    true
                }
                PreviewColumnKeyboardCommand.SEEK_FORWARD -> {
                    session.seekBy(5_000L)
                    true
                }
                PreviewColumnKeyboardCommand.TOGGLE_PLAYBACK -> {
                    session.togglePlayback()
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

    LaunchedEffect(path) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus) {
        if (shouldRequestKeyboardFocus) {
            focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    LaunchedEffect(snapshot.status, autoNextEnabled, canNavigateNext) {
        if (!isVideo && autoNextEnabled && snapshot.status == PlaybackStatus.Ended && canNavigateNext) {
            session.persistPosition(0L)
            onNavigateNext()
        }
    }

    val hasVideo = snapshot.videoSize != null
    var videoControlsVisible by remember(path, hasVideo) { mutableStateOf(hasVideo) }
    var lastVideoPointerActivityMs by remember(path, hasVideo) {
        mutableLongStateOf(getCurrentTimeMillis())
    }
    val showVideoControls: () -> Unit = {
        videoControlsVisible = true
        lastVideoPointerActivityMs = getCurrentTimeMillis()
    }
    LaunchedEffect(path, hasVideo) {
        if (!hasVideo) return@LaunchedEffect
        while (true) {
            delay(500.milliseconds)
            if (videoControlsVisible &&
                getCurrentTimeMillis() - lastVideoPointerActivityMs >= 3_000L
            ) {
                videoControlsVisible = false
            }
        }
    }

    PreviewColumnShell(
        shape = shape,
        focusRequester = focusRequester,
        onPreviewKeyEvent = onPreviewKeyEvent
    ) {
        Column {
            MediaPreviewHeader(
                path = path,
                fileName = fileName,
                isVideo = isVideo,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                canNavigatePrevious = canNavigatePrevious,
                canNavigateNext = canNavigateNext,
                onNavigatePrevious = onNavigatePrevious,
                onNavigateNext = onNavigateNext,
                muted = snapshot.muted,
                volume = snapshot.volume,
                speed = snapshot.speed,
                onToggleMute = onToggleMute,
                onVolumeChange = onVolumeChange,
                onSpeedChange = onSpeedChange,
                onSubtitleDialogOpen = { showSubtitleDialog = true },
                hasChapters = chapters.isNotEmpty(),
                showChapterPane = showChapterPane,
                onChapterPaneToggle = { showChapterPane = !showChapterPane },
                onMetadataDialogOpen = { showMetadataDialog = true },
                showAutoNextButton = !isVideo,
                autoNextEnabled = autoNextEnabled,
                onToggleAutoNext = onToggleAutoNext,
                isExpanded = isExpanded,
                onExpandClick = onExpandClick,
                focusRequester = focusRequester,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick
            )

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(hasVideo) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Move ||
                                    event.type == PointerEventType.Press
                                ) {
                                    showVideoControls()
                                }
                            }
                        }
                    }
                    .pointerInput(hasVideo) {
                        detectTapGestures {
                            showVideoControls()
                            session.togglePlayback()
                        }
                    }
            ) {
                val mediaContent: @Composable BoxScope.() -> Unit = {
                    if (hasVideo) {
                        KitePlayerVideo(
                            player = player,
                            modifier = Modifier.fillMaxSize(),
                            path = KiteRenderPath.ComposeCanvas
                        )
                        MediaControls(
                            positionMs = seekPositionMs ?: progress.position.inWholeMilliseconds,
                            durationMs = snapshot.duration?.inWholeMilliseconds ?: 0L,
                            isPlaying = snapshot.status.isActive,
                            enabled = snapshot.seekable && snapshot.duration != null,
                            dimensions = dimensions,
                            showHoverPreview = true,
                            requestPreview = requestPreview,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            onTogglePlayback = session::togglePlayback,
                            onSeekFraction = { fraction ->
                                val durationMs = snapshot.duration?.inWholeMilliseconds ?: return@MediaControls
                                val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                                seekPositionMs = target
                                session.seekTo(target)
                            },
                            onSeekFinished = {
                                seekPositionMs = null
                                focusRequester.requestFocus()
                            },
                            onToggleFinished = focusRequester::requestFocus,
                            visible = videoControlsVisible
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
                                text = session.error ?: if (session.isLoading) "Opening media…" else "Media preview",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (session.error != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 3
                            )
                        }
                        MediaControls(
                            positionMs = seekPositionMs ?: progress.position.inWholeMilliseconds,
                            durationMs = snapshot.duration?.inWholeMilliseconds ?: 0L,
                            isPlaying = snapshot.status.isActive,
                            enabled = snapshot.seekable && snapshot.duration != null,
                            dimensions = dimensions,
                            showHoverPreview = false,
                            requestPreview = null,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            onTogglePlayback = session::togglePlayback,
                            onSeekFraction = { fraction ->
                                val durationMs = snapshot.duration?.inWholeMilliseconds ?: return@MediaControls
                                val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                                seekPositionMs = target
                                session.seekTo(target)
                            },
                            onSeekFinished = {
                                seekPositionMs = null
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
