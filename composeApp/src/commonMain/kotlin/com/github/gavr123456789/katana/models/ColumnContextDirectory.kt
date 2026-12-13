package com.github.gavr123456789.katana.models

import com.github.gavr123456789.katana.utils.getParentPath

/** directory path that a column represents for file operations */
fun columnContextDirectoryPath(
    column: ColumnType?,
    structuredFallback: String? = null,
    treatStructuredAsPreview: Boolean = true
): String? = when (column) {
    is ColumnType.Directory -> column.data.path
    is ColumnType.ImagePreview -> getParentPath(column.path)
    is ColumnType.AudioPreview -> getParentPath(column.path)
    is ColumnType.VideoPreview -> getParentPath(column.path)
    is ColumnType.TextEditor -> getParentPath(column.path)
    is ColumnType.NotesPreview -> getParentPath(column.path)
    is ColumnType.EpubPreview -> getParentPath(column.path)
    is ColumnType.PdfPreview -> getParentPath(column.path)
    is ColumnType.SqlitePreview -> getParentPath(column.path)
    is ColumnType.StructuredPreview -> if (treatStructuredAsPreview) {
        structuredPreviewSourcePath(column.path)?.let { getParentPath(it) } ?: structuredFallback
    } else {
        null
    }
    is ColumnType.Terminal -> column.path
    null -> null
}
