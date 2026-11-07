package com.github.gavr123456789.katana.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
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
    PreviewHeaderSurface(
        path = title,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        isTargetSelected = false,
        dimensions = dimensions,
        focusRequester = null,
        onHeaderClick = null,
        onHeaderRightClick = onHeaderRightClick,
        titleText = title
    ) {
        PreviewExpandButton(
            isExpanded = isExpanded,
            onExpandClick = onExpandClick,
            dimensions = dimensions
        )
        PreviewHeaderIconButton(
            tooltip = "Duplicate book column",
            icon = Icons.Filled.ContentCopy,
            contentDescription = "Duplicate book column",
            dimensions = dimensions,
            enabled = onDuplicateRequest != null,
            onClick = { onDuplicateRequest?.invoke() }
        )
        PreviewHeaderIconButton(
            tooltip = "Close book column",
            icon = Icons.Filled.Close,
            contentDescription = "Close book column",
            dimensions = dimensions,
            enabled = canClose && onCloseRequest != null,
            onClick = { onCloseRequest?.invoke() }
        )
    }
}
