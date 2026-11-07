package com.github.gavr123456789.katana.utils

import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.columnContextDirectoryPath
import com.github.gavr123456789.katana.utils.getParentPath

/** Resolves the directory context from keyboard focus, falling back when that column is gone. */
fun activeDirectoryPath(columns: List<ColumnType>, focusedDirectoryPath: String?): String? {
    if (focusedDirectoryPath != null && columns.any { column ->
            column is ColumnType.Directory && column.data.path == focusedDirectoryPath
        }
    ) return focusedDirectoryPath

    return columnContextDirectoryPath(
        columns.lastOrNull(),
        treatStructuredAsPreview = false
    )
}

fun lastDirectoryPath(columns: List<ColumnType>, fallbackPath: String): String {
    val last = columns.lastOrNull { it is ColumnType.Directory } as? ColumnType.Directory
    val first = columns.firstOrNull() as? ColumnType.Directory
    return last?.data?.path ?: first?.data?.path ?: fallbackPath
}

fun focusedDirectoryColumnIndex(
    state: FinderState,
    focusedDirectoryPath: String?,
    focusedTreeId: Long?
): Int {
    val activePath = activeDirectoryPath(state.columns, focusedDirectoryPath)
    val treeIndex = focusedTreeId?.let { id ->
        state.navigationTrees.indexOfFirst { tree -> tree.id == id }.takeIf { it >= 0 }
    }
    return treeIndex
        ?.let { index -> activePath?.let { path -> state.navigationTreeDirectoryColumnIndex(index, path) } }
        ?: state.columns.indexOfFirst { column ->
            column is ColumnType.Directory && column.data.path == activePath
        }.takeIf { it >= 0 }
        ?: state.columns.indexOfLast { it is ColumnType.Directory }
}
