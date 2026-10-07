package com.github.gavr123456789.katana.models

/** Result of rebuilding navigation trees while tracking each surviving column's new flat index. */
data class NavigationTreeColumnMapping(
    val trees: List<NavigationTreeState>,
    val oldToNewColumnIndices: List<Int>
)

/**
 * Transforms columns independently within their owning trees and drops trees with no surviving columns.
 * The returned index map uses -1 for removed columns and follows the new flattened tree order.
 */
fun mapNavigationTreeColumns(
    state: FinderState,
    transform: (
        tree: NavigationTreeState,
        localColumnIndex: Int,
        oldGlobalColumnIndex: Int,
        column: ColumnType,
        selectedIndex: Int
    ) -> Pair<ColumnType, Int>?
): NavigationTreeColumnMapping {
    val nextTrees = mutableListOf<NavigationTreeState>()
    val oldToNewColumnIndices = MutableList(state.columns.size) { -1 }
    var oldTreeStartIndex = 0
    var nextGlobalColumnIndex = 0

    state.navigationTrees.forEach { tree ->
        val nextColumns = mutableListOf<ColumnType>()
        val nextIndices = mutableListOf<Int>()
        tree.columns.forEachIndexed { localIndex, column ->
            val oldGlobalIndex = oldTreeStartIndex + localIndex
            val mappedColumn = transform(
                tree,
                localIndex,
                oldGlobalIndex,
                column,
                tree.selectedIndices.getOrElse(localIndex) { -1 }
            ) ?: return@forEachIndexed

            oldToNewColumnIndices[oldGlobalIndex] = nextGlobalColumnIndex++
            nextColumns += mappedColumn.first
            nextIndices += mappedColumn.second
        }

        if (nextColumns.isNotEmpty()) {
            nextTrees += tree.copy(columns = nextColumns, selectedIndices = nextIndices)
        }
        oldTreeStartIndex += tree.columns.size
    }

    return NavigationTreeColumnMapping(nextTrees, oldToNewColumnIndices)
}
