package com.github.gavr123456789.katana

import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.data.SavedColumn
import com.github.gavr123456789.katana.data.SavedColumnType
import com.github.gavr123456789.katana.models.NavigationColumnIdentity

internal const val MIN_COLUMN_WIDTH_DP = 160f
internal const val MAX_COLUMN_WIDTH_DP = 720f
internal val columnResizeHandleWidth = 12.dp
internal val columnCornerRadius = 8.dp

internal fun normalizedColumnWidth(widthDp: Float?): Float? =
    widthDp?.takeIf { it.isFinite() }?.coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)

internal fun savedColumnWidthKey(column: SavedColumn): String? {
    val treeId = column.treeId ?: return null
    val stableKey = when (column.type) {
        SavedColumnType.DIRECTORY -> "dir_${column.path}"
        SavedColumnType.IMAGE -> "img_${column.path}"
        SavedColumnType.AUDIO -> "audio_${column.path}"
        SavedColumnType.VIDEO -> "video_${column.path}"
        SavedColumnType.TEXT -> "txt_${column.path}"
        SavedColumnType.PDF -> "pdf_${column.path}"
        SavedColumnType.EPUB -> "epub_${column.path}"
        SavedColumnType.SQLITE -> "sqlite_${column.path}"
        SavedColumnType.JSON -> "json_${column.path}"
        SavedColumnType.STRUCTURED -> "structured_${column.structuredFormat}_${column.path}"
        SavedColumnType.NOTES -> "notes_${column.path}"
        SavedColumnType.TERMINAL -> "term_${column.path}"
    }
    return navigationColumnWidthKey(treeId, stableKey)
}

internal fun navigationColumnWidthKey(treeId: Long, columnKey: String): String =
    "$treeId::$columnKey"

internal fun navigationColumnWidthKey(identity: NavigationColumnIdentity): String =
    navigationColumnWidthKey(identity.treeId, identity.columnKey)
