package com.github.gavr123456789.katana

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.utils.getFileName
import io.github.yuroyami.kiteplayer.KitePlayer
import io.github.yuroyami.kiteplayer.MediaItem
import io.github.yuroyami.kiteplayer.PlaybackStatus
import io.github.yuroyami.kiteplayer.compose.rememberKitePlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

internal data class MediaPlaybackSource(
    val path: String,
    val fileName: String,
    val directoryPath: String,
    val isVideo: Boolean
)

internal class MediaPlaybackSession(
    source: MediaPlaybackSource,
    private val onPositionChanged: (String, Long) -> Unit,
    private val onMediaProgressChanged: (String, MediaProgress) -> Unit
) {
    var source by mutableStateOf(source)
        private set
    var player by mutableStateOf<KitePlayer?>(null)
    var isLoading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var fileIdentity: String? = null
    var lastPersistedPositionMs: Long? = null

    val canContinueInBackground: Boolean
        get() = isLoading || player?.state?.value?.status?.isActive == true

    fun remapSource(path: String) {
        source = source.copy(path = path, fileName = getFileName(path), directoryPath = mediaParentPath(path))
    }

    fun persistPosition(positionMs: Long) {
        val safePosition = positionMs.coerceAtLeast(0L)
        if (safePosition == lastPersistedPositionMs) return
        lastPersistedPositionMs = safePosition
        onPositionChanged(source.path, safePosition)
        fileIdentity?.let { onMediaProgressChanged(it, MediaProgress(audioPositionMs = safePosition)) }
    }

    fun togglePlayback() {
        val player = player ?: return
        if (isLoading || error != null) return
        val snapshot = player.state.value
        if (snapshot.status.isActive) {
            player.pause()
        } else {
            if (snapshot.duration?.let { player.progress.value.position >= it } == true) {
                seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = player ?: return
        val snapshot = player.state.value
        val duration = snapshot.duration ?: return
        if (!snapshot.seekable) return
        val target = positionMs.coerceIn(0L, duration.inWholeMilliseconds)
        player.requestSeek(target.milliseconds)
        persistPosition(target)
    }

    fun seekBy(offsetMs: Long) {
        val progress = player?.progress?.value ?: return
        seekTo(progress.position.inWholeMilliseconds + offsetMs)
    }
}

/** Window-owned playback sessions. A preview column and the bottom bar can share the same session. */
internal class FinderMediaPlayback(
    private val onPositionChanged: (String, Long) -> Unit,
    private val onMediaProgressChanged: (String, MediaProgress) -> Unit
) {
    private data class Owner(val workspaceId: String, val column: NavigationColumnIdentity)

    private var previews by mutableStateOf(emptyMap<Owner, MediaPlaybackSession>())
    var background by mutableStateOf<MediaPlaybackSession?>(null)
        private set
    val sessions: List<MediaPlaybackSession>
        get() = previews.values.toList() + listOfNotNull(background)

    fun preview(workspaceId: String, column: NavigationColumnIdentity?): MediaPlaybackSession? =
        column?.let { previews[Owner(workspaceId, it)] }

    fun discardPreview(workspaceId: String, column: NavigationColumnIdentity) {
        previews = previews - Owner(workspaceId, column)
    }

    fun replaceBackground(current: MediaPlaybackSession, source: MediaPlaybackSource? = null) {
        if (background === current) background = source?.let(::newSession)
    }

    fun applyFileOperation(result: FileOperationResult) {
        val session = background
        when (result.operation) {
            "MOVE", "RENAME" -> if (session != null) {
                val path = remapFilePath(session.source.path, result.pathMappings)
                if (path != session.source.path) session.remapSource(path)
            }
            "DELETE" -> {
                fun wasDeleted(playback: MediaPlaybackSession) =
                    result.pathMappings.keys.any { isPathAtOrBelow(playback.source.path, it) }

                if (session != null && wasDeleted(session)) background = null
                previews = previews.filterValues { !wasDeleted(it) }
            }
        }
    }

    fun updatePreviews(workspaceId: String, state: FinderState) {
        val sources = buildMap {
            for (tree in state.navigationTrees) {
                var directoryPath: String? = null
                for (column in tree.columns) {
                    if (column is ColumnType.Directory) directoryPath = column.path
                    val source = when (column) {
                        is ColumnType.AudioPreview -> MediaPlaybackSource(
                            column.path, column.fileName, directoryPath ?: mediaParentPath(column.path), false
                        )
                        is ColumnType.VideoPreview -> MediaPlaybackSource(
                            column.path, column.fileName, directoryPath ?: mediaParentPath(column.path), true
                        )
                        else -> continue
                    }
                    put(Owner(workspaceId, NavigationColumnIdentity(tree.id, columnStableKey(column))), source)
                }
                for (node in tree.graph.nodes) {
                    for (column in node.tailColumns) {
                        val source = when (column) {
                            is ColumnType.AudioPreview -> MediaPlaybackSource(column.path, column.fileName, node.path, false)
                            is ColumnType.VideoPreview -> MediaPlaybackSource(column.path, column.fileName, node.path, true)
                            else -> continue
                        }
                        put(Owner(workspaceId, NavigationColumnIdentity(tree.id, columnStableKey(column))), source)
                    }
                }
            }
        }
        var detached = background
        var openedNewMedia = false
        val nextPreviews = sources.mapValues { (owner, source) ->
            previews[owner] ?: if (detached?.source?.path == source.path) {
                requireNotNull(detached).also { detached = null }
            } else {
                openedNewMedia = true
                newSession(source)
            }
        }
        background = when {
            openedNewMedia -> null
            background != null -> detached
            else -> previews.entries.lastOrNull { (owner, session) ->
                owner !in sources && session.canContinueInBackground
            }?.value
        }
        previews = nextPreviews
    }

    private fun newSession(source: MediaPlaybackSource) =
        MediaPlaybackSession(source, onPositionChanged, onMediaProgressChanged)
}

private fun mediaParentPath(path: String): String {
    val normalizedPath = path.replace('\\', '/')
    val parent = typedNavigationParent(normalizedPath) ?: "/"
    return if ('\\' in path && '/' !in path) parent.replace('/', '\\') else parent
}

@Composable
internal fun MaintainMediaPlayback(
    session: MediaPlaybackSession,
    fileSystemProvider: FileSystemProvider,
    initialPlaybackPositionMs: Long,
    savedMediaProgress: Map<String, MediaProgress>,
    onPlaybackPositionFinalized: (MediaPlaybackSource, Long) -> Unit
) {
    val player = rememberKitePlayer()
    SideEffect { session.player = player }

    LaunchedEffect(session) {
        val source = session.source
        val identity = withContext(Dispatchers.Default) {
            runCatching { fileSystemProvider.contentIdentity(source.path) }.getOrNull()
        }
        session.fileIdentity = identity
        val resumePositionMs = (identity?.let { savedMediaProgress[it]?.audioPositionMs }
            ?: initialPlaybackPositionMs).coerceAtLeast(0L)
        try {
            val currentSource = session.source
            player.open(
                MediaItem(
                    uri = currentSource.path,
                    title = currentSource.fileName,
                    startPosition = resumePositionMs.takeIf { it > 0L }?.milliseconds
                )
            )
            player.setPreservePitch(true)
            player.play()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error is CancellationException) {
                ensureActive()
            }
            session.error = error.message ?: "Could not open media"
        } finally {
            session.isLoading = false
        }
    }

    LaunchedEffect(session) {
        while (true) {
            delay(200.milliseconds)
            if (session.isLoading || session.error != null) continue
            val status = player.state.value.status
            val positionMs = player.progress.value.position.inWholeMilliseconds
            val previousPositionMs = session.lastPersistedPositionMs ?: initialPlaybackPositionMs
            if (status == PlaybackStatus.Ended) {
                session.persistPosition(0L)
            } else if (positionMs != previousPositionMs &&
                (!status.isActive || positionMs - previousPositionMs >= 1_000L)
            ) {
                session.persistPosition(positionMs)
            }
        }
    }

    DisposableEffect(session) {
        onDispose {
            if (!session.isLoading && session.error == null) {
                val positionMs = if (player.state.value.status == PlaybackStatus.Ended) 0L
                    else player.progress.value.position.inWholeMilliseconds
                session.persistPosition(positionMs)
                onPlaybackPositionFinalized(session.source, positionMs)
            }
        }
    }
}
