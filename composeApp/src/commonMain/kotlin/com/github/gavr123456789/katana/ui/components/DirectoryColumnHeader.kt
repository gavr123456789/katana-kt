package com.github.gavr123456789.katana.ui.components

import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun DirectoryColumnHeader(
    columnTitle: String,
    columnSubtitle: String?,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    treeIndex: Int,
    canCloseTree: Boolean,
    isNotesPreviewAvailable: Boolean = false,
    onShowNotesPreview: () -> Unit = {},
    focusRequester: FocusRequester,
    onPointerFocusedPress: () -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onCloseColumn: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenNativeTerminal: () -> Unit,
    onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit
) {
    var headerLeftInWindow by remember { mutableFloatStateOf(0f) }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        headerLeftInWindow = coordinates.boundsInWindow().left
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            var downPosition: Offset? = null
                            var isDraggingTree = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                when (event.type) {
                                    PointerEventType.Press -> {
                                        if (event.buttons.isSecondaryPressed) {
                                            focusRequester.requestFocus()
                                            onPointerFocusedPress()
                                            onHeaderRightClick()
                                        } else if (event.buttons.isPrimaryPressed) {
                                            downPosition = change?.position
                                            isDraggingTree = false
                                            focusRequester.requestFocus()
                                            onPointerFocusedPress()
                                            onHeaderClick()
                                        }
                                    }
                                    PointerEventType.Move -> {
                                        val down = downPosition
                                        val position = change?.position
                                        if (down != null && position != null && event.buttons.isPrimaryPressed) {
                                            if (kotlin.math.abs(position.x - down.x) > 6.dp.toPx()) {
                                                isDraggingTree = true
                                            }
                                            if (isDraggingTree) {
                                                onTreeDragChanged(treeIndex, headerLeftInWindow + position.x, false)
                                                change.consume()
                                            }
                                        }
                                    }
                                    PointerEventType.Release -> {
                                        val position = change?.position
                                        if (isDraggingTree && position != null) {
                                            onTreeDragChanged(treeIndex, headerLeftInWindow + position.x, true)
                                            change.consume()
                                        }
                                        downPosition = null
                                        isDraggingTree = false
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    },
                color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = columnTitle,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                    )

                    if (isNotesPreviewAvailable) {
                        PreviewHeaderIconButton(
                            tooltip = "Show notes",
                            icon = Icons.Filled.Visibility,
                            contentDescription = "Show notes",
                            dimensions = dimensions,
                            onClick = onShowNotesPreview
                        )
                    }
                    DirectoryHeaderActions(
                        canCloseTree = canCloseTree,
                        dimensions = dimensions,
                        onCloseColumn = onCloseColumn,
                        onOpenTerminal = onOpenTerminal,
                        onOpenNativeTerminal = onOpenNativeTerminal,
                        onCopyColumn = onCopyColumn
                    )
                }
                if (columnSubtitle != null) {
                    Text(
                        text = columnSubtitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = dimensions.rowHorizontalPadding, end = dimensions.rowHorizontalPadding, bottom = dimensions.rowVerticalPadding),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = dimensions.labelTextSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }
}
