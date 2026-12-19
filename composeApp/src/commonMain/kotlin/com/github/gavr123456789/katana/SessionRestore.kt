package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.AppSettings
import com.github.gavr123456789.katana.isNotesFolder
import com.github.gavr123456789.katana.data.SessionState
import com.github.gavr123456789.katana.data.SavedColumn
import com.github.gavr123456789.katana.data.SavedColumnType
import com.github.gavr123456789.katana.data.SavedNavigationGraph
import com.github.gavr123456789.katana.data.SavedNavigationGraphNode
import com.github.gavr123456789.katana.data.applyDirectoryPinnedItems
import com.github.gavr123456789.katana.data.applyDirectorySortPreference
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.navigationColumnWidthKey
import com.github.gavr123456789.katana.models.TerminalData
import com.github.gavr123456789.katana.models.isStructuredTreeFile
import com.github.gavr123456789.katana.models.loadStructuredTreeColumn
import com.github.gavr123456789.katana.models.NavigationGraphNodeState
import com.github.gavr123456789.katana.models.NavigationGraphState
import com.github.gavr123456789.katana.models.mergeNavigationGraphState
import com.github.gavr123456789.katana.models.navigationGraphKey
import com.github.gavr123456789.katana.models.restoredDirectorySelectedIndex
import com.github.gavr123456789.katana.models.structuredPreviewColumnForFile
import com.github.gavr123456789.katana.models.structuredPreviewTitle
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.isAudioFile
import com.github.gavr123456789.katana.utils.isEpubFile
import com.github.gavr123456789.katana.utils.isImageFile
import com.github.gavr123456789.katana.utils.isPdfFile
import com.github.gavr123456789.katana.utils.isSqliteFile
import com.github.gavr123456789.katana.utils.isTextFile
import com.github.gavr123456789.katana.utils.isVideoFile

internal fun loadColumnWithSavedSort(
    path: String,
    directoryListingCache: DirectoryListingCache,
    preferences: Map<String, DirectorySortPreference>,
    pinnedItems: Map<String, List<String>>
): ColumnData = applyDirectoryPinnedItems(
    applyDirectorySortPreference(
        ColumnData(path = path, items = directoryListingCache.listFiles(path)),
        preferences[path]
    ),
    pinnedItems[path].orEmpty()
)

private fun addPreviewColumn(
    columns: MutableList<ColumnType>,
    selectedPaths: MutableList<String?>,
    treeIds: MutableList<Long?>,
    column: ColumnType
) {
    columns.add(column)
    selectedPaths.add(null)
    treeIds.add(null)
}

private fun structuredPreviewColumn(
    path: String,
    format: String,
    fileSystemProvider: FileSystemProvider,
    isPinned: Boolean
): ColumnType.StructuredPreview? = try {
    loadStructuredTreeColumn(path, fileSystemProvider::readText)
    ColumnType.StructuredPreview(
        format = format,
        path = path,
        fileName = structuredPreviewTitle(path, fileSystemProvider::readText),
        isPinned = isPinned
    )
} catch (_: Throwable) {
    null
}

internal fun restoredFinderState(
    lastSession: SessionState?,
    fileSystemProvider: FileSystemProvider,
    directoryListingCache: DirectoryListingCache,
    settings: AppSettings,
    terminalStates: Map<String, TerminalData>
): FinderState {
    val restoredColumns = mutableListOf<ColumnType>()
    val restoredIndices = mutableListOf<Int>()
    val restoredSelectedPaths = mutableListOf<String?>()
    val restoredTreeIds = mutableListOf<Long?>()

    if (lastSession != null && lastSession.columns.isNotEmpty()) {
        lastSession.columns.forEach { savedCol ->
            when (savedCol.type) {
                SavedColumnType.DIRECTORY -> {
                    if (fileSystemProvider.isDirectory(savedCol.path)) {
                        restoredColumns.add(
                            ColumnType.Directory(
                                loadColumnWithSavedSort(savedCol.path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems),
                                isPinned = savedCol.isPinned
                            )
                        )
                        restoredSelectedPaths.add(savedCol.selectedItemPath)
                        restoredTreeIds.add(savedCol.treeId)
                    }
                }
                SavedColumnType.IMAGE -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.ImagePreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.AUDIO -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.AudioPreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.VIDEO -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.VideoPreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.TEXT -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.TextEditor(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.PDF -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.PdfPreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.EPUB -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.EpubPreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.SQLITE -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.SqlitePreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                )
                SavedColumnType.NOTES -> {
                    if (fileSystemProvider.isDirectory(savedCol.path)) {
                        addPreviewColumn(
                            restoredColumns, restoredSelectedPaths, restoredTreeIds,
                            ColumnType.NotesPreview(savedCol.path, getFileName(savedCol.path), savedCol.isPinned)
                        )
                    }
                }
                SavedColumnType.JSON -> structuredPreviewColumn(
                    savedCol.path,
                    "json",
                    fileSystemProvider,
                    savedCol.isPinned
                )?.let { column -> addPreviewColumn(restoredColumns, restoredSelectedPaths, restoredTreeIds, column) }
                SavedColumnType.STRUCTURED -> if (savedCol.structuredFormat != null) {
                    structuredPreviewColumn(
                        savedCol.path,
                        savedCol.structuredFormat,
                        fileSystemProvider,
                        savedCol.isPinned
                    )?.let { column -> addPreviewColumn(restoredColumns, restoredSelectedPaths, restoredTreeIds, column) }
                }
                SavedColumnType.TERMINAL -> addPreviewColumn(
                    restoredColumns, restoredSelectedPaths, restoredTreeIds,
                    ColumnType.Terminal(savedCol.path, isPinned = savedCol.isPinned)
                )
            }
        }
    } else if (lastSession != null) {
        lastSession.expandedPaths.forEach { path ->
            if (fileSystemProvider.isDirectory(path)) {
                val loadedData = loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
                restoredColumns.add(
                    if (isNotesFolder(loadedData.items)) {
                        ColumnType.NotesPreview(path, getFileName(path))
                    } else {
                        ColumnType.Directory(loadedData)
                    }
                )
                restoredSelectedPaths.add(null)
                restoredTreeIds.add(null)
            } else {
                val name = getFileName(path)
                when {
                    isImageFile(path) -> ColumnType.ImagePreview(path, name)
                    isAudioFile(path) -> ColumnType.AudioPreview(path, name)
                    isVideoFile(path) -> ColumnType.VideoPreview(path, name)
                    FileTypeRegistry.isReaderDocument(path) -> ColumnType.EpubPreview(path, name)
                    isTextFile(path) -> ColumnType.TextEditor(path, name)
                    isSqliteFile(path) -> ColumnType.SqlitePreview(path, name)
                    isStructuredTreeFile(path) -> structuredPreviewColumnForFile(path, name)
                    isEpubFile(path) -> ColumnType.EpubPreview(path, name)
                    isPdfFile(path) -> ColumnType.PdfPreview(path, name)
                    else -> null
                }?.let { column ->
                    addPreviewColumn(restoredColumns, restoredSelectedPaths, restoredTreeIds, column)
                }
            }
        }
    }

    if (restoredColumns.isNotEmpty()) {
        for (i in restoredColumns.indices) {
            val current = restoredColumns[i]
            val nextPath = restoredColumns.getOrNull(i + 1)?.path
            restoredIndices.add(
                if (current is ColumnType.Directory) {
                    restoredDirectorySelectedIndex(
                        items = current.data.items,
                        savedSelectedPath = restoredSelectedPaths.getOrNull(i),
                        nextColumnPath = nextPath
                    )
                } else {
                    -1
                }
            )
        }
    }

    if (restoredColumns.isEmpty()) {
        val savedStartPath = lastSession?.currentPath?.takeIf(fileSystemProvider::isDirectory)
        val startPath = savedStartPath ?: fileSystemProvider.getUserHome()
        restoredColumns.add(ColumnType.Directory(loadColumnWithSavedSort(startPath, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)))
        restoredIndices.add(-1)
        restoredTreeIds.add(null)
    }

    val restoredState = FinderState(
        columns = restoredColumns,
        selectedIndices = restoredIndices,
        terminalStates = terminalStates,
        treeIds = restoredTreeIds
    )
    return restoreNavigationGraphs(
        state = restoredState,
        session = lastSession,
        fileSystemProvider = fileSystemProvider,
        directoryListingCache = directoryListingCache,
        settings = settings
    )
}

private fun restoreNavigationGraphs(
    state: FinderState,
    session: SessionState?,
    fileSystemProvider: FileSystemProvider,
    directoryListingCache: DirectoryListingCache,
    settings: AppSettings
): FinderState {
    val savedGraphs = session?.navigationGraphs.orEmpty()
    if (savedGraphs.isEmpty()) return state
    val nextTrees = state.navigationTrees.mapIndexed { treeIndex, tree ->
        val saved = savedGraphs.firstOrNull { it.treeId == tree.id } ?: return@mapIndexed tree
        val savedByPath = saved.nodes.associateBy { it.path }
        val nodes = saved.nodes.mapNotNull { savedNode ->
            if (!fileSystemProvider.isDirectory(savedNode.path)) return@mapNotNull null
            val data = loadColumnWithSavedSort(
                savedNode.path,
                directoryListingCache,
                settings.directorySortPreferences,
                settings.directoryPinnedItems
            )
            NavigationGraphNodeState(
                key = navigationGraphKey(savedNode.path),
                path = savedNode.path,
                columnData = data,
                parentKey = savedNode.parentPath?.let(::navigationGraphKey),
                childKeys = savedNode.childPaths.map(::navigationGraphKey),
                selectedIndex = savedNode.selectedItemPath?.let { path ->
                    data.items.indexOfFirst { it.path == path }
                } ?: -1
            )
        }
        val keys = nodes.mapTo(mutableSetOf()) { it.key }
        val validNodes = nodes.map { node ->
            node.copy(
                parentKey = node.parentKey?.takeIf { it in keys },
                childKeys = node.childKeys.filter { it in keys && it != node.key }
            )
        }
        val activeKey = saved.activePath
            ?.let(::navigationGraphKey)
            ?.takeIf { key -> validNodes.any { it.key == key } }
            ?: validNodes.firstOrNull()?.key
        val savedGraph = NavigationGraphState(validNodes, activeKey)
        val mergedGraph = mergeNavigationGraphState(
            graph = savedGraph,
            columns = tree.columns,
            selectedIndices = tree.selectedIndices
        )
        tree.copy(graph = mergedGraph)
    }
    return state.copyWithNavigationTrees(nextTrees)
}

internal fun savedNavigationGraphsFromFinderState(state: FinderState): List<SavedNavigationGraph> =
    state.navigationTrees.map { tree ->
        SavedNavigationGraph(
            treeId = tree.id,
            activePath = tree.graph.activeKey?.let { key -> tree.graph.node(key)?.path },
            nodes = tree.graph.nodes.map { node ->
                val selectedPath = node.columnData.items.getOrNull(node.selectedIndex)?.path
                SavedNavigationGraphNode(
                    path = node.path,
                    parentPath = node.parentKey?.let(tree.graph::node)?.path,
                    childPaths = node.childKeys.mapNotNull { childKey -> tree.graph.node(childKey)?.path },
                    selectedItemPath = selectedPath
                )
            }
        )
    }

internal fun savedColumnsFromFinderState(
    state: FinderState,
    audioPlaybackPositions: Map<String, Long>,
    columnWidthOverrides: Map<String, Float>
): List<SavedColumn> {
    return state.columns.mapIndexed { columnIndex, column ->
        val treeId = state.navigationTreeIdForColumn(columnIndex)
        val widthKey = treeId?.let { id -> navigationColumnWidthKey(id, columnStableKey(column)) }
        val widthDp = widthKey?.let { columnWidthOverrides[it] }
        val isPinnedTreeRoot = state.navigationTreeIndexOfColumn(columnIndex)?.let { it > 0 } == true &&
            state.isNavigationTreeRootColumn(columnIndex)
        val savedColumn = when (column) {
            is ColumnType.Directory -> SavedColumn(
                SavedColumnType.DIRECTORY,
                column.path,
                isPinned = isPinnedTreeRoot,
                selectedItemPath = column.data.items
                    .getOrNull(state.selectedIndices.getOrElse(columnIndex) { -1 })
                    ?.path,
                treeId = treeId
            )
            is ColumnType.ImagePreview -> SavedColumn(
                SavedColumnType.IMAGE,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.AudioPreview -> SavedColumn(
                SavedColumnType.AUDIO,
                column.path,
                isPinned = isPinnedTreeRoot,
                playbackPositionMs = audioPlaybackPositions[column.path]?.coerceAtLeast(0L) ?: 0L,
                treeId = treeId
            )
            is ColumnType.VideoPreview -> SavedColumn(
                SavedColumnType.VIDEO,
                column.path,
                isPinned = isPinnedTreeRoot,
                playbackPositionMs = audioPlaybackPositions[column.path]?.coerceAtLeast(0L) ?: 0L,
                treeId = treeId
            )
            is ColumnType.TextEditor -> SavedColumn(
                SavedColumnType.TEXT,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.EpubPreview -> SavedColumn(
                SavedColumnType.EPUB,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.SqlitePreview -> SavedColumn(
                SavedColumnType.SQLITE,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.NotesPreview -> SavedColumn(
                SavedColumnType.NOTES,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.StructuredPreview -> SavedColumn(
                SavedColumnType.STRUCTURED,
                column.path,
                isPinned = isPinnedTreeRoot,
                structuredFormat = column.format,
                treeId = treeId
            )
            is ColumnType.PdfPreview -> SavedColumn(
                SavedColumnType.PDF,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.Terminal -> SavedColumn(
                SavedColumnType.TERMINAL,
                column.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
        }
        savedColumn.copy(widthDp = widthDp)
    }
}
