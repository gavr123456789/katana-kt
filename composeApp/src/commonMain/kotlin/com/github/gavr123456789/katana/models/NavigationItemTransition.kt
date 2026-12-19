package com.github.gavr123456789.katana.models

import com.github.gavr123456789.katana.data.sortDirectoryItems
import com.github.gavr123456789.katana.isNotesFolder
import com.github.gavr123456789.katana.utils.isAudioFile
import com.github.gavr123456789.katana.utils.isVideoFile
import com.github.gavr123456789.katana.utils.isImageFile
import com.github.gavr123456789.katana.utils.isEpubFile
import com.github.gavr123456789.katana.utils.isPdfFile
import com.github.gavr123456789.katana.utils.isSqliteFile
import com.github.gavr123456789.katana.utils.isTextFile
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.indexOfItemPath

/** State changes caused by opening the current row in a navigation column. */
data class OpenNavigationItemTransition(
    val state: FinderState,
    val item: FileSystemItem,
    val sourceDirectoryPath: String,
    val shouldFocusOpenedDirectory: Boolean,
    val shouldFocusOpenedPreview: Boolean,
    val openedColumnIdentity: NavigationColumnIdentity?
)

/** State change caused by opening a terminal from a directory column. */
data class OpenTerminalNavigationTransition(
    val state: FinderState,
    val terminalIdentity: NavigationColumnIdentity
)

/** Appends the directory's terminal while retaining its selected row and saved history. */
fun openTerminalNavigationTransition(
    state: FinderState,
    sourceIdentity: NavigationColumnIdentity
): OpenTerminalNavigationTransition? {
    val location = navigationTreeColumnLocation(state, sourceIdentity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val directory = tree.columns.getOrNull(location.columnIndex) as? ColumnType.Directory ?: return null
    val terminalData = state.terminalStates[directory.path] ?: TerminalData()
    val outputHistory = terminalData.outputHistory
        .filterNot { it == "Terminal opened at ${directory.path}" }
    val terminal = ColumnType.Terminal(path = directory.path)
    val selectedIndex = tree.selectedIndices.getOrElse(location.columnIndex) { -1 }
    val nextState = replaceNavigationTreeFromColumn(
        state = state,
        identity = sourceIdentity,
        replacementColumns = listOf(directory, terminal),
        replacementSelectedIndices = listOf(selectedIndex, -1),
        terminalStates = if (outputHistory.isEmpty()) {
            state.terminalStates - directory.path
        } else {
            state.terminalStates + (directory.path to TerminalData(outputHistory))
        }
    ) ?: return null
    val terminalIdentity = navigationColumnIdentityForKey(
        nextState,
        sourceIdentity.treeId,
        columnStableKey(terminal)
    ) ?: return null
    return OpenTerminalNavigationTransition(nextState, terminalIdentity)
}

/** Updates terminal history in both the visible column and session-backed navigation state. */
fun updateTerminalNavigationTransition(
    state: FinderState,
    terminalIdentity: NavigationColumnIdentity,
    outputHistory: List<String>
): FinderState? {
    val location = navigationTreeColumnLocation(state, terminalIdentity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val terminal = tree.columns.getOrNull(location.columnIndex) as? ColumnType.Terminal ?: return null
    val replacementColumns = tree.columns.drop(location.columnIndex)
    val terminalStates = state.terminalStates +
        (terminal.path to TerminalData(outputHistory))
    return replaceNavigationTreeFromColumn(
        state = state,
        identity = terminalIdentity,
        replacementColumns = replacementColumns,
        replacementSelectedIndices = tree.selectedIndices.drop(location.columnIndex),
        terminalStates = terminalStates
    )
}

/** Replaces the selected column and its dependent tail with the opened item preview or directory. */
fun openNavigationItemTransition(
    state: FinderState,
    sourceIdentity: NavigationColumnIdentity,
    itemPath: String,
    fromKeyboard: Boolean,
    loadDirectory: (String) -> ColumnData
): OpenNavigationItemTransition? {
    val location = navigationTreeColumnLocation(state, sourceIdentity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val currentColumn = tree.columns.getOrNull(location.columnIndex) as? ColumnType.Directory ?: return null
    val itemIndex = currentColumn.data.items.indexOfFirst { it.path == itemPath }
    if (itemIndex < 0) return null

    val item = currentColumn.data.items[itemIndex]
    val replacementColumns = mutableListOf<ColumnType>(currentColumn)
    val replacementIndices = mutableListOf(itemIndex)
    var openedNotesFolder = false
    when {
        item.isDirectory -> {
            val loadedData = loadDirectory(item.path)
            openedNotesFolder = isNotesFolder(loadedData.items)
            replacementColumns += if (openedNotesFolder) {
                ColumnType.NotesPreview(item.path, item.name)
            } else {
                ColumnType.Directory(loadedData)
            }
            replacementIndices += -1
        }
        isImageFile(item) -> {
            replacementColumns += ColumnType.ImagePreview(item.path, item.name)
            replacementIndices += -1
        }
        isAudioFile(item) -> {
            replacementColumns += ColumnType.AudioPreview(item.path, item.name)
            replacementIndices += -1
        }
        isVideoFile(item) -> {
            replacementColumns += ColumnType.VideoPreview(item.path, item.name)
            replacementIndices += -1
        }
        isEpubFile(item) -> {
            replacementColumns += ColumnType.EpubPreview(item.path, item.name)
            replacementIndices += -1
        }
        isPdfFile(item) -> {
            replacementColumns += ColumnType.PdfPreview(item.path, item.name)
            replacementIndices += -1
        }
        isSqliteFile(item) -> {
            replacementColumns += ColumnType.SqlitePreview(item.path, item.name)
            replacementIndices += -1
        }
        isStructuredTreeFile(item.path) -> {
            replacementColumns += requireNotNull(structuredPreviewColumnForFile(item.path, item.name))
            replacementIndices += -1
        }
        FileTypeRegistry.isReaderDocument(item.path) -> {
            replacementColumns += ColumnType.EpubPreview(item.path, item.name)
            replacementIndices += -1
        }
        isTextFile(item) -> {
            replacementColumns += ColumnType.TextEditor(item.path, item.name)
            replacementIndices += -1
        }
    }

    val nextState = replaceNavigationTreeFromColumn(
        state = state,
        identity = sourceIdentity,
        replacementColumns = replacementColumns,
        replacementSelectedIndices = replacementIndices
    ) ?: return null
    val openedColumnIdentity = replacementColumns.lastOrNull()
        ?.takeIf { replacementColumns.size > 1 }
        ?.let { column ->
            navigationColumnIdentityForKey(nextState, sourceIdentity.treeId, columnStableKey(column))
        }

    return OpenNavigationItemTransition(
        state = nextState,
        item = item,
        sourceDirectoryPath = currentColumn.data.path,
        shouldFocusOpenedDirectory = fromKeyboard && item.isDirectory && !openedNotesFolder,
        shouldFocusOpenedPreview = fromKeyboard &&
            (openedNotesFolder || isImageFile(item) || isAudioFile(item) || isVideoFile(item) || isPdfFile(item) || isEpubFile(item) || isSqliteFile(item) || isStructuredTreeFile(item.path) || FileTypeRegistry.isReaderDocument(item.path)),
        openedColumnIdentity = openedColumnIdentity
    )
}

/** State changes caused by sorting a directory while preserving the selected row and its preview. */
data class SortDirectoryNavigationTransition(
    val state: FinderState,
    val path: String,
    val sortType: SortType,
    val sortOrder: SortOrder
)

/** Re-sorts one directory, retaining the selected item and rebuilding its dependent column. */
fun sortDirectoryNavigationTransition(
    state: FinderState,
    identity: NavigationColumnIdentity,
    sortType: SortType,
    pinnedItems: Map<String, List<String>>,
    loadDirectory: (String) -> ColumnData
): SortDirectoryNavigationTransition? {
    val location = navigationTreeColumnLocation(state, identity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val currentColumn = tree.columns.getOrNull(location.columnIndex) as? ColumnType.Directory ?: return null
    val currentData = currentColumn.data
    val newOrder = if (currentData.sortType == sortType) {
        when (currentData.sortOrder) {
            SortOrder.NONE -> initialDirectorySortOrder(sortType)
            SortOrder.ASCENDING -> SortOrder.DESCENDING
            SortOrder.DESCENDING -> SortOrder.ASCENDING
        }
    } else {
        initialDirectorySortOrder(sortType)
    }

    val oldSelectedIndex = tree.selectedIndices.getOrElse(location.columnIndex) { -1 }
    val selectedItem = currentData.items.getOrNull(oldSelectedIndex)
    val sortedItems = sortDirectoryItems(
        currentData.items,
        sortType,
        newOrder,
        pinnedItems[currentData.path].orEmpty()
    )
    val newSelectedIndex = indexOfItemPath(sortedItems, selectedItem?.path)
    val updatedColumn = currentColumn.copy(
        data = currentData.copy(sortType = sortType, sortOrder = newOrder, items = sortedItems)
    )
    val dependentColumn = selectedItem
        ?.takeIf { newSelectedIndex >= 0 }
        ?.let { item ->
            when {
                item.isDirectory -> {
                    val loadedData = loadDirectory(item.path)
                    if (isNotesFolder(loadedData.items)) {
                        ColumnType.NotesPreview(item.path, item.name)
                    } else {
                        val inheritedData = if (sortType == SortType.SIZE && newOrder != SortOrder.NONE) {
                            loadedData.copy(
                                sortType = sortType,
                                sortOrder = newOrder,
                                items = sortDirectoryItems(
                                    loadedData.items,
                                    sortType,
                                    newOrder,
                                    pinnedItems[loadedData.path].orEmpty()
                                )
                            )
                        } else {
                            loadedData
                        }
                        ColumnType.Directory(inheritedData)
                    }
                }
                isImageFile(item) -> ColumnType.ImagePreview(item.path, item.name)
                isAudioFile(item) -> ColumnType.AudioPreview(item.path, item.name)
                isVideoFile(item) -> ColumnType.VideoPreview(item.path, item.name)
                isPdfFile(item) -> ColumnType.PdfPreview(item.path, item.name)
                isEpubFile(item) -> ColumnType.EpubPreview(item.path, item.name)
                FileTypeRegistry.isReaderDocument(item.path) -> ColumnType.EpubPreview(item.path, item.name)
                isSqliteFile(item) -> ColumnType.SqlitePreview(item.path, item.name)
                isTextFile(item) -> ColumnType.TextEditor(item.path, item.name)
                else -> null
            }
        }
    val replacementColumns = listOfNotNull(updatedColumn, dependentColumn)
    val replacementIndices = if (dependentColumn != null) {
        listOf(newSelectedIndex, -1)
    } else {
        listOf(newSelectedIndex)
    }
    val nextState = replaceNavigationTreeFromColumn(
        state = state,
        identity = identity,
        replacementColumns = replacementColumns,
        replacementSelectedIndices = replacementIndices
    ) ?: return null

    return SortDirectoryNavigationTransition(nextState, currentData.path, sortType, newOrder)
}

/** state changes caused by opening a structured tree node as another navigation column */
data class OpenStructuredNavigationTransition(
    val state: FinderState,
    val item: FileSystemItem,
    val shouldFocusOpenedColumn: Boolean,
    val openedColumnIdentity: NavigationColumnIdentity?
)

/** extends a structured preview tree with one child container and truncates old dependents */
fun openStructuredItemTransition(
    state: FinderState,
    sourceIdentity: NavigationColumnIdentity,
    itemPath: String,
    fromKeyboard: Boolean,
    readText: (String) -> String
): OpenStructuredNavigationTransition? {
    val location = navigationTreeColumnLocation(state, sourceIdentity) ?: return null
    val tree = state.navigationTrees.getOrNull(location.treeIndex) ?: return null
    val currentColumn = tree.columns.getOrNull(location.columnIndex) as? ColumnType.StructuredPreview ?: return null
    val item = loadStructuredTreeColumn(currentColumn.path, readText).items.firstOrNull { it.path == itemPath } ?: return null
    if (!item.isDirectory) return null

    val openedColumn = ColumnType.StructuredPreview(currentColumn.format, item.path, item.name)
    val nextState = replaceNavigationTreeFromColumn(
        state = state,
        identity = sourceIdentity,
        replacementColumns = listOf(currentColumn, openedColumn),
        replacementSelectedIndices = listOf(-1, -1)
    ) ?: return null
    val openedColumnIdentity = navigationColumnIdentityForKey(
        nextState,
        sourceIdentity.treeId,
        columnStableKey(openedColumn)
    )
    return OpenStructuredNavigationTransition(
        state = nextState,
        item = item,
        shouldFocusOpenedColumn = fromKeyboard,
        openedColumnIdentity = openedColumnIdentity
    )
}
