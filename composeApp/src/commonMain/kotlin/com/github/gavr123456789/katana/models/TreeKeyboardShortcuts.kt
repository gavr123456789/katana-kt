package com.github.gavr123456789.katana.models

import androidx.compose.ui.input.key.Key

/** Returns a zero-based tree ordinal for the Godot-compatible number-row shortcuts 1–9. */
fun navigationTreeIndexForKey(key: Key): Int? = when (key) {
    Key.One -> 0
    Key.Two -> 1
    Key.Three -> 2
    Key.Four -> 3
    Key.Five -> 4
    Key.Six -> 5
    Key.Seven -> 6
    Key.Eight -> 7
    Key.Nine -> 8
    else -> null
}

/** Resolves the nth existing directory tree root in the current pinned-column layout. */
fun navigationTreeRootColumnIndex(columns: List<ColumnType>, treeIndex: Int): Int? {
    if (treeIndex < 0) return null
    val rootIndices = columns.indices.filter { index ->
        (index == 0 || columns[index].isPinned) && columns[index] is ColumnType.Directory
    }
    return rootIndices.getOrNull(treeIndex)
}

/** Finds a directory column with [path] inside the indexed pinned-root group. */
fun navigationTreeDirectoryColumnIndex(
    columns: List<ColumnType>,
    treeIndex: Int,
    path: String
): Int? {
    val rootIndices = columns.indices.filter { index -> index == 0 || columns[index].isPinned }
    val start = rootIndices.getOrNull(treeIndex) ?: return null
    val end = rootIndices.getOrNull(treeIndex + 1) ?: columns.size
    return (start until end).firstOrNull { index ->
        (columns[index] as? ColumnType.Directory)?.data?.path == path
    }
}

/** Returns the tree ordinal containing [columnIndex], or null when the index is invalid. */
fun navigationTreeIndexForColumn(columns: List<ColumnType>, columnIndex: Int): Int? {
    if (columnIndex !in columns.indices) return null
    return columns.indices.take(columnIndex + 1)
        .count { index -> index == 0 || columns[index].isPinned } - 1
}
