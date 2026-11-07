package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun MediaPreviewHeader(
    path: String,
    fileName: String,
    isVideo: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    muted: Boolean,
    volume: Float,
    speed: Double,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSpeedChange: (Double) -> Unit,
    showSubtitleDialog: Boolean,
    onSubtitleDialogOpen: () -> Unit,
    hasChapters: Boolean,
    showChapterPane: Boolean,
    onChapterPaneToggle: () -> Unit,
    onMetadataDialogOpen: () -> Unit,
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    focusRequester: FocusRequester,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit
) {
            PreviewHeaderSurface(
                path = path,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                focusRequester = focusRequester,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                title = {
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
            ) {
PreviewNavigationButtons(
                        canNavigatePrevious = canNavigatePrevious,
                        canNavigateNext = canNavigateNext,
                        onNavigatePrevious = onNavigatePrevious,
                        onNavigateNext = onNavigateNext,
                        dimensions = dimensions
                    )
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
                        WithTooltip(if (muted) "Unmute" else "Mute") {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = if (muted || volume <= 0f) Icons.AutoMirrored.Filled.VolumeOff
                                    else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (muted) "Unmute" else "Mute",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                        if (volumeSliderWidth > 0.dp) {
                            MediaSliderCanvas(
                                value = if (muted) 0f else volume,
                                modifier = Modifier.width(volumeSliderWidth).height(24.dp),
                                trackInset = 6.dp,
                                showThumb = true,
                                onValueChange = onVolumeChange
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
                                                val currentIndex = ((speed - 1.0) / 0.25).roundToInt()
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
                                    text = "${speed}x",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = dimensions.headerTextSize)
                                )
                            }
                        }
                    }
                    WithTooltip("Subtitles") {
                        IconButton(
                            onClick = onSubtitleDialogOpen,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.Subtitles,
                                contentDescription = "Subtitles",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    if (hasChapters) {
                        WithTooltip(if (showChapterPane) "Hide chapters" else "Show chapters") {
                            IconButton(
                                onClick = onChapterPaneToggle,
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
                            onClick = onMetadataDialogOpen,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = "Media info",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    PreviewExpandButton(
                            isExpanded = isExpanded,
                            onExpandClick = onExpandClick,
                            dimensions = dimensions
                        )
            }
}
