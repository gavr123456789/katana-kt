package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.MediaPlaybackSession
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.MediaPreviewNeighbors
import io.github.yuroyami.kiteplayer.PlaybackStatus
import io.github.yuroyami.kiteplayer.SubtitleSource
import io.github.yuroyami.kiteplayer.TrackKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@Composable
internal fun BackgroundMediaBar(
    session: MediaPlaybackSession?,
    neighbors: MediaPreviewNeighbors?,
    dimensions: UiDimensions,
    fileSystemProvider: FileSystemProvider,
    autoNextEnabled: Boolean,
    onToggleAutoNext: () -> Unit,
    onNavigate: (MediaPlaybackSession, String) -> Unit,
    onStop: (MediaPlaybackSession) -> Unit,
    onOpenInNewTree: (MediaPlaybackSession) -> Unit
) {
    val readySession = session?.takeIf { it.player != null }
    AnimatedVisibility(
        visible = session != null,
        enter = slideInVertically(tween(250)) { it } + expandVertically(tween(250), Alignment.Bottom),
        exit = slideOutVertically(tween(250)) { it } + shrinkVertically(tween(250), Alignment.Bottom)
    ) {
        // Keep the controls drawn while the bar slides out.
        var lastSession by remember { mutableStateOf(readySession) }
        SideEffect { if (readySession != null) lastSession = readySession }
        val displayedSession = readySession ?: lastSession ?: return@AnimatedVisibility
        key(displayedSession) {
            BackgroundMediaControls(
                session = displayedSession,
                active = session === displayedSession,
                neighbors = neighbors,
                dimensions = dimensions,
                fileSystemProvider = fileSystemProvider,
                autoNextEnabled = autoNextEnabled,
                onToggleAutoNext = onToggleAutoNext,
                onNavigate = { onNavigate(displayedSession, it) },
                onStop = { onStop(displayedSession) },
                onOpenInNewTree = { onOpenInNewTree(displayedSession) }
            )
        }
    }
}

@Composable
private fun BackgroundMediaControls(
    session: MediaPlaybackSession,
    active: Boolean,
    neighbors: MediaPreviewNeighbors?,
    dimensions: UiDimensions,
    fileSystemProvider: FileSystemProvider,
    autoNextEnabled: Boolean,
    onToggleAutoNext: () -> Unit,
    onNavigate: (String) -> Unit,
    onStop: () -> Unit,
    onOpenInNewTree: () -> Unit
) {
    val player = session.player ?: return
    val snapshot by player.state.collectAsState()
    val progress by player.progress.collectAsState()
    val scope = rememberCoroutineScope()
    val (path, fileName, _, isVideo) = session.source
    var showMenu by remember { mutableStateOf(false) }
    var showSubtitles by remember { mutableStateOf(false) }
    var showMetadata by remember { mutableStateOf(false) }
    var seekPositionMs by remember { mutableStateOf<Long?>(null) }

    val nextPath = neighbors?.nextPath
    LaunchedEffect(active, snapshot.status, autoNextEnabled, nextPath) {
        if (active && !isVideo && autoNextEnabled && snapshot.status == PlaybackStatus.Ended && nextPath != null) {
            session.persistPosition(0L)
            onNavigate(nextPath)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensions.headerButtonSize + dimensions.rowVerticalPadding)
                .padding(start = dimensions.rowHorizontalPadding, end = dimensions.rowHorizontalPadding / 2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fileName,
                modifier = Modifier.weight(1f, fill = true),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.headerTextSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            PreviewNavigationButtons(
                canNavigatePrevious = active && neighbors?.previousPath != null,
                canNavigateNext = active && nextPath != null,
                onNavigatePrevious = { neighbors?.previousPath?.let(onNavigate) },
                onNavigateNext = { nextPath?.let(onNavigate) },
                dimensions = dimensions
            )
            MediaVolumeControls(
                muted = snapshot.muted,
                volume = snapshot.volume,
                dimensions = dimensions,
                onToggleMute = { if (active) player.setMuted(!snapshot.muted) },
                onVolumeChange = { if (active) player.setVolume(it.coerceIn(0f, 1f)) }
            )
            MediaSpeedButton(snapshot.speed, dimensions) { if (active) player.setSpeed(it) }
            Box {
                PreviewHeaderIconButton(
                    tooltip = "Media options",
                    icon = Icons.Filled.MoreVert,
                    contentDescription = "Media options",
                    dimensions = dimensions,
                    enabled = active,
                    onClick = { showMenu = true }
                )
                DropdownMenu(expanded = active && showMenu, onDismissRequest = { showMenu = false }) {
                    if (!isVideo) {
                        DropdownMenuItem(
                            text = { Text(if (autoNextEnabled) "Turn off auto next" else "Turn on auto next") },
                            onClick = {
                                showMenu = false
                                onToggleAutoNext()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Subtitles") },
                            onClick = {
                                showMenu = false
                                showSubtitles = true
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Media info") },
                        onClick = {
                            showMenu = false
                            showMetadata = true
                        }
                    )
                    snapshot.chapters.forEach { chapter ->
                        DropdownMenuItem(
                            text = { Text(chapter.title ?: "Chapter ${chapter.index + 1}") },
                            onClick = {
                                showMenu = false
                                session.seekTo(chapter.start.inWholeMilliseconds)
                            }
                        )
                    }
                }
            }
            PreviewHeaderIconButton(
                tooltip = "Stop background playback",
                icon = Icons.Filled.Close,
                contentDescription = "Stop background playback",
                dimensions = dimensions,
                enabled = active,
                onClick = onStop
            )
            PreviewHeaderIconButton(
                tooltip = "Open playing file in a new tree",
                icon = Icons.Filled.ArrowDropUp,
                contentDescription = "Open playing file in a new tree",
                dimensions = dimensions,
                enabled = active,
                onClick = onOpenInNewTree
            )
        }
        (session.error ?: snapshot.error?.message)?.let { error ->
            Text(
                text = error,
                modifier = Modifier.padding(horizontal = dimensions.rowHorizontalPadding),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        val durationMs = snapshot.duration?.inWholeMilliseconds ?: 0L
        MediaTransportRow(
            positionMs = seekPositionMs ?: progress.position.inWholeMilliseconds,
            durationMs = durationMs,
            isPlaying = snapshot.status.isActive,
            enabled = active && snapshot.seekable && durationMs > 0L,
            dimensions = dimensions,
            modifier = Modifier
                .padding(horizontal = dimensions.rowHorizontalPadding)
                .padding(bottom = dimensions.rowVerticalPadding / 2),
            playbackEnabled = active,
            onTogglePlayback = session::togglePlayback,
            onSeekFraction = { fraction ->
                val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
                seekPositionMs = target
                session.seekTo(target)
            },
            onSeekFinished = { seekPositionMs = null }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    if (active && showSubtitles) {
        MediaSubtitleDialog(
            tracks = snapshot.tracks.subtitles,
            selectedId = snapshot.tracks.selectedSubtitle,
            mediaPath = path,
            fileSystemProvider = fileSystemProvider,
            onSelect = { id ->
                scope.launch {
                    runCatching { player.selectTrack(TrackKind.Subtitle, id) }.onFailure {
                        if (it is CancellationException) {
                            ensureActive()
                        }
                    }
                }
                showSubtitles = false
            },
            onPickExternal = { subtitlePath ->
                scope.launch {
                    runCatching {
                        player.addExternalSubtitle(SubtitleSource(uri = subtitlePath, selectImmediately = true))
                    }.onFailure {
                        if (it is CancellationException) {
                            ensureActive()
                        }
                    }
                }
                showSubtitles = false
            },
            onDismiss = { showSubtitles = false }
        )
    }
    if (active && showMetadata) {
        MediaMetadataDialog(
            fileName = fileName,
            metadata = snapshot.metadata,
            onDismiss = { showMetadata = false }
        )
    }
}
