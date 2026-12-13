package com.github.gavr123456789.katana.models

/** Tracks whether preview expansion temporarily collapsed a previously visible favorites panel. */
data class PreviewFavoritesCollapseState(
    val favoritesCollapsed: Boolean,
    val collapsedByPreviewExpansion: Boolean
)

private fun ColumnType.isExpandablePreview(): Boolean =
    this is ColumnType.ImagePreview || this is ColumnType.AudioPreview || this is ColumnType.VideoPreview ||
        this is ColumnType.TextEditor || this is ColumnType.PdfPreview || this is ColumnType.EpubPreview ||
        this is ColumnType.SqlitePreview || this is ColumnType.StructuredPreview ||
        this is ColumnType.NotesPreview

fun expandedPreviewIdentityForColumn(state: FinderState, columnIndex: Int): NavigationColumnIdentity? {
    if (state.columns.getOrNull(columnIndex)?.isExpandablePreview() != true) return null
    return navigationColumnIdentityForColumn(state, columnIndex)
}

fun expandedPreviewColumnIndex(state: FinderState, identity: NavigationColumnIdentity?): Int? =
    navigationColumnIndex(state, identity)?.takeIf { index ->
        state.columns.getOrNull(index)?.isExpandablePreview() == true
    }

/** Collapse favorites only when the preview itself caused the change. */
fun collapseFavoritesForPreviewExpansion(
    favoritesCollapsed: Boolean,
    collapsedByPreviewExpansion: Boolean
): PreviewFavoritesCollapseState = if (favoritesCollapsed) {
    PreviewFavoritesCollapseState(
        favoritesCollapsed = true,
        collapsedByPreviewExpansion = collapsedByPreviewExpansion
    )
} else {
    PreviewFavoritesCollapseState(
        favoritesCollapsed = true,
        collapsedByPreviewExpansion = true
    )
}

/** Restore the panel only when expansion collapsed it; retain the current manual setting otherwise. */
fun restoreFavoritesAfterPreviewCollapse(
    favoritesCollapsed: Boolean,
    collapsedByPreviewExpansion: Boolean
): PreviewFavoritesCollapseState = if (collapsedByPreviewExpansion) {
    PreviewFavoritesCollapseState(
        favoritesCollapsed = false,
        collapsedByPreviewExpansion = false
    )
} else {
    PreviewFavoritesCollapseState(
        favoritesCollapsed = favoritesCollapsed,
        collapsedByPreviewExpansion = false
    )
}

/** Finds a saved expanded preview by path, ignoring directories and terminals. */
fun expandedPreviewColumnIndex(columns: List<ColumnType>, path: String?): Int? {
    if (path.isNullOrBlank()) return null
    return columns.indices.firstOrNull { index ->
        val column = columns[index]
        column.path == path && (
            column is ColumnType.ImagePreview ||
                column is ColumnType.AudioPreview ||
                column is ColumnType.VideoPreview ||
                column is ColumnType.TextEditor ||
                column is ColumnType.PdfPreview || column is ColumnType.EpubPreview ||
                column is ColumnType.SqlitePreview ||
                column is ColumnType.StructuredPreview ||
                column is ColumnType.NotesPreview
            )
    }
}

/** Restores an expanded preview within its saved tree, falling back to path for older sessions. */
fun expandedPreviewColumnIndex(state: FinderState, path: String?, treeId: Long?): Int? {
    if (path.isNullOrBlank()) return null
    val treeIndex = treeId?.let { id -> state.navigationTrees.indexOfFirst { it.id == id } }
        ?.takeIf { it >= 0 }
    if (treeIndex != null) {
        val tree = state.navigationTrees[treeIndex]
        val localColumnIndex = tree.columns.indices.firstOrNull { index ->
            val column = tree.columns[index]
            column.path == path && (
                column is ColumnType.ImagePreview ||
                    column is ColumnType.AudioPreview ||
                column is ColumnType.VideoPreview ||
                    column is ColumnType.TextEditor ||
                    column is ColumnType.PdfPreview || column is ColumnType.EpubPreview ||
                    column is ColumnType.SqlitePreview ||
                column is ColumnType.StructuredPreview ||
                column is ColumnType.NotesPreview
                )
        } ?: return null
        return state.navigationTreeRootColumnIndex(treeIndex)?.plus(localColumnIndex)
    }
    return expandedPreviewColumnIndex(state.columns, path)
}


/** Matches Godot's expanded-preview rule: available width minus 32 dp, with a 320 dp minimum. */
fun expandedPreviewWidthDp(availableWidthDp: Float): Float =
    maxOf(320f, availableWidthDp - 32f)
