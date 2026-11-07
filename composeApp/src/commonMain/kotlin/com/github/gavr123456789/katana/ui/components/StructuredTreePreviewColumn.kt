package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.loadStructuredTreeColumn
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StructuredTreePreviewColumn(
    format: String,
    path: String,
    fileName: String,
    readText: (String) -> String,
    isExpanded: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    keyboardShortcutsEnabled: Boolean,
    onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit,
    onOpenStructuredItem: (FileSystemItem, Boolean) -> Unit
) {
    var columnData by remember(path) { mutableStateOf<ColumnData?>(null) }
    var error by remember(path) { mutableStateOf<String?>(null) }

    LaunchedEffect(path) {
        columnData = null
        error = null
        try {
            columnData = withContext(Dispatchers.Default) { loadStructuredTreeColumn(path, readText) }
        } catch (failure: Throwable) {
            error = failure.message ?: "could not read this file"
        }
    }

    PreviewColumnShell(
        shape = shape,
        focusable = false
    ) {
        val data = columnData
        when {
            error != null -> CenterMessage(title = "Unable to preview $format", detail = error)
            data == null -> CenterProgress()
            else -> DirectoryColumn(
                columnData = data,
                fileSystemProvider = null,
                cachedRecursiveDirectorySizes = emptyMap(),
                onRecursiveDirectorySizesCalculated = {},
                columnTitle = fileName,
                selectedIndex = -1,
                selectedFiles = emptySet(),
                isSelectionSuppressed = true,
                isSortBarVisible = false,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                shape = shape,
                shouldRequestKeyboardFocus = shouldRequestKeyboardFocus,
                requestFirstItemKeyboardFocus = false,
                onKeyboardFocusRequestConsumed = onKeyboardFocusRequestConsumed,
                onKeyboardFocusGained = {},
                onKeyboardFocusLeft = {},
                onKeyboardFocusedItemChanged = onKeyboardFocusedItemChanged,
                fileShortcutsEnabled = false,
                onFileShortcut = {},
                onTreeShortcut = { false },
                onItemClick = { _, item, fromKeyboard -> onOpenStructuredItem(item, fromKeyboard) },
                onItemSelectionClick = { _, _, _ -> },
                onItemRightClick = {},
                onItemDoubleClick = {},
                onActivateDirectory = {},
                onSelectAllItems = {},
                onClearSelection = {},
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                treeIndex = treeIndex,
                isTreeRoot = false,
                onTreeColumnCenter = { _, _ -> },
                onTreeDragChanged = onTreeDragChanged,
                onCopyColumn = {},
                onOpenTerminal = {},
                onOpenNativeTerminal = {},
                onCloseColumn = onCloseRequest,
                canCloseTree = true,
                onSortChange = {},
                collapsedGroupTitles = emptySet(),
                onCollapsedGroupTitlesChange = {},
                onScrollHorizontally = {},
                isLoading = false
            )
        }
    }
}
