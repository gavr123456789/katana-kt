package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FileKeyboardCommand
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.models.initialDirectorySortOrder
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.getParentPath
import com.github.gavr123456789.katana.utils.openFileInDefaultApp
import com.github.gavr123456789.katana.utils.sortItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// fake root path for the panel column so nothing touches a real directory
const val VIRTUAL_SELECTION_PATH = "katana://selection"

@Composable
fun VirtualSelectionPanel(
    itemPaths: Set<String>,
    selectedFiles: Set<String>,
    pendingPaths: Set<String>,
    basePathLabel: String,
    fileSystemProvider: FileSystemProvider?,
    dimensions: UiDimensions,
    shape: Shape,
    onItemGesture: (FileSystemItem, Boolean, Boolean, List<String>) -> Unit,
    onSelectAllItems: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onFileShortcut: (FileKeyboardCommand) -> Unit,
    onClose: () -> Unit
) {
    var items by remember { mutableStateOf<List<FileSystemItem>>(emptyList()) }
    var isItemsLoaded by remember { mutableStateOf(false) }
    var sortType by remember { mutableStateOf(SortType.NAME) }
    var sortOrder by remember { mutableStateOf(SortOrder.ASCENDING) }
    var collapsedGroupTitles by remember { mutableStateOf<Set<String>>(emptySet()) }

    // load real metadata for every captured path grouped by parent folder
    LaunchedEffect(itemPaths, fileSystemProvider) {
        val loaded = withContext(Dispatchers.Default) {
            itemPaths
                .groupBy { getParentPath(it) }
                .flatMap { (parentDirectory, paths) ->
                    val wanted = paths.toSet()
                    fileSystemProvider?.listFiles(parentDirectory)
                        .orEmpty()
                        .filter { it.path in wanted }
                }
        }
        items = loaded
        isItemsLoaded = true
    }

    val sortedItems = remember(items, sortType, sortOrder) {
        sortItems(items, sortType, sortOrder)
    }
    val orderedPaths = remember(sortedItems) { sortedItems.map { it.path } }
    val columnData = remember(sortedItems, sortType, sortOrder) {
        ColumnData(
            path = VIRTUAL_SELECTION_PATH,
            items = sortedItems,
            sortType = sortType,
            sortOrder = sortOrder
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DirectoryColumn(
                columnData = columnData,
                fileSystemProvider = fileSystemProvider,
                cachedRecursiveDirectorySizes = emptyMap(),
                onRecursiveDirectorySizesCalculated = {},
                columnTitle = "Selected files",
                columnSubtitle = "Results are created in $basePathLabel",
                selectedIndex = -1,
                selectedFiles = selectedFiles,
                pendingItemPaths = pendingPaths,
                isSelectionSuppressed = false,
                isSortBarVisible = true,
                isTargetSelected = false,
                dimensions = dimensions,
                shape = shape,
                shouldRequestKeyboardFocus = false,
                requestFirstItemKeyboardFocus = false,
                onKeyboardFocusRequestConsumed = {},
                onKeyboardFocusGained = {},
                onKeyboardFocusLeft = {},
                onKeyboardFocusedItemChanged = {},
                fileShortcutsEnabled = true,
                onFileShortcut = onFileShortcut,
                onTreeShortcut = { false },
                onItemClick = { _, item, _ ->
                    onItemGesture(item, true, false, orderedPaths)
                },
                onItemSelectionClick = { item, additive, rangeSelect ->
                    onItemGesture(item, additive, rangeSelect, orderedPaths)
                },
                onItemRightClick = { item ->
                    onItemGesture(item, true, false, orderedPaths)
                },
                onItemDoubleClick = { item ->
                    if (item.isDirectory) onOpenDirectory(item.path)
                    else openFileInDefaultApp(item.path)
                },
                onActivateDirectory = {},
                onSelectAllItems = { paths -> onSelectAllItems(paths) },
                onClearSelection = onClearSelection,
                onHeaderClick = {},
                onHeaderRightClick = {},
                treeIndex = 0,
                isTreeRoot = true,
                onTreeColumnCenter = { _, _ -> },
                onTreeDragChanged = { _, _, _ -> },
                onCopyColumn = { _ -> },
                onOpenTerminal = {},
                onOpenNativeTerminal = {},
                onCloseColumn = onClose,
                canCloseTree = true,
                onSortChange = { requestedType ->
                    if (requestedType == sortType) {
                        sortOrder = when (sortOrder) {
                            SortOrder.NONE -> initialDirectorySortOrder(requestedType)
                            SortOrder.ASCENDING -> SortOrder.DESCENDING
                            SortOrder.DESCENDING -> SortOrder.ASCENDING
                        }
                    } else {
                        sortType = requestedType
                        sortOrder = initialDirectorySortOrder(requestedType)
                    }
                },
                collapsedGroupTitles = collapsedGroupTitles,
                onCollapsedGroupTitlesChange = { collapsedGroupTitles = it },
                onScrollHorizontally = {},
                isLoading = !isItemsLoaded
            )
        }
    }
}
