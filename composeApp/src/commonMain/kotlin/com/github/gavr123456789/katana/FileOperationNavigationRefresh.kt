package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.withPinnedItemsFirst
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.isStructuredTreeFile
import com.github.gavr123456789.katana.models.structuredTreeLocation
import com.github.gavr123456789.katana.models.structuredTreePath
import com.github.gavr123456789.katana.models.structuredPreviewColumnForFile
import com.github.gavr123456789.katana.models.structuredPreviewSourcePath
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.isNotesFolder
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationTreeState
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.getParentPath
import com.github.gavr123456789.katana.utils.isAudioFile
import com.github.gavr123456789.katana.utils.isVideoFile
import com.github.gavr123456789.katana.utils.isImageFile
import com.github.gavr123456789.katana.utils.isEpubFile
import com.github.gavr123456789.katana.utils.isPdfFile
import com.github.gavr123456789.katana.utils.isSqliteFile
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.isTextFile
import com.github.gavr123456789.katana.utils.sortItems

/** Rebuilds only trees whose open directories were affected by a non-remapping file operation. */
fun rebuildAffectedNavigationTrees(
    state: FinderState,
    affectedDirectories: Set<String>,
    directorySortPreferences: Map<String, DirectorySortPreference>,
    directoryPinnedItems: Map<String, List<String>>,
    isDirectory: (String) -> Boolean,
    listDirectory: (String) -> List<FileSystemItem>
): List<NavigationTreeState> {
    val normalizedAffectedDirectories = affectedDirectories
        .mapTo(mutableSetOf(), ::normalizeDirectoryListingPath)

    return state.navigationTrees.mapNotNull { tree ->
        val rootColumn = tree.columns.firstOrNull() ?: return@mapNotNull null
        val treeAffected = tree.columns.any { column ->
            val structuredSource = (column as? ColumnType.StructuredPreview)
                ?.let { structuredPreviewSourcePath(it.path) }
            val columnPath = normalizeDirectoryListingPath(column.path)
            val parentPath = normalizeDirectoryListingPath(
                structuredSource?.let(::getParentPath) ?: getParentPath(column.path)
            )
            columnPath in normalizedAffectedDirectories ||
                parentPath in normalizedAffectedDirectories ||
                structuredSource?.let(::normalizeDirectoryListingPath) in normalizedAffectedDirectories
        }
        if (!treeAffected) return@mapNotNull tree

        when (rootColumn) {
            is ColumnType.StructuredPreview -> {
                val sourcePath = structuredPreviewSourcePath(rootColumn.path)
                val sourceExists = sourcePath != null &&
                    listDirectory(normalizeDirectoryListingPath(getParentPath(sourcePath)))
                        .any { it.path == sourcePath }
                tree.takeIf { sourceExists }
            }
            is ColumnType.Directory -> {
                if (!isDirectory(rootColumn.path)) return@mapNotNull null

                val rootItems = withPinnedItemsFirst(
                    sortItems(
                        listDirectory(rootColumn.data.path),
                        rootColumn.data.sortType,
                        rootColumn.data.sortOrder
                    ),
                    directoryPinnedItems[rootColumn.data.path].orEmpty()
                )
                val oldRootSelectedPath = rootColumn.data.items
                    .getOrNull(tree.selectedIndices.getOrElse(0) { -1 })
                    ?.path
                val newColumns = mutableListOf<ColumnType>(
                    rootColumn.copy(data = rootColumn.data.copy(items = rootItems))
                )
                val newIndices = mutableListOf(
                    oldRootSelectedPath?.let { path -> rootItems.indexOfFirst { it.path == path } } ?: -1
                )

                var currentColumnIndex = 0
                while (currentColumnIndex < newColumns.size) {
                    val currentColumn = newColumns[currentColumnIndex] as? ColumnType.Directory ?: break
                    val nextColumnIndex = currentColumnIndex + 1
                    val oldNextColumn = tree.columns.getOrNull(nextColumnIndex)

                    if (oldNextColumn is ColumnType.Terminal && oldNextColumn.path == currentColumn.path) {
                        newColumns += oldNextColumn
                        newIndices += -1
                        break
                    }

                    val selectedItem = currentColumn.data.items
                        .getOrNull(newIndices.getOrElse(currentColumnIndex) { -1 })
                        ?: break
                    val oldNextDirectory = (oldNextColumn as? ColumnType.Directory)
                        ?.takeIf { it.path == selectedItem.path }
                    val nextColumn = when {
                        selectedItem.isDirectory -> {
                            val items = listDirectory(selectedItem.path)
                            if (isNotesFolder(items)) {
                                ColumnType.NotesPreview(selectedItem.path, selectedItem.name)
                            } else {
                                val savedSort = directorySortPreferences[selectedItem.path]
                                val sortType = oldNextDirectory?.data?.sortType ?: savedSort?.sortType ?: SortType.NAME
                                val sortOrder = oldNextDirectory?.data?.sortOrder
                                    ?: savedSort?.sortOrder
                                    ?: SortOrder.ASCENDING
                                ColumnType.Directory(
                                    ColumnData(
                                        path = selectedItem.path,
                                        items = withPinnedItemsFirst(
                                            sortItems(items, sortType, sortOrder),
                                            directoryPinnedItems[selectedItem.path].orEmpty()
                                        ),
                                        sortType = sortType,
                                        sortOrder = sortOrder
                                    )
                                )
                            }
                        }
                        isImageFile(selectedItem) -> ColumnType.ImagePreview(selectedItem.path, selectedItem.name)
                        isAudioFile(selectedItem) -> ColumnType.AudioPreview(selectedItem.path, selectedItem.name)
                        isVideoFile(selectedItem) -> ColumnType.VideoPreview(selectedItem.path, selectedItem.name)
                        isPdfFile(selectedItem) -> ColumnType.PdfPreview(selectedItem.path, selectedItem.name)
                        isEpubFile(selectedItem) -> ColumnType.EpubPreview(selectedItem.path, selectedItem.name)
                        isSqliteFile(selectedItem) -> ColumnType.SqlitePreview(selectedItem.path, selectedItem.name)
                        isStructuredTreeFile(selectedItem.path) ->
                            requireNotNull(structuredPreviewColumnForFile(selectedItem.path, selectedItem.name))
                        FileTypeRegistry.isReaderDocument(selectedItem.path) -> ColumnType.EpubPreview(selectedItem.path, selectedItem.name)
                        isTextFile(selectedItem) -> ColumnType.TextEditor(selectedItem.path, selectedItem.name)
                        else -> null
                    } ?: break

                    newColumns += nextColumn
                    if (nextColumn is ColumnType.Directory) {
                        val oldSelectedPath = oldNextDirectory?.data?.items
                            ?.getOrNull(tree.selectedIndices.getOrElse(nextColumnIndex) { -1 })
                            ?.path
                        newIndices += oldSelectedPath?.let { path ->
                            nextColumn.data.items.indexOfFirst { it.path == path }
                        } ?: -1
                    } else {
                        newIndices += -1
                    }
                    currentColumnIndex++
                }

                tree.copy(columns = newColumns, selectedIndices = newIndices)
            }
            is ColumnType.Terminal -> tree.takeIf { isDirectory(rootColumn.path) }
            else -> {
                val exists = listDirectory(getParentPath(rootColumn.path))
                    .any { it.path == rootColumn.path }
                tree.takeIf { exists }
            }
        }
    }
}

/** Maps one open column after move/rename/restore operations. */
internal fun mapColumnAfterPathChanges(
    column: ColumnType,
    oldSelectedIndex: Int,
    mappings: Map<String, String>,
    pinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): Pair<ColumnType, Int>? {
    val mappedPath = remapFilePath(column.path, mappings)
    return when (column) {
        is ColumnType.Directory -> {
            if (!column.path.contains('\\') && mappedPath.isBlank()) {
                return null
            }
            val items = withPinnedItemsFirst(
                sortItems(
                    listDirectory(mappedPath),
                    column.data.sortType,
                    column.data.sortOrder
                ),
                pinnedItems[mappedPath].orEmpty()
            )
            val oldSelectedPath = column.data.items
                .getOrNull(oldSelectedIndex)
                ?.path
                ?.let { remapFilePath(it, mappings) }
            val selectedIndex = oldSelectedPath?.let { selectedPath ->
                items.indexOfFirst { it.path == selectedPath }
            } ?: -1
            ColumnType.Directory(column.data.copy(path = mappedPath, items = items)) to selectedIndex
        }
        is ColumnType.StructuredPreview -> {
            val location = structuredTreeLocation(column.path)
            if (location == null) {
                null
            } else {
                val mappedSource = remapFilePath(location.sourcePath, mappings)
                val exists = listDirectory(getParentPath(mappedSource))
                    .any { it.path == mappedSource }
                if (exists) {
                    column.copy(path = structuredTreePath(column.format, mappedSource, location.pointer)) to -1
                } else {
                    null
                }
            }
        }
        is ColumnType.ImagePreview,
        is ColumnType.AudioPreview,
        is ColumnType.VideoPreview,
        is ColumnType.TextEditor,
        is ColumnType.SqlitePreview,
        is ColumnType.PdfPreview,
        is ColumnType.EpubPreview,
        is ColumnType.NotesPreview -> {
            val exists = listDirectory(getParentPath(mappedPath)).any { it.path == mappedPath }
            if (!exists) {
                null
            } else {
                val fileName = getFileName(mappedPath)
                val previewColumn = when (column) {
                    is ColumnType.ImagePreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.AudioPreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.VideoPreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.TextEditor -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.PdfPreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.EpubPreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.SqlitePreview -> column.copy(path = mappedPath, fileName = fileName)
                    is ColumnType.NotesPreview -> column.copy(path = mappedPath, fileName = fileName)
                }
                previewColumn to -1
            }
        }
        is ColumnType.Terminal -> column.copy(path = mappedPath) to -1
    }
}
