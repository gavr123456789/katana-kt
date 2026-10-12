package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationTreeState
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.getParentPath
import com.github.gavr123456789.katana.utils.isAudioFile
import com.github.gavr123456789.katana.utils.isVideoFile
import com.github.gavr123456789.katana.utils.isImageFile
import com.github.gavr123456789.katana.utils.isPdfFile
import com.github.gavr123456789.katana.utils.isTextFile
import com.github.gavr123456789.katana.utils.sortItems

/** Rebuilds only trees whose open directories were affected by a non-remapping file operation. */
fun rebuildAffectedNavigationTrees(
    state: FinderState,
    affectedDirectories: Set<String>,
    directorySortPreferences: Map<String, DirectorySortPreference>,
    isDirectory: (String) -> Boolean,
    listDirectory: (String) -> List<FileSystemItem>
): List<NavigationTreeState> {
    val normalizedAffectedDirectories = affectedDirectories
        .mapTo(mutableSetOf(), ::normalizeDirectoryListingPath)

    return state.navigationTrees.mapNotNull { tree ->
        val rootColumn = tree.columns.firstOrNull() ?: return@mapNotNull null
        val treeAffected = tree.columns.any { column ->
            val columnPath = normalizeDirectoryListingPath(column.path)
            val parentPath = normalizeDirectoryListingPath(getParentPath(column.path))
            columnPath in normalizedAffectedDirectories || parentPath in normalizedAffectedDirectories
        }
        if (!treeAffected) return@mapNotNull tree

        when (rootColumn) {
            is ColumnType.Directory -> {
                if (!isDirectory(rootColumn.path)) return@mapNotNull null

                val rootItems = sortItems(
                    listDirectory(rootColumn.data.path),
                    rootColumn.data.sortType,
                    rootColumn.data.sortOrder
                )
                val oldRootSelectedPath = rootColumn.data.items
                    .getOrNull(tree.selectedIndices.getOrElse(0) { -1 })
                    ?.path
                val newColumns = mutableListOf<ColumnType>(
                    rootColumn.copy(data = rootColumn.data.copy(items = rootItems))
                )
                val newIndices = mutableListOf(
                    oldRootSelectedPath?.let { path -> rootItems.indexOfFirst { it.path == path } } ?: -1
                )

                var currentColumnIndex = 0
                while (currentColumnIndex < newColumns.size) {
                    val currentColumn = newColumns[currentColumnIndex] as? ColumnType.Directory ?: break
                    val nextColumnIndex = currentColumnIndex + 1
                    val oldNextColumn = tree.columns.getOrNull(nextColumnIndex)

                    if (oldNextColumn is ColumnType.Terminal && oldNextColumn.path == currentColumn.path) {
                        newColumns += oldNextColumn
                        newIndices += -1
                        break
                    }

                    val selectedItem = currentColumn.data.items
                        .getOrNull(newIndices.getOrElse(currentColumnIndex) { -1 })
                        ?: break
                    val oldNextDirectory = (oldNextColumn as? ColumnType.Directory)
                        ?.takeIf { it.path == selectedItem.path }
                    val nextColumn = when {
                        selectedItem.isDirectory -> {
                            val items = listDirectory(selectedItem.path)
                            val savedSort = directorySortPreferences[selectedItem.path]
                            val sortType = oldNextDirectory?.data?.sortType ?: savedSort?.sortType ?: SortType.NAME
                            val sortOrder = oldNextDirectory?.data?.sortOrder
                                ?: savedSort?.sortOrder
                                ?: SortOrder.ASCENDING
                            ColumnType.Directory(
                                ColumnData(
                                    path = selectedItem.path,
                                    items = sortItems(items, sortType, sortOrder),
                                    sortType = sortType,
                                    sortOrder = sortOrder
                                )
                            )
                        }
                        isImageFile(selectedItem) -> ColumnType.ImagePreview(selectedItem.path, selectedItem.name)
                        isAudioFile(selectedItem) -> ColumnType.AudioPreview(selectedItem.path, selectedItem.name)
                        isVideoFile(selectedItem) -> ColumnType.VideoPreview(selectedItem.path, selectedItem.name)
                        isPdfFile(selectedItem) -> ColumnType.PdfPreview(selectedItem.path, selectedItem.name)
                        isTextFile(selectedItem) -> ColumnType.TextEditor(selectedItem.path, selectedItem.name)
                        else -> null
                    } ?: break

                    newColumns += nextColumn
                    if (nextColumn is ColumnType.Directory) {
                        val oldSelectedPath = oldNextDirectory?.data?.items
                            ?.getOrNull(tree.selectedIndices.getOrElse(nextColumnIndex) { -1 })
                            ?.path
                        newIndices += oldSelectedPath?.let { path ->
                            nextColumn.data.items.indexOfFirst { it.path == path }
                        } ?: -1
                    } else {
                        newIndices += -1
                    }
                    currentColumnIndex++
                }

                tree.copy(columns = newColumns, selectedIndices = newIndices)
            }
            is ColumnType.Terminal -> tree.takeIf { isDirectory(rootColumn.path) }
            else -> {
                val exists = listDirectory(getParentPath(rootColumn.path))
                    .any { it.path == rootColumn.path }
                tree.takeIf { exists }
            }
        }
    }
}
