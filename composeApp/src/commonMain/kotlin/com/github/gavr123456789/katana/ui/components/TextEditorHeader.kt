package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun TextEditorHeader(
    fileName: String,
    isDirty: Boolean,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderRightClick: () -> Unit,
    dimensions: UiDimensions,
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    isMarkdownDocument: Boolean,
    isMarkdownPreviewVisible: Boolean,
    onMarkdownPreviewToggle: () -> Unit,
    onDuplicateRequest: (() -> Unit)?,
    canClose: Boolean,
    onCloseRequest: (() -> Unit)?
) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .treeHeaderReorderDrag(treeIndex, onTreeDragChanged)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    onHeaderRightClick()
                                }
                            }
                        }
                    },
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(
                        start = dimensions.rowHorizontalPadding,
                        end = dimensions.rowHorizontalPadding + dimensions.scrollbarClearance,
                        top = dimensions.rowVerticalPadding,
                        bottom = dimensions.rowVerticalPadding
                    ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = fileName + if (isDirty) " *" else "",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                        maxLines = 1
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviewExpandButton(
                            isExpanded = isExpanded,
                            onExpandClick = onExpandClick,
                            dimensions = dimensions
                        )
                        }
                        if (isMarkdownDocument) {
                            val markdownAction = if (isMarkdownPreviewVisible) "Edit Markdown" else "Preview Markdown"
                            WithTooltip(markdownAction) {
                                IconButton(
                                    onClick = onMarkdownPreviewToggle,
                                    modifier = Modifier.size(dimensions.headerButtonSize)
                                ) {
                                    Icon(
                                        imageVector = if (isMarkdownPreviewVisible) Icons.Filled.Edit else Icons.Filled.Visibility,
                                        contentDescription = markdownAction,
                                        modifier = Modifier.size(dimensions.headerIconSize)
                                    )
                                }
                            }
                        }
                        WithTooltip("Duplicate text column") {
                            IconButton(
                                onClick = { onDuplicateRequest?.invoke() },
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Duplicate",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                        }

                        WithTooltip(if (canClose) "Close text column" else "Save or discard changes before closing") {
                            IconButton(
                                onClick = { onCloseRequest?.invoke() },
                                enabled = canClose,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close",
                                    modifier = Modifier.size(dimensions.headerIconSize),
                                    tint = if (canClose) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
                                )
                            }
                        }
                    }
                }
            }
}
