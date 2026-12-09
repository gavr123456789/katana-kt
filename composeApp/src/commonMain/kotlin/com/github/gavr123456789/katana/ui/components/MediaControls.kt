package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kiteplayer.StreamThumbnail
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

internal val mediaSpeedSteps = listOf(1.0, 1.25, 1.5, 1.75, 2.0)

@Composable
internal fun MediaControls(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    dimensions: UiDimensions,
    modifier: Modifier = Modifier,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onToggleFinished: () -> Unit,
    visible: Boolean = true,
    showHoverPreview: Boolean = false,
    requestPreview: (suspend (Long) -> MediaPreviewFrame?)? = null
) {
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

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it }
    ) {
        Column(
            modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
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
        MediaTransportRow(
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            enabled = enabled,
            dimensions = dimensions,
            playIconSize = 26.dp,
            playButtonSize = 32.dp,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
            onTogglePlayback = {
                onTogglePlayback()
                onToggleFinished()
            },
            onSeekFraction = onSeekFraction,
            onSeekFinished = onSeekFinished,
            onHoverFraction = { hoverFraction = it }
        )
        }
    }
}

@Composable
internal fun MediaTransportRow(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    dimensions: UiDimensions,
    modifier: Modifier = Modifier,
    playIconSize: Dp = dimensions.headerIconSize,
    playButtonSize: Dp = dimensions.headerButtonSize,
    inactiveTrackColor: Color? = null,
    playbackEnabled: Boolean = true,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onHoverFraction: ((Float?) -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().then(modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PreviewHeaderIconButton(
            tooltip = if (isPlaying) "Pause" else "Play",
            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            dimensions = dimensions,
            iconSize = playIconSize,
            buttonSize = playButtonSize,
            enabled = playbackEnabled,
            onClick = onTogglePlayback
        )
        Text(
            text = formatMediaTime(positionMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        MediaSliderCanvas(
            value = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else {
                0f
            },
            modifier = Modifier.weight(1f).height(16.dp),
            enabled = enabled,
            inactiveColor = inactiveTrackColor,
            onValueChange = onSeekFraction,
            onDragFinished = onSeekFinished,
            onHoverFraction = onHoverFraction
        )
        Text(
            text = formatMediaTime(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun MediaThumbnailPreview(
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


internal fun mediaChapterEntryId(index: Int): String = "chapter-$index"

internal fun formatMediaTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0L) / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}


