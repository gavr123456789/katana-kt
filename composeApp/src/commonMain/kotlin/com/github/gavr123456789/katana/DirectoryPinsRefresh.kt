package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.sortDirectoryItems
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.utils.reselectedItemIndex

// re applies the saved sort and pins to every open directory after a pin toggle
fun applyDirectoryPinsToState(
    state: FinderState,
    pinnedItems: Map<String, List<String>>
): FinderState {
    var changed = false
    val nextTrees = state.navigationTrees.map { tree ->
        val nextColumns = tree.columns.map { column ->
            if (column is ColumnType.Directory) {
                val nextData = repinnedColumnData(column.data, pinnedItems)
                if (nextData == column.data) column else {
                    changed = true
                    column.copy(data = nextData)
                }
            } else {
                column
            }
        }
        val nextIndices = tree.selectedIndices.mapIndexed { index, selectedIndex ->
            val oldColumn = tree.columns.getOrNull(index)
            val newColumn = nextColumns.getOrNull(index)
            if (oldColumn is ColumnType.Directory && newColumn is ColumnType.Directory) {
                reselectedItemIndex(oldColumn.data.items, selectedIndex, newColumn.data.items)
            } else {
                selectedIndex
            }
        }
        val nextGraphNodes = tree.graph.nodes.map { node ->
            val nextData = repinnedColumnData(node.columnData, pinnedItems)
            if (nextData == node.columnData) {
                node
            } else {
                changed = true
                node.copy(
                    columnData = nextData,
                    selectedIndex = reselectedItemIndex(node.columnData.items, node.selectedIndex, nextData.items)
                )
            }
        }
        tree.copy(
            columns = nextColumns,
            selectedIndices = nextIndices,
            graph = tree.graph.copy(nodes = nextGraphNodes)
        )
    }
    if (!changed) return state
    return state.copyWithNavigationTrees(nextTrees)
}

private fun repinnedColumnData(
    data: ColumnData,
    pinnedItems: Map<String, List<String>>
): ColumnData {
    val items = sortDirectoryItems(
        data.items,
        data.sortType,
        data.sortOrder,
        pinnedItems[data.path].orEmpty()
    )
    return if (items == data.items) data else data.copy(items = items)
}

