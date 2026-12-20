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
                state = DirectoryColumnState(
                    columnData = columnData,
                    fileSystemProvider = fileSystemProvider,
                    cachedRecursiveDirectorySizes = emptyMap(),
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
                    fileShortcutsEnabled = true,
                    treeIndex = 0,
                    isTreeRoot = true,
                    canCloseTree = true,
                    collapsedGroupTitles = collapsedGroupTitles,
                    isLoading = !isItemsLoaded
                ),
                actions = object : DirectoryColumnActions {
                    override val onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit = onRecursiveDirectorySizesCalculated@{}
                    override val onKeyboardFocusRequestConsumed: () -> Unit = onKeyboardFocusRequestConsumed@{}
                    override val onKeyboardFocusGained: () -> Unit = onKeyboardFocusGained@{}
                    override val onKeyboardFocusLeft: () -> Unit = onKeyboardFocusLeft@{}
                    override val onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit = onKeyboardFocusedItemChanged@{}
                    override val onFileShortcut: (FileKeyboardCommand) -> Unit = onFileShortcut
                    override val onTreeShortcut: (Int) -> Boolean = onTreeShortcut@{ false }
                    override val onItemClick: (Int, FileSystemItem, Boolean) -> Unit = onItemClick@{ _, item, _ ->
                    onItemGesture(item, true, false, orderedPaths)
                }
                    override val onItemSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit = onItemSelectionClick@{ item, additive, rangeSelect ->
                    onItemGesture(item, additive, rangeSelect, orderedPaths)
                }
                    override val onItemRightClick: (FileSystemItem) -> Unit = onItemRightClick@{ item ->
                    onItemGesture(item, true, false, orderedPaths)
                }
                    override val onItemDoubleClick: (FileSystemItem) -> Unit = onItemDoubleClick@{ item ->
                    if (item.isDirectory) onOpenDirectory(item.path)
                    else openFileInDefaultApp(item.path)
                }
                    override val onActivateDirectory: () -> Unit = onActivateDirectory@{}
                    override val onSelectAllItems: (List<String>) -> Unit = onSelectAllItems@{ paths -> onSelectAllItems(paths) }
                    override val onClearSelection: () -> Unit = onClearSelection
                    override val onHeaderClick: () -> Unit = onHeaderClick@{}
                    override val onHeaderRightClick: () -> Unit = onHeaderRightClick@{}
                    override val onTreeColumnCenter: (Int, Float) -> Unit = onTreeColumnCenter@{ _, _ -> }
                    override val onTreeDragChanged: (Int, Float, Boolean) -> Unit = onTreeDragChanged@{ _, _, _ -> }
                    override val onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit = onCopyColumn@{ _ -> }
                    override val onOpenTerminal: () -> Unit = onOpenTerminal@{}
                    override val onOpenNativeTerminal: () -> Unit = onOpenNativeTerminal@{}
                    override val onCloseColumn: () -> Unit = onClose
                    override val onSortChange: (SortType) -> Unit = onSortChange@{ requestedType ->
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
                }
                    override val onCollapsedGroupTitlesChange: (Set<String>) -> Unit = onCollapsedGroupTitlesChange@{ collapsedGroupTitles = it }
                    override val onScrollHorizontally: (Float) -> Unit = onScrollHorizontally@{}
                }
            )
        }
    }
}
