package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.FinderNavigationMode
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.columnStableKey
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import kotlin.test.assertEquals
import kotlin.test.fail

class WorkspaceSnapshotSyncJvmTest {
    private lateinit var root: Path
    private val provider = FileSystemProvider()

    @Before
    fun setUp() {
        root = Files.createTempDirectory("katana-workspace-sync-")
    }

    @After
    fun tearDown() {
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    @Test
    fun movedFilesDisappearFromStoredWorkspaceListing() {
        val source = Files.createDirectory(root.resolve("source"))
        val destination = Files.createDirectory(root.resolve("destination"))
        val first = Files.writeString(source.resolve("first.txt"), "one")
        Files.writeString(source.resolve("second.txt"), "two")
        val movedPath = destination.resolve("first.txt").toString()

        val stored = workspaceSnapshot(directoryState(source.toString()))
            .copy(
                selectionPanel = selectionPanel(selectedFiles = setOf(first.toString()))
            )
        Files.move(first, destination.resolve("first.txt"))

        val synced = syncSnapshot(
            stored,
            FileOperationResult(
                operation = "MOVE",
                successful = 1,
                pathMappings = mapOf(first.toString() to movedPath),
                affectedDirectories = setOf(source.toString(), destination.toString())
            )
        )

        val column = synced.state.columns.single() as ColumnType.Directory
        assertEquals(listOf("second.txt"), column.data.items.map { it.name })
        assertEquals(setOf(movedPath), synced.selectionPanel.selectedFiles)
    }

    @Test
    fun movedFolderColumnFollowsNewPathAndWidth() {
        val parent = Files.createDirectory(root.resolve("parent"))
        val folder = Files.createDirectory(parent.resolve("folder"))
        Files.writeString(folder.resolve("note.txt"), "content")
        val renamed = parent.resolve("renamed")

        val state = directoryState(folder.toString())
        val treeId = state.navigationTrees.single().id
        val widthKey = "$treeId::dir_${folder}"
        val stored = workspaceSnapshot(state)
            .copy(columnWidthOverrides = mapOf(widthKey to 320f))
        Files.move(folder, renamed)

        val synced = syncSnapshot(
            stored,
            FileOperationResult(
                operation = "MOVE",
                successful = 1,
                pathMappings = mapOf(folder.toString() to renamed.toString()),
                affectedDirectories = setOf(parent.toString())
            )
        )

        val column = synced.state.columns.single() as ColumnType.Directory
        assertEquals(renamed.toString(), column.data.path)
        assertEquals(listOf("note.txt"), column.data.items.map { it.name })
        val newWidthKey = "$treeId::dir_${renamed}"
        assertEquals(320f, synced.columnWidthOverrides[newWidthKey])
    }

    @Test
    fun deletedFilesDisappearFromStoredCollapseTree() {
        val source = Files.createDirectory(root.resolve("source"))
        val first = Files.writeString(source.resolve("first.txt"), "one")
        Files.writeString(source.resolve("second.txt"), "two")

        val state = directoryState(source.toString())
        val tree = state.navigationTrees.single()
        val collapseKey = "${tree.id}:${columnStableKey(tree.columns.single())}"
        val stored = workspaceSnapshot(state)
            .copy(columnCollapseSnapshots = mapOf(collapseKey to tree))
        Files.delete(first)

        val synced = syncSnapshot(
            stored,
            FileOperationResult(
                operation = "DELETE",
                successful = 1,
                pathMappings = mapOf(first.toString() to root.resolve("trash").toString()),
                affectedDirectories = setOf(source.toString())
            )
        )

        val storedTree = synced.columnCollapseSnapshots.getValue(collapseKey)
        val column = storedTree.columns.single() as ColumnType.Directory
        assertEquals(listOf("second.txt"), column.data.items.map { it.name })
    }

    @Test
    fun collapseKeyFollowsMovedFolder() {
        val parent = Files.createDirectory(root.resolve("parent"))
        val folder = Files.createDirectory(parent.resolve("folder"))
        Files.writeString(folder.resolve("note.txt"), "content")
        val renamed = parent.resolve("renamed")

        val state = directoryState(folder.toString())
        val tree = state.navigationTrees.single()
        val collapseKey = "${tree.id}:${columnStableKey(tree.columns.single())}"
        val stored = workspaceSnapshot(state)
            .copy(columnCollapseSnapshots = mapOf(collapseKey to tree))
        Files.move(folder, renamed)

        val synced = syncSnapshot(
            stored,
            FileOperationResult(
                operation = "MOVE",
                successful = 1,
                pathMappings = mapOf(folder.toString() to renamed.toString()),
                affectedDirectories = setOf(parent.toString())
            )
        )

        val expectedKey = "${tree.id}:${columnStableKey(ColumnType.Directory(ColumnData(renamed.toString(), emptyList())))}"
        val storedTree = synced.columnCollapseSnapshots.getValue(expectedKey)
        val column = storedTree.columns.single() as ColumnType.Directory
        assertEquals(renamed.toString(), column.data.path)
    }

    @Test
    fun deletedFilesLeaveStoredSelection() {
        val source = Files.createDirectory(root.resolve("source"))
        val first = Files.writeString(source.resolve("first.txt"), "one")
        val second = Files.writeString(source.resolve("second.txt"), "two")

        val stored = workspaceSnapshot(directoryState(source.toString()))
            .copy(
                selectionPanel = selectionPanel(
                    selectedFiles = setOf(first.toString(), second.toString()),
                    isActionBarVisible = true
                )
            )
        Files.delete(first)

        val synced = syncSnapshot(
            stored,
            FileOperationResult(
                operation = "DELETE",
                successful = 1,
                pathMappings = mapOf(first.toString() to root.resolve("trash").toString()),
                affectedDirectories = setOf(source.toString())
            )
        )

        assertEquals(setOf(second.toString()), synced.selectionPanel.selectedFiles)
    }

    private fun directoryState(path: String): FinderState = FinderState(
        columns = listOf(ColumnType.Directory(ColumnData(path, provider.listFiles(path)))),
        selectedIndices = listOf(-1)
    )

    private fun selectionPanel(
        selectedFiles: Set<String> = emptySet(),
        isActionBarVisible: Boolean = false
    ) = SelectionPanelState(
        selectedFiles = selectedFiles,
        selectionAnchor = null,
        isActionBarVisible = isActionBarVisible,
        showSelectedFilesDialog = false,
        selectionPanelBasePath = "",
        selectionPanelPendingPaths = emptySet(),
        selectionPanelItemPaths = emptySet()
    )

    private fun workspaceSnapshot(state: FinderState): WorkspaceSnapshot = WorkspaceSnapshot(
        state = state,
        columnWidthOverrides = emptyMap(),
        selectionPanel = selectionPanel(),
        textEditorDrafts = emptyMap(),
        audioPlaybackPositions = emptyMap(),
        sortBarVisibleColumnIdentity = null,
        imageToolBarVisibleColumnIdentity = null,
        textEditorToolBarVisibleColumnIdentity = null,
        expandedPreviewIdentity = null,
        columnCollapseSnapshots = emptyMap(),
        selectedTargetColumnIdentity = null,
        minimapScrollTarget = null,
        requestedKeyboardFocusIdentity = null,
        requestedKeyboardFocusFirstItem = false,
        requestedKeyboardFocusPreviewIdentity = null,
        requestedKeyboardFocusReaderStage = null,
        focusedTreeId = state.navigationTrees.firstOrNull()?.id,
        initialDirectoryFocusRequested = false,
        suppressedDirectorySelectionPath = null,
        keyboardPreview = KeyboardPreviewState(null, null, null, false, null),
        requestedPreviewCloseScrollIdentity = null,
        treeColumnCenters = emptyMap(),
        activeTreeDrag = null,
        columnStripLeftInWindow = 0f,
        columnStripRightInWindow = 0f,
        directoryScrollProgress = emptyMap(),
        directoryScrollControllers = emptyMap(),
        graphUi = GraphUiState(FinderNavigationMode.COLUMNS, null, null, null, false)
    )

    private fun syncSnapshot(
        snapshot: WorkspaceSnapshot,
        result: FileOperationResult
    ): WorkspaceSnapshot = syncWorkspaceSnapshotAfterFileOperation(
        snapshot = snapshot,
        operationResult = result,
        directorySortPreferences = emptyMap(),
        directoryPinnedItems = emptyMap(),
        isDirectory = provider::isDirectory,
        listDirectory = provider::listFiles
    )
}
