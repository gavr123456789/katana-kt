package com.github.gavr123456789.katana.models

data class NavigationColumnIdentity(
    val treeId: Long,
    val columnKey: String
)

data class NavigationTreeColumnLocation(
    val treeIndex: Int,
    val columnIndex: Int
)

fun columnStableKey(column: ColumnType): String = when (column) {
    is ColumnType.Directory -> "dir_${column.data.path}"
    is ColumnType.ImagePreview -> "img_${column.path}"
    is ColumnType.AudioPreview -> "audio_${column.path}"
    is ColumnType.VideoPreview -> "video_${column.path}"
    is ColumnType.TextEditor -> "txt_${column.path}"
    is ColumnType.NotesPreview -> "notes_${column.path}"
    is ColumnType.PdfPreview -> "pdf_${column.path}"
    is ColumnType.EpubPreview -> "epub_${column.path}"
    is ColumnType.SqlitePreview -> "sqlite_${column.path}"
    is ColumnType.StructuredPreview -> "structured_${column.format}_${column.path}"
    is ColumnType.Terminal -> "term_${column.path}"
}

fun navigationColumnIdentityForColumn(state: FinderState, columnIndex: Int): NavigationColumnIdentity? {
    val column = state.columns.getOrNull(columnIndex) ?: return null
    val treeId = state.navigationTreeIdForColumn(columnIndex) ?: return null
    return NavigationColumnIdentity(treeId, columnStableKey(column))
}

fun navigationColumnIndex(state: FinderState, identity: NavigationColumnIdentity?): Int? {
    val location = navigationTreeColumnLocation(state, identity) ?: return null
    return state.navigationTreeRootColumnIndex(location.treeIndex)?.plus(location.columnIndex)
}

/** Resolves a stable tree/column identity without adapting it to the flattened UI list. */
fun navigationTreeColumnLocation(
    state: FinderState,
    identity: NavigationColumnIdentity?
): NavigationTreeColumnLocation? {
    identity ?: return null
    val treeIndex = state.navigationTrees.indexOfFirst { it.id == identity.treeId }
    if (treeIndex < 0) return null
    val columnIndex = state.navigationTrees[treeIndex].columns
        .indexOfFirst { columnStableKey(it) == identity.columnKey }
    if (columnIndex < 0) return null
    return NavigationTreeColumnLocation(treeIndex, columnIndex)
}

fun navigationColumnIdentityForKey(
    state: FinderState,
    treeId: Long,
    columnKey: String
): NavigationColumnIdentity? {
    val tree = state.navigationTrees.firstOrNull { it.id == treeId } ?: return null
    if (tree.columns.none { columnStableKey(it) == columnKey }) return null
    return NavigationColumnIdentity(treeId, columnKey)
}

/** Re-keys one stable column reference through a state transition's old-to-new index map. */
fun remapNavigationColumnIdentity(
    oldState: FinderState,
    newState: FinderState,
    identity: NavigationColumnIdentity?,
    oldToNewColumnIndices: List<Int>
): NavigationColumnIdentity? {
    val oldIndex = navigationColumnIndex(oldState, identity) ?: return null
    val newIndex = oldToNewColumnIndices.getOrNull(oldIndex)?.takeIf { it >= 0 } ?: return null
    return navigationColumnIdentityForColumn(newState, newIndex)
}
