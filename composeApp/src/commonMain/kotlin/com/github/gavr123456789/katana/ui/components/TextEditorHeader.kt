package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    PreviewHeaderSurface(
        path = fileName,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        isTargetSelected = false,
        dimensions = dimensions,
        focusRequester = null,
        onHeaderClick = null,
        onHeaderRightClick = onHeaderRightClick,
        titleText = fileName + if (isDirty) " *" else ""
    ) {
        PreviewExpandButton(
            isExpanded = isExpanded,
            onExpandClick = onExpandClick,
            dimensions = dimensions
        )
        if (isMarkdownDocument) {
            PreviewHeaderIconButton(
                tooltip = if (isMarkdownPreviewVisible) "Edit Markdown" else "Preview Markdown",
                icon = if (isMarkdownPreviewVisible) Icons.Filled.Edit else Icons.Filled.Visibility,
                contentDescription = if (isMarkdownPreviewVisible) "Edit Markdown" else "Preview Markdown",
                dimensions = dimensions,
                onClick = onMarkdownPreviewToggle
            )
        }
        PreviewHeaderIconButton(
            tooltip = "Duplicate text column",
            icon = Icons.Default.ContentCopy,
            contentDescription = "Duplicate",
            dimensions = dimensions,
            enabled = onDuplicateRequest != null,
            onClick = { onDuplicateRequest?.invoke() }
        )
        PreviewHeaderIconButton(
            tooltip = if (canClose) "Close text column" else "Save or discard changes before closing",
            icon = Icons.Default.Close,
            contentDescription = "Close",
            dimensions = dimensions,
            enabled = canClose,
            tint = LocalContentColor.current.copy(alpha = if (canClose) 1f else 0.38f),
            onClick = { onCloseRequest?.invoke() }
        )
    }
}
