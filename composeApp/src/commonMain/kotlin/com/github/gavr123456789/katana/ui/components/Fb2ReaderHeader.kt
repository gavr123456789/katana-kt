package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun Fb2ReaderHeader(
    title: String,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderRightClick: () -> Unit,
    dimensions: UiDimensions,
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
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
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                        maxLines = 1
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PreviewExpandButton(
                            isExpanded = isExpanded,
                            onExpandClick = onExpandClick,
                            dimensions = dimensions
                        )
                        IconButton(
                            onClick = { onDuplicateRequest?.invoke() },
                            enabled = onDuplicateRequest != null,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate book column")
                        }
                        IconButton(
                            onClick = { onCloseRequest?.invoke() },
                            enabled = canClose && onCloseRequest != null,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close book column")
                        }
                    }
                }
            }
}
