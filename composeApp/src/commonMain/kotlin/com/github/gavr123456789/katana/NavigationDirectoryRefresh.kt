package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.sortDirectoryItems
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.utils.reselectedItemIndex

/** Refreshes only matching directory columns and keeps each tree's selected row by path. */
fun refreshNavigationTreeDirectories(
    state: FinderState,
    changedPaths: Set<String>,
    pinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): FinderState {
    val normalizedPaths = changedPaths.mapTo(mutableSetOf(), ::normalizeDirectoryListingPath)
    if (normalizedPaths.isEmpty()) return state

    val nextTrees = state.navigationTrees.map { tree ->
        val nextColumns = tree.columns.toMutableList()
        val nextSelectedIndices = tree.selectedIndices.toMutableList()
        tree.columns.forEachIndexed { index, column ->
            if (column is ColumnType.Directory &&
                normalizeDirectoryListingPath(column.data.path) in normalizedPaths
            ) {
                val items = sortDirectoryItems(
                    listDirectory(column.data.path),
                    column.data.sortType,
                    column.data.sortOrder,
                    pinnedItems[column.data.path].orEmpty()
                )
                nextColumns[index] = ColumnType.Directory(column.data.copy(items = items))
                nextSelectedIndices[index] = reselectedItemIndex(
                    column.data.items,
                    tree.selectedIndices.getOrElse(index) { -1 },
                    items
                )
            }
        }
        val nextGraphNodes = tree.graph.nodes.map { node ->
            if (normalizeDirectoryListingPath(node.path) !in normalizedPaths) {
                node
            } else {
                val items = sortDirectoryItems(
                    listDirectory(node.path),
                    node.columnData.sortType,
                    node.columnData.sortOrder,
                    pinnedItems[node.path].orEmpty()
                )
                node.copy(
                    columnData = node.columnData.copy(items = items),
                    selectedIndex = reselectedItemIndex(node.columnData.items, node.selectedIndex, items)
                )
            }
        }
        tree.copy(
            columns = nextColumns,
            selectedIndices = nextSelectedIndices,
            graph = tree.graph.copy(nodes = nextGraphNodes)
        )
    }
    return state.copyWithNavigationTrees(nextTrees)
}
