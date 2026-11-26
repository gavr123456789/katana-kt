package com.github.gavr123456789.katana.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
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
    showAutoNextButton: Boolean = false,
    autoNextEnabled: Boolean = false,
    onToggleAutoNext: () -> Unit = {},
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    focusRequester: FocusRequester,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit
) {
            PreviewNavHeaderSurface(
                path = path,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                focusRequester = focusRequester,
                canNavigatePrevious = canNavigatePrevious,
                canNavigateNext = canNavigateNext,
                onNavigatePrevious = onNavigatePrevious,
                onNavigateNext = onNavigateNext,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                titleIcon = if (isVideo) Icons.Filled.VideoFile else Icons.Filled.MusicNote,
                titleText = fileName,
                isExpanded = isExpanded,
                onExpandClick = onExpandClick
            ) {
                    if (showAutoNextButton) {
                        PreviewHeaderIconButton(
                            tooltip = "Auto next",
                            icon = Icons.Filled.SkipNext,
                            contentDescription = if (autoNextEnabled) "Auto next enabled" else "Auto next disabled",
                            dimensions = dimensions,
                            tint = if (autoNextEnabled) MaterialTheme.colorScheme.primary else null,
                            onClick = onToggleAutoNext
                        )
                    }
                    MediaVolumeControls(
                        muted = muted,
                        volume = volume,
                        dimensions = dimensions,
                        onToggleMute = onToggleMute,
                        onVolumeChange = onVolumeChange
                    )
                    val currentSpeedIndex = ((speed - 1.0) / 0.25).toInt().coerceIn(0, mediaSpeedSteps.lastIndex)
                    PreviewHeaderTextButton(
                        label = "${speed}x",
                        tooltip = "Playback speed",
                        dimensions = dimensions,
                        textStyle = MaterialTheme.typography.titleSmall,
                        onSecondaryClick = {
                            val nextIndex = (currentSpeedIndex - 1 + mediaSpeedSteps.size) % mediaSpeedSteps.size
                            onSpeedChange(mediaSpeedSteps[nextIndex])
                        },
                        onClick = {
                            val nextIndex = (currentSpeedIndex + 1) % mediaSpeedSteps.size
                            onSpeedChange(mediaSpeedSteps[nextIndex])
                        }
                    )
                    PreviewHeaderIconButton(
                        tooltip = "Subtitles",
                        icon = Icons.Filled.Subtitles,
                        contentDescription = "Subtitles",
                        dimensions = dimensions,
                        onClick = onSubtitleDialogOpen
                    )
                    if (hasChapters) {
                        PreviewHeaderIconButton(
                            tooltip = if (showChapterPane) "Hide chapters" else "Show chapters",
                            icon = Icons.AutoMirrored.Filled.List,
                            contentDescription = if (showChapterPane) "Hide chapters" else "Show chapters",
                            dimensions = dimensions,
                            onClick = onChapterPaneToggle
                        )
                    }
                    PreviewHeaderIconButton(
                        tooltip = "Media info",
                        icon = Icons.Filled.Info,
                        contentDescription = "Media info",
                        dimensions = dimensions,
                        onClick = onMetadataDialogOpen
                    )
            }
}
