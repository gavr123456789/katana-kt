package com.github.gavr123456789.katana.utils

import com.github.gavr123456789.katana.models.ColumnType

/** Resolves the directory context from keyboard focus, falling back when that column is gone. */
fun activeDirectoryPath(columns: List<ColumnType>, focusedDirectoryPath: String?): String? {
    if (focusedDirectoryPath != null && columns.any { column ->
            column is ColumnType.Directory && column.data.path == focusedDirectoryPath
        }
    ) return focusedDirectoryPath

    return when (val lastColumn = columns.lastOrNull()) {
        is ColumnType.Directory -> lastColumn.data.path
        is ColumnType.ImagePreview -> getParentPath(lastColumn.path)
        is ColumnType.AudioPreview -> getParentPath(lastColumn.path)
        is ColumnType.VideoPreview -> getParentPath(lastColumn.path)
        is ColumnType.TextEditor -> getParentPath(lastColumn.path)
        is ColumnType.EpubPreview -> getParentPath(lastColumn.path)
        is ColumnType.PdfPreview -> getParentPath(lastColumn.path)
        is ColumnType.SqlitePreview -> getParentPath(lastColumn.path)
        is ColumnType.StructuredPreview -> null
        is ColumnType.Terminal -> lastColumn.path
        null -> null
    }
}
