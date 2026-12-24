package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.FinderNavigationMode
import com.github.gavr123456789.katana.data.sortDirectoryItems
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileOperationPathState
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.KeyboardFilePreviewTarget
import com.github.gavr123456789.katana.models.KeyboardFolderPreviewContent
import com.github.gavr123456789.katana.models.KeyboardFolderPreviewTarget
import com.github.gavr123456789.katana.models.KeyboardStructuredPreviewTarget
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.NavigationTreeState
import com.github.gavr123456789.katana.models.ReaderFocusStage
import com.github.gavr123456789.katana.models.SelectionAnchor
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.models.expandedPreviewColumnIndex
import com.github.gavr123456789.katana.models.mapNavigationTreeColumns
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.remapFileOperationPathState
import com.github.gavr123456789.katana.models.remapNavigationColumnIdentity
import com.github.gavr123456789.katana.ui.components.ColumnScrollIndicator
import com.github.gavr123456789.katana.ui.components.TextEditorDraft

internal data class SelectionPanelState(
    val selectedFiles: Set<String>,
    val selectionAnchor: SelectionAnchor?,
    val isActionBarVisible: Boolean,
    val showSelectedFilesDialog: Boolean,
    val selectionPanelBasePath: String,
    val selectionPanelPendingPaths: Set<String>,
    val selectionPanelItemPaths: Set<String>
)

internal data class KeyboardPreviewState(
    val folderTarget: KeyboardFolderPreviewTarget?,
    val fileTarget: KeyboardFilePreviewTarget?,
    val folderData: KeyboardFolderPreviewContent?,
    val folderSortBarVisible: Boolean,
    val structuredTarget: KeyboardStructuredPreviewTarget?
)

internal data class GraphUiState(
    val navigationMode: FinderNavigationMode,
    val sortBarNode: Pair<Long, String>?,
    val targetNode: Pair<Long, String>?,
    val requestedFocusNode: Pair<Long, String>?,
    val requestedFocusFirstItem: Boolean
)

internal data class WorkspaceSnapshot(
    val state: FinderState,
    val columnWidthOverrides: Map<String, Float>,
    val selectionPanel: SelectionPanelState,
    val textEditorDrafts: Map<String, TextEditorDraft>,
    val audioPlaybackPositions: Map<String, Long>,
    val sortBarVisibleColumnIdentity: NavigationColumnIdentity?,
    val imageToolBarVisibleColumnIdentity: NavigationColumnIdentity?,
    val textEditorToolBarVisibleColumnIdentity: NavigationColumnIdentity?,
    val expandedPreviewIdentity: NavigationColumnIdentity?,
    val columnCollapseSnapshots: Map<String, NavigationTreeState>,
    val selectedTargetColumnIdentity: NavigationColumnIdentity?,
    val minimapScrollTarget: NavigationColumnIdentity?,
    val requestedKeyboardFocusIdentity: NavigationColumnIdentity?,
    val requestedKeyboardFocusFirstItem: Boolean,
    val requestedKeyboardFocusPreviewIdentity: NavigationColumnIdentity?,
    val requestedKeyboardFocusReaderStage: ReaderFocusStage?,
    val focusedTreeId: Long?,
    val initialDirectoryFocusRequested: Boolean,
    val suppressedDirectorySelectionPath: String?,
    val keyboardPreview: KeyboardPreviewState,
    val requestedPreviewCloseScrollIdentity: NavigationColumnIdentity?,
    val treeColumnCenters: Map<Int, Float>,
    val activeTreeDrag: Pair<Int, Float>?,
    val columnStripLeftInWindow: Float,
    val columnStripRightInWindow: Float,
    val directoryScrollProgress: Map<String, ColumnScrollIndicator>,
    val directoryScrollControllers: Map<String, (Float) -> Unit>,
    val graphUi: GraphUiState
)

/**
 * keeps inactive workspace snapshots aligned with successful file operations
 * without this a workspace restored later still shows files that were moved or deleted elsewhere
 */
internal fun syncWorkspaceSnapshotAfterFileOperation(
    snapshot: WorkspaceSnapshot,
    operationResult: FileOperationResult?,
    directorySortPreferences: Map<String, DirectorySortPreference>,
    directoryPinnedItems: Map<String, List<String>>,
    isDirectory: (String) -> Boolean,
    listDirectory: (String) -> List<FileSystemItem>
): WorkspaceSnapshot {
    val mappings = operationResult
        ?.takeIf { it.operation in setOf("MOVE", "RENAME", "RESTORE") }
        ?.pathMappings
        .orEmpty()
    val affectedDirectories = operationResult?.affectedDirectories.orEmpty()
    if (mappings.isEmpty() && affectedDirectories.isEmpty()) return snapshot

    return if (mappings.isNotEmpty()) {
        syncSnapshotAfterPathChanges(
            snapshot = snapshot,
            mappings = mappings,
            directoryPinnedItems = directoryPinnedItems,
            listDirectory = listDirectory
        )
    } else {
        syncSnapshotAfterDirectoryChanges(
            snapshot = snapshot,
            operationResult = operationResult,
            affectedDirectories = affectedDirectories,
            directorySortPreferences = directorySortPreferences,
            directoryPinnedItems = directoryPinnedItems,
            isDirectory = isDirectory,
            listDirectory = listDirectory
        )
    }
}

/** rekeys and remaps stored collapse trees after move rename or restore */
internal fun syncColumnCollapseSnapshotsAfterPathChanges(
    snapshots: Map<String, NavigationTreeState>,
    mappings: Map<String, String>,
    directoryPinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): Map<String, NavigationTreeState> {
    if (snapshots.isEmpty()) return snapshots
    return snapshots.mapNotNull { (key, tree) ->
        syncCollapseTreeAfterPathChanges(key, tree, mappings, directoryPinnedItems, listDirectory)
    }.toMap()
}

/** refreshes stored collapse trees so restored columns do not bring back outdated listings */
internal fun syncColumnCollapseSnapshotsAfterDirectoryChanges(
    snapshots: Map<String, NavigationTreeState>,
    affectedDirectories: Set<String>,
    wrapState: FinderState,
    directorySortPreferences: Map<String, DirectorySortPreference>,
    directoryPinnedItems: Map<String, List<String>>,
    isDirectory: (String) -> Boolean,
    listDirectory: (String) -> List<FileSystemItem>
): Map<String, NavigationTreeState> {
    if (snapshots.isEmpty() || affectedDirectories.isEmpty()) return snapshots
    val nextSnapshots = mutableMapOf<String, NavigationTreeState>()
    snapshots.forEach { (key, tree) ->
        val wrappedState = wrapState.copyWithNavigationTrees(listOf(tree))
        val wrappedTree = wrappedState.navigationTrees.single()
        val rebuiltTrees = rebuildAffectedNavigationTrees(
            state = wrappedState,
            affectedDirectories = affectedDirectories,
            directorySortPreferences = directorySortPreferences,
            directoryPinnedItems = directoryPinnedItems,
            isDirectory = isDirectory,
            listDirectory = listDirectory
        )
        val rebuiltTree = rebuiltTrees.firstOrNull()
        when {
            rebuiltTree == null -> Unit
            rebuiltTree === wrappedTree -> nextSnapshots[key] = tree
            else -> nextSnapshots[key] = rebuiltTree
        }
    }
    return nextSnapshots
}

private fun syncSnapshotAfterPathChanges(
    snapshot: WorkspaceSnapshot,
    mappings: Map<String, String>,
    directoryPinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): WorkspaceSnapshot {
    val oldState = snapshot.state
    val remappedColumns = mapNavigationTreeColumns(oldState) { _, _, _, column, oldSelectedIndex ->
        mapColumnAfterPathChanges(
            column = column,
            oldSelectedIndex = oldSelectedIndex,
            mappings = mappings,
            pinnedItems = directoryPinnedItems,
            listDirectory = listDirectory
        )
    }
    val remappedPathState = remapFileOperationPathState(
        FileOperationPathState(
            terminalStates = oldState.terminalStates,
            selectedPaths = snapshot.selectionPanel.selectedFiles,
            selectionAnchor = snapshot.selectionPanel.selectionAnchor,
            clipboardPaths = emptyList(),
            textEditorDrafts = snapshot.textEditorDrafts,
            audioPlaybackPositions = snapshot.audioPlaybackPositions,
            focusedDirectoryPath = null,
            suppressedDirectorySelectionPath = snapshot.suppressedDirectorySelectionPath,
            keyboardFolderPreviewTarget = snapshot.keyboardPreview.folderTarget,
            keyboardFilePreviewTarget = snapshot.keyboardPreview.fileTarget
        ),
        mappings
    )
    val newState = oldState.copyWithNavigationTrees(
        navigationTrees = remappedColumns.trees,
        terminalStates = remappedPathState.terminalStates
    )

    fun remapIdentity(identity: NavigationColumnIdentity?): NavigationColumnIdentity? =
        remapNavigationColumnIdentity(
            oldState = oldState,
            newState = newState,
            identity = identity,
            oldToNewColumnIndices = remappedColumns.oldToNewColumnIndices
        )

    fun remapPreviewSource(identity: NavigationColumnIdentity?, legacyIndex: Int): NavigationColumnIdentity? =
        remapIdentity(
            identity ?: legacyIndex.takeIf { it >= 0 }
                ?.let { navigationColumnIdentityForColumn(oldState, it) }
        )

    val remappedFolderTarget = remappedPathState.keyboardFolderPreviewTarget?.let { target ->
        remapPreviewSource(target.sourceColumnIdentity, target.sourceColumnIndex)
            ?.let { target.copy(sourceColumnIndex = -1, sourceColumnIdentity = it) }
    }
    val remappedFileTarget = remappedPathState.keyboardFilePreviewTarget?.let { target ->
        remapPreviewSource(target.sourceColumnIdentity, target.sourceColumnIndex)
            ?.let { target.copy(sourceColumnIndex = -1, sourceColumnIdentity = it) }
    }
    val remappedStructuredTarget = snapshot.keyboardPreview.structuredTarget?.let { target ->
        remapPreviewSource(target.sourceColumnIdentity, target.sourceColumnIndex)
            ?.let {
                target.copy(
                    itemPath = remapFilePath(target.itemPath, mappings),
                    sourceColumnIndex = -1,
                    sourceColumnIdentity = it
                )
            }
    }

    val columnsChanged = newState.columns.size != oldState.columns.size
    val treesChanged = newState.navigationTrees.size != oldState.navigationTrees.size

    return snapshot.copy(
        state = newState,
        columnWidthOverrides = remappedColumnWidthOverrides(
            oldState = oldState,
            newState = newState,
            oldToNewColumnIndices = remappedColumns.oldToNewColumnIndices,
            overrides = snapshot.columnWidthOverrides
        ),
        selectionPanel = snapshot.selectionPanel.copy(
            selectedFiles = remappedPathState.selectedPaths,
            selectionAnchor = remappedPathState.selectionAnchor,
            selectionPanelBasePath = remapFilePath(snapshot.selectionPanel.selectionPanelBasePath, mappings),
            selectionPanelItemPaths = snapshot.selectionPanel.selectionPanelItemPaths - mappings.keys
        ),
        textEditorDrafts = remappedPathState.textEditorDrafts,
        audioPlaybackPositions = remappedPathState.audioPlaybackPositions,
        sortBarVisibleColumnIdentity = remapIdentity(snapshot.sortBarVisibleColumnIdentity),
        imageToolBarVisibleColumnIdentity = remapIdentity(snapshot.imageToolBarVisibleColumnIdentity),
        textEditorToolBarVisibleColumnIdentity = remapIdentity(snapshot.textEditorToolBarVisibleColumnIdentity),
        expandedPreviewIdentity = remapIdentity(snapshot.expandedPreviewIdentity)
            ?.takeIf { expandedPreviewColumnIndex(newState, it) != null },
        columnCollapseSnapshots = syncColumnCollapseSnapshotsAfterPathChanges(
            snapshots = snapshot.columnCollapseSnapshots,
            mappings = mappings,
            directoryPinnedItems = directoryPinnedItems,
            listDirectory = listDirectory
        ),
        selectedTargetColumnIdentity = remapIdentity(snapshot.selectedTargetColumnIdentity),
        minimapScrollTarget = remapIdentity(snapshot.minimapScrollTarget),
        requestedKeyboardFocusIdentity = remapIdentity(snapshot.requestedKeyboardFocusIdentity),
        requestedKeyboardFocusPreviewIdentity = remapIdentity(snapshot.requestedKeyboardFocusPreviewIdentity),
        requestedPreviewCloseScrollIdentity = remapIdentity(snapshot.requestedPreviewCloseScrollIdentity),
        focusedTreeId = snapshot.focusedTreeId
            ?.takeIf { treeId -> newState.navigationTrees.any { it.id == treeId } },
        suppressedDirectorySelectionPath = remappedPathState.suppressedDirectorySelectionPath,
        keyboardPreview = snapshot.keyboardPreview.copy(
            folderTarget = remappedFolderTarget,
            fileTarget = remappedFileTarget,
            folderData = remappedFolderTarget
                ?.let { target -> snapshot.keyboardPreview.folderData?.let { content ->
                    refreshedKeyboardFolderContent(content, target, directoryPinnedItems, listDirectory)
                } },
            structuredTarget = remappedStructuredTarget
        ),
        treeColumnCenters = if (treesChanged) emptyMap() else snapshot.treeColumnCenters,
        activeTreeDrag = if (treesChanged) null else snapshot.activeTreeDrag,
        directoryScrollProgress = if (columnsChanged) emptyMap() else snapshot.directoryScrollProgress,
        directoryScrollControllers = if (columnsChanged) emptyMap() else snapshot.directoryScrollControllers,
        graphUi = remappedGraphUi(snapshot.graphUi, mappings)
    )
}

private fun syncSnapshotAfterDirectoryChanges(
    snapshot: WorkspaceSnapshot,
    operationResult: FileOperationResult?,
    affectedDirectories: Set<String>,
    directorySortPreferences: Map<String, DirectorySortPreference>,
    directoryPinnedItems: Map<String, List<String>>,
    isDirectory: (String) -> Boolean,
    listDirectory: (String) -> List<FileSystemItem>
): WorkspaceSnapshot {
    val rebuiltTrees = rebuildAffectedNavigationTrees(
        state = snapshot.state,
        affectedDirectories = affectedDirectories,
        directorySortPreferences = directorySortPreferences,
        directoryPinnedItems = directoryPinnedItems,
        isDirectory = isDirectory,
        listDirectory = listDirectory
    )
    val newState = snapshot.state.copyWithNavigationTrees(
        navigationTrees = rebuiltTrees,
        terminalStates = snapshot.state.terminalStates
    )
    val refreshedFolderData = snapshot.keyboardPreview.folderData
        ?.takeIf { content ->
            normalizeDirectoryListingPath(content.target.folderPath) in
                affectedDirectories.mapTo(mutableSetOf(), ::normalizeDirectoryListingPath)
        }
        ?.let { content ->
            refreshedKeyboardFolderContent(content, content.target, directoryPinnedItems, listDirectory)
        }

    return snapshot.copy(
        state = newState,
        selectionPanel = prunedSelectionPanelAfterDelete(snapshot.selectionPanel, operationResult),
        columnCollapseSnapshots = syncColumnCollapseSnapshotsAfterDirectoryChanges(
            snapshots = snapshot.columnCollapseSnapshots,
            affectedDirectories = affectedDirectories,
            wrapState = snapshot.state,
            directorySortPreferences = directorySortPreferences,
            directoryPinnedItems = directoryPinnedItems,
            isDirectory = isDirectory,
            listDirectory = listDirectory
        ),
        focusedTreeId = snapshot.focusedTreeId
            ?.takeIf { treeId -> newState.navigationTrees.any { it.id == treeId } },
        keyboardPreview = snapshot.keyboardPreview.copy(folderData = refreshedFolderData)
    )
}

private fun syncCollapseTreeAfterPathChanges(
    key: String,
    tree: NavigationTreeState,
    mappings: Map<String, String>,
    directoryPinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): Pair<String, NavigationTreeState>? {
    val treeId = key.substringBefore(':')
    val clickedKey = key.removePrefix("$treeId:")
    val clickedIndex = tree.columns.indexOfFirst { columnStableKey(it) == clickedKey }
    if (clickedIndex < 0) return key to tree

    val nextColumns = mutableListOf<ColumnType>()
    val nextIndices = mutableListOf<Int>()
    var clickedNewIndex = -1
    tree.columns.forEachIndexed { index, column ->
        val mapped = mapColumnAfterPathChanges(
            column = column,
            oldSelectedIndex = tree.selectedIndices.getOrElse(index) { -1 },
            mappings = mappings,
            pinnedItems = directoryPinnedItems,
            listDirectory = listDirectory
        ) ?: return@forEachIndexed
        if (index == clickedIndex) clickedNewIndex = nextColumns.size
        nextColumns += mapped.first
        nextIndices += mapped.second
    }
    val clickedColumn = clickedNewIndex.takeIf { it >= 0 }?.let(nextColumns::getOrNull)
        ?: return null
    val nextTree = tree.copy(columns = nextColumns, selectedIndices = nextIndices)
    return "$treeId:${columnStableKey(clickedColumn)}" to nextTree
}

private fun remappedColumnWidthOverrides(
    oldState: FinderState,
    newState: FinderState,
    oldToNewColumnIndices: List<Int>,
    overrides: Map<String, Float>
): Map<String, Float> {
    if (overrides.isEmpty()) return overrides
    val nextOverrides = mutableMapOf<String, Float>()
    overrides.forEach { (key, width) ->
        val oldIndex = oldState.columns.indices.firstOrNull { index ->
            navigationColumnIdentityForColumn(oldState, index)
                ?.let { navigationColumnWidthKey(it) == key } == true
        } ?: return@forEach
        val newIndex = oldToNewColumnIndices.getOrNull(oldIndex)?.takeIf { it >= 0 }
            ?: return@forEach
        val newIdentity = navigationColumnIdentityForColumn(newState, newIndex) ?: return@forEach
        nextOverrides[navigationColumnWidthKey(newIdentity)] = width
    }
    return nextOverrides
}

private fun remappedGraphUi(
    graphUi: GraphUiState,
    mappings: Map<String, String>
): GraphUiState {
    fun remapNode(node: Pair<Long, String>?): Pair<Long, String>? =
        node?.let { it.first to remapFilePath(it.second, mappings) }

    return graphUi.copy(
        sortBarNode = remapNode(graphUi.sortBarNode),
        targetNode = remapNode(graphUi.targetNode),
        requestedFocusNode = remapNode(graphUi.requestedFocusNode)
    )
}

private fun refreshedKeyboardFolderContent(
    content: KeyboardFolderPreviewContent,
    target: KeyboardFolderPreviewTarget,
    directoryPinnedItems: Map<String, List<String>>,
    listDirectory: (String) -> List<FileSystemItem>
): KeyboardFolderPreviewContent {
    val nextPath = target.folderPath
    return content.copy(
        target = target,
        columnData = content.columnData.copy(
            path = nextPath,
            items = sortDirectoryItems(
                listDirectory(nextPath),
                content.columnData.sortType,
                content.columnData.sortOrder,
                directoryPinnedItems[nextPath].orEmpty()
            )
        )
    )
}

private fun prunedSelectionPanelAfterDelete(
    selectionPanel: SelectionPanelState,
    operationResult: FileOperationResult?
): SelectionPanelState {
    val deletedPaths = operationResult
        ?.takeIf { it.operation == "DELETE" }
        ?.pathMappings
        ?.keys
        .orEmpty()
    if (deletedPaths.isEmpty()) return selectionPanel

    fun stillExists(path: String) = deletedPaths.none { deleted -> isPathAtOrBelow(path, deleted) }
    val selectedFiles = selectionPanel.selectedFiles.filter(::stillExists).toSet()
    val pendingPaths = selectionPanel.selectionPanelPendingPaths.filter(::stillExists).toSet()
    val itemPaths = selectionPanel.selectionPanelItemPaths.filter(::stillExists).toSet()
    return selectionPanel.copy(
        selectedFiles = selectedFiles,
        selectionAnchor = selectionPanel.selectionAnchor
            ?.takeIf { anchor -> stillExists(anchor.itemPath) },
        isActionBarVisible = selectionPanel.isActionBarVisible && selectedFiles.isNotEmpty(),
        showSelectedFilesDialog = selectionPanel.showSelectedFilesDialog && itemPaths.isNotEmpty(),
        selectionPanelPendingPaths = pendingPaths,
        selectionPanelItemPaths = itemPaths
    )
}
