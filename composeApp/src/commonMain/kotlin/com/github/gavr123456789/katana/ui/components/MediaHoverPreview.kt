package com.github.gavr123456789.katana.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.yuroyami.kiteplayer.KitePlayer
import io.github.yuroyami.kiteplayer.MediaItem
import io.github.yuroyami.kiteplayer.SeekMode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun rememberMediaPreviewLoader(
    player: KitePlayer,
    path: String,
    fileName: String
): suspend (Long) -> MediaPreviewFrame? {
    var hoverPlayer by remember(path) { mutableStateOf<KitePlayer?>(null) }
    var hoverPlayerPath by remember(path) { mutableStateOf<String?>(null) }
    val hoverMutex = remember(path) { Mutex() }
    val captureHoverFrame: suspend (Long) -> MediaPreviewFrame? = { positionMs ->
        hoverMutex.withLock {
            runCatching {
                val target = positionMs.milliseconds
                var capturePlayer: KitePlayer? = hoverPlayer
                if (capturePlayer == null) {
                    capturePlayer = KitePlayer()
                    hoverPlayer = capturePlayer
                }
                val openedPlayer = requireNotNull(capturePlayer)
                if (hoverPlayerPath != path || openedPlayer.state.value.media?.uri != path) {
                    if (openedPlayer.state.value.media != null) openedPlayer.stop()
                    openedPlayer.open(MediaItem(uri = path, title = fileName))
                    hoverPlayerPath = path
                }
                openedPlayer.seek(target, SeekMode.KeyframeThenRefine)
                openedPlayer.captureFrame(false).let { frame ->
                    capturedFrameToImage(frame)?.let { bitmap ->
                        MediaPreviewFrame(bitmap = bitmap, thumbnail = null)
                    }
                }
            }.getOrNull()
        }
    }
    val loadPreview: suspend (Long) -> MediaPreviewFrame? = { positionMs ->
        val streamThumbnail = runCatching { player.thumbnailAt(positionMs.milliseconds) }.getOrNull()
        streamThumbnail?.let { thumbnail ->
            decodeImageBitmap(thumbnail.image)?.let { bitmap ->
                MediaPreviewFrame(bitmap = bitmap, thumbnail = thumbnail)
            }
        } ?: captureHoverFrame(positionMs)
    }
    DisposableEffect(path) {
        onDispose {
            hoverPlayer?.close()
            hoverPlayer = null
        }
    }
    return loadPreview
}
