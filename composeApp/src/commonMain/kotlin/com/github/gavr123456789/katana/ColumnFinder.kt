package com.github.gavr123456789.katana

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.data.AppState
import com.github.gavr123456789.katana.data.AppSettings
import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.FinderNavigationMode
import com.github.gavr123456789.katana.data.KatanaDatabase
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.data.SavedColumnType
import com.github.gavr123456789.katana.data.SessionState
import com.github.gavr123456789.katana.data.SettingsManager
import com.github.gavr123456789.katana.data.WorkspaceState
import com.github.gavr123456789.katana.data.applyDirectoryPinnedItems
import com.github.gavr123456789.katana.data.applyDirectorySortPreference
import com.github.gavr123456789.katana.data.remapFileOperationSettings
import com.github.gavr123456789.katana.data.toggleDirectoryPinnedItems
import com.github.gavr123456789.katana.data.withPinnedItemsFirst
import com.github.gavr123456789.katana.data.updateCollapsedDirectoryGroups
import com.github.gavr123456789.katana.isNotesFolder
import com.github.gavr123456789.katana.models.*
import com.github.gavr123456789.katana.ui.ThemeDefinition
import com.github.gavr123456789.katana.ui.ThemeEditorDialog
import com.github.gavr123456789.katana.ui.ThemeListDialog
import com.github.gavr123456789.katana.ui.components.*
import com.github.gavr123456789.katana.ui.dialogs.ConflictResolutionDialog
import com.github.gavr123456789.katana.ui.dialogs.FileCreationDialog
import com.github.gavr123456789.katana.ui.dialogs.RenameDialog
import com.github.gavr123456789.katana.ui.dialogs.SettingsDialog
import com.github.gavr123456789.katana.ui.dialogs.TrashDialog
import com.github.gavr123456789.katana.ui.getDimensions
import com.github.gavr123456789.katana.utils.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

private data class PendingDirtyEditorAction(
    val paths: List<String>,
    val continueAction: () -> Unit
)

private enum class ScrollAxis {
    Horizontal,
    Vertical
}

private data class SelectionPanelCarryState(
    val selectedFiles: Set<String>,
    val selectionAnchor: SelectionAnchor?,
    val isActionBarVisible: Boolean,
    val showSelectedFilesDialog: Boolean,
    val selectionPanelBasePath: String,
    val selectionPanelPendingPaths: Set<String>,
    val selectionPanelItemPaths: Set<String>
)

private data class WorkspaceSnapshot(
    val state: FinderState,
    val columnWidthOverrides: Map<String, Float>,
    val selectedFiles: Set<String>,
    val selectionAnchor: SelectionAnchor?,
    val isActionBarVisible: Boolean,
    val showSelectedFilesDialog: Boolean,
    val selectionPanelBasePath: String,
    val selectionPanelPendingPaths: Set<String>,
    val selectionPanelItemPaths: Set<String>,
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
    val keyboardFolderPreviewTarget: KeyboardFolderPreviewTarget?,
    val keyboardFilePreviewTarget: KeyboardFilePreviewTarget?,
    val keyboardFolderPreviewData: KeyboardFolderPreviewContent?,
    val keyboardFolderPreviewSortBarVisible: Boolean,
    val keyboardStructuredPreviewTarget: KeyboardStructuredPreviewTarget?,
    val requestedPreviewCloseScrollIdentity: NavigationColumnIdentity?,
    val treeColumnCenters: Map<Int, Float>,
    val activeTreeDrag: Pair<Int, Float>?,
    val columnStripLeftInWindow: Float,
    val columnStripRightInWindow: Float,
    val directoryScrollProgress: Map<String, ColumnScrollIndicator>,
    val directoryScrollControllers: Map<String, (Float) -> Unit>,
    val navigationMode: FinderNavigationMode,
    val graphSortBarNode: Pair<Long, String>?,
    val graphTargetNode: Pair<Long, String>?,
    val graphRequestedFocusNode: Pair<Long, String>?,
    val graphRequestedFocusFirstItem: Boolean
)

private fun restoredColumnWidthOverrides(session: SessionState?): Map<String, Float> =
    session?.columns.orEmpty().mapNotNull { savedColumn ->
        val key = savedColumnWidthKey(savedColumn) ?: return@mapNotNull null
        normalizedColumnWidth(savedColumn.widthDp)?.let { key to it }
    }.toMap()

private fun restoredTextEditorDrafts(
    state: FinderState,
    session: SessionState?
): Map<String, TextEditorDraft> {
    val openTextPaths = state.columns
        .filterIsInstance<ColumnType.TextEditor>()
        .mapTo(mutableSetOf()) { it.path }
    return session?.textEditorDrafts.orEmpty()
        .filterKeys { it in openTextPaths }
        .mapValues { (_, text) -> TextEditorDraft(text = text, isDirty = true) }
}

private fun restoredAudioPlaybackPositions(session: SessionState?): Map<String, Long> =
    session?.columns.orEmpty()
        .filter {
            it.type == SavedColumnType.AUDIO || it.type == SavedColumnType.VIDEO
        }
        .filter { it.playbackPositionMs > 0L }
        .associate { it.path to it.playbackPositionMs }

private data class ColumnFinderStartupData(
    val settings: AppSettings,
    val databaseState: AppState,
    val initialWorkspaces: List<WorkspaceState>,
    val activeWorkspaceId: String,
    val activeSession: SessionState?,
    val state: FinderState
)

private data class IoTaskRequest(
    val label: String,
    val task: suspend () -> Unit
)

private const val BOOK_PROGRESS_FLUSH_INTERVAL_MS = 3_000L

@Composable
fun ColumnFinder(
    startupDirectory: String? = null
) {
    val fileSystemProvider = remember { FileSystemProvider() }
    val directoryListingCache = remember(fileSystemProvider) { DirectoryListingCache(fileSystemProvider) }
    val fileOperationService = remember { FileOperationService() }
    val database = remember { KatanaDatabase(fileSystemProvider) }
    val settingsManager = remember { SettingsManager(fileSystemProvider) }
    var startupData by remember { mutableStateOf<ColumnFinderStartupData?>(null) }
    LaunchedEffect(fileSystemProvider, database, settingsManager) {
        startupData = withContext(Dispatchers.IO) {
            val loadedSettings = settingsManager.load()
            val loadedDatabaseState = database.load()
            val loadedLastSession = loadedDatabaseState.sessions.maxByOrNull { it.lastActive }
            val loadedWorkspaces = loadedDatabaseState.workspaces.ifEmpty {
                listOf(WorkspaceState(id = "workspace_default", name = "Main", session = loadedLastSession))
            }
            val loadedActiveWorkspaceId = loadedDatabaseState.activeWorkspaceId
                ?: loadedWorkspaces.first().id
            val loadedActiveSession = loadedWorkspaces
                .firstOrNull { workspace -> workspace.id == loadedActiveWorkspaceId }
                ?.session
            ColumnFinderStartupData(
                settings = loadedSettings,
                databaseState = loadedDatabaseState,
                initialWorkspaces = loadedWorkspaces,
                activeWorkspaceId = loadedActiveWorkspaceId,
                activeSession = loadedActiveSession,
                state = restoredFinderState(
                    lastSession = loadedActiveSession,
                    fileSystemProvider = fileSystemProvider,
                    directoryListingCache = directoryListingCache,
                    settings = loadedSettings,
                    terminalStates = loadedDatabaseState.terminalStates
                )
            )
        }
    }
    val loadedStartupData = startupData ?: return
    var settings by remember { mutableStateOf(loadedStartupData.settings) }
    val currentTheme = settings.themes.firstOrNull { it.id == settings.theme }
        ?: settings.themes.firstOrNull()
        ?: ThemeDefinition.defaults().first()
    var showThemeDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var editingThemeId by remember { mutableStateOf<String?>(null) }
    val dimensions = remember(settings.size) { getDimensions(settings.size) }
    var mountedVolumes by remember { mutableStateOf(emptyList<MountedVolume>()) }
    var recursiveDirectorySizeCache by remember(fileSystemProvider) {
        mutableStateOf(emptyMap<String, Long>())
    }

    LaunchedEffect(fileSystemProvider) {
        while (true) {
            mountedVolumes = withContext(Dispatchers.Default) { fileSystemProvider.mountedVolumes() }
            delay(3_000L.milliseconds)
        }
    }

    var workspaces by remember { mutableStateOf(loadedStartupData.initialWorkspaces) }
    var activeWorkspaceId by remember { mutableStateOf(loadedStartupData.activeWorkspaceId) }
    var workspaceSessions by remember {
        mutableStateOf(
            loadedStartupData.initialWorkspaces.associate { workspace -> workspace.id to workspace.session }
        )
    }
    var workspaceSnapshots by remember { mutableStateOf(emptyMap<String, WorkspaceSnapshot>()) }
    val startupActiveSession = loadedStartupData.activeSession
    val sessionId = remember { startupActiveSession?.id ?: "session_${getCurrentTimeMillis()}" }
    val parentId = remember { startupActiveSession?.parentId }

    var state by remember { mutableStateOf(loadedStartupData.state) }

    var columnWidthOverrides by remember { mutableStateOf(restoredColumnWidthOverrides(startupActiveSession)) }
    var resizingColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    // one indicator per stable column keeps the resize strip useful for scrolling
    var directoryScrollProgress by remember { mutableStateOf(emptyMap<String, ColumnScrollIndicator>()) }
    var directoryScrollControllers by remember { mutableStateOf(emptyMap<String, (Float) -> Unit>()) }

    // Helper properties for cleaner code (read-only)
    val columns = state.columns
    val selectedIndices = state.selectedIndices

    // Selection and clipboard state
    var selectedFiles by remember {
        val availablePaths = state.columns
            .filterIsInstance<ColumnType.Directory>()
            .flatMapTo(mutableSetOf()) { directory -> directory.data.items.map { it.path } }
        mutableStateOf(startupActiveSession?.selectedPaths.orEmpty().filter { it in availablePaths }.toSet())
    }
    var selectionAnchor by remember {
        val restoredAnchor = startupActiveSession?.selectionAnchor?.takeIf { anchor ->
            state.columns.filterIsInstance<ColumnType.Directory>().any { directory ->
                directory.data.path == anchor.directoryPath &&
                    directory.data.items.any { item -> item.path == anchor.itemPath }
            }
        }
        mutableStateOf(restoredAnchor)
    }
    var isActionBarVisible by remember { mutableStateOf(selectedFiles.isNotEmpty()) }
    var showSelectedFilesDialog by remember { mutableStateOf(false) }
    var selectionPanelBasePath by remember { mutableStateOf("") }
    var selectionPanelPendingPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    // files stay listed in the open panel even after they are deselected
    var selectionPanelItemPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardFiles by remember { mutableStateOf(listOf<String>()) }
    var clipboardMode by remember { mutableStateOf<ClipboardMode?>(null) }

    // sqlite editor bridge between the active preview and the bottom action row
    var sqliteEditorState by remember { mutableStateOf<SqliteEditorUiState?>(null) }
    var sqliteEditorRequest by remember { mutableStateOf<SqliteEditorRequest?>(null) }
    var sqliteEditorRequestNumber by remember { mutableLongStateOf(0L) }
    val requestSqliteEditorAction: (SqliteEditorAction) -> Unit = { action ->
        sqliteEditorRequestNumber += 1L
        sqliteEditorRequest = SqliteEditorRequest(action, sqliteEditorRequestNumber)
    }
    val activeSqlitePath = (state.columns.lastOrNull() as? ColumnType.SqlitePreview)?.path
    val activeSqliteEditorState = sqliteEditorState?.takeIf { it.path == activeSqlitePath }

    // Rename dialog state
    var showRenameDialog by remember { mutableStateOf(false) }
    var renamePattern by remember { mutableStateOf(TextFieldValue("")) }
    var createDialogFolder by remember { mutableStateOf<Boolean?>(null) }
    var createItemName by remember { mutableStateOf("") }
    var createFolderFromSelectionPaths by remember { mutableStateOf<List<String>?>(null) }
    var createFolderParentPath by remember { mutableStateOf<String?>(null) }
    var showTrashDialog by remember { mutableStateOf(false) }
    var trashListing by remember { mutableStateOf(TrashListing()) }
    LaunchedEffect(fileOperationService) {
        trashListing = withContext(Dispatchers.IO) { fileOperationService.listTrash() }
    }
    var pendingConflictPlan by remember { mutableStateOf<FileOperationPlan?>(null) }
    var pendingClipboardPastePlan by remember { mutableStateOf<FileOperationPlan?>(null) }
    var pendingRestoreItem by remember { mutableStateOf<TrashedItem?>(null) }
    var textEditorDrafts by remember {
        mutableStateOf(restoredTextEditorDrafts(state, startupActiveSession))
    }
    var audioPlaybackPositions by remember {
        mutableStateOf(restoredAudioPlaybackPositions(startupActiveSession))
    }
    var mediaProgress by remember { mutableStateOf(loadedStartupData.databaseState.mediaProgress) }
    // invisible progress file, one per audiobook folder
    // runs in a background coroutine and never blocks folder opening
    var audiobookRecognition by remember { mutableStateOf(mapOf<String, Boolean>()) }
    val bookWriteTracker = remember {
        object {
            var lastPositions = emptyMap<String, Map<String, Long>>()
        }
    }

    fun bookPositionsFor(folder: String): Map<String, Long> =
        audioPlaybackPositions.entries
            .filter { (path, position) ->
                position > 0 && normalizeBookFolderPath(getParentPath(path)) == folder
            }
            .associate { (path, position) -> getFileName(path) to position }

    suspend fun recognizeBookFolder(folder: String) {
        val key = normalizeBookFolderPath(folder)
        if (audiobookRecognition.containsKey(key)) return
        val files = withContext(Dispatchers.IO) { fileSystemProvider.listFiles(key) }
        val isBook = files.isNotEmpty() && isAudiobookFolder(files)
        if (isBook) {
            val content = withContext(Dispatchers.IO) {
                runCatching { fileSystemProvider.readText(audiobookProgressFilePath(key)) }.getOrNull()
            }
            val progress = content?.let { decodeAudiobookProgress(it) }
            if (progress != null && progress.positions.isNotEmpty()) {
                val byName = files.associateBy { it.name }
                val additions = buildMap {
                    for ((name, position) in progress.positions) {
                        val file = byName[name] ?: continue
                        if (file.path !in audioPlaybackPositions && position > 0) {
                            put(file.path, position)
                        }
                    }
                }
                if (additions.isNotEmpty()) {
                    audioPlaybackPositions = audioPlaybackPositions + additions
                }
            }
        }
        audiobookRecognition = audiobookRecognition + (key to isBook)
    }

    fun bookProgressPayloads(books: Set<String>): Map<String, Map<String, Long>> {
        if (books.isEmpty()) return emptyMap()
        val positionsByFolder = mutableMapOf<String, Map<String, Long>>()
        for (folder in books) {
            val positions = bookPositionsFor(folder)
            if (positions.isNotEmpty()) positionsByFolder[folder] = positions
        }
        return positionsByFolder
    }

    suspend fun writeBookProgress(positionsByFolder: Map<String, Map<String, Long>>) {
        if (positionsByFolder.isEmpty()) return
        val now = getCurrentTimeMillis()
        withContext(Dispatchers.IO) {
            positionsByFolder.forEach { (folder, positions) ->
                runCatching {
                    fileSystemProvider.writeText(
                        audiobookProgressFilePath(folder),
                        encodeAudiobookProgress(AudiobookProgress(updatedAt = now, positions = positions))
                    )
                }
            }
        }
    }

    suspend fun flushBookProgress(books: Set<String>) {
        val positionsByFolder = bookProgressPayloads(books)
        if (positionsByFolder.isEmpty()) return
        if (positionsByFolder == bookWriteTracker.lastPositions) return
        bookWriteTracker.lastPositions = positionsByFolder
        writeBookProgress(positionsByFolder)
    }

    fun flushBookProgressInBackground(books: Set<String>) {
        val positionsByFolder = bookProgressPayloads(books)
        if (positionsByFolder.isEmpty()) return
        if (positionsByFolder == bookWriteTracker.lastPositions) return
        bookWriteTracker.lastPositions = positionsByFolder
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                writeBookProgress(positionsByFolder)
            } finally {
                scope.cancel()
            }
        }
    }

    val recordMediaProgress: (String, MediaProgress) -> Unit = { identity, update ->
        val previous = mediaProgress[identity] ?: MediaProgress()
        val next = previous.merge(update)
        if (next != previous) mediaProgress = mediaProgress + (identity to next)
    }
    var pendingDirtyEditorAction by remember { mutableStateOf<PendingDirtyEditorAction?>(null) }
    var dirtyEditorSaveError by remember { mutableStateOf<String?>(null) }

    // Toolbar visibility follows stable columns; indices are derived for the current flattened UI.
    var sortBarVisibleColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var imageToolBarVisibleColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var textEditorToolBarVisibleColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }

    // Runtime expansion follows a stable tree/column identity; the flat index is only a UI adapter.
    var expandedPreviewIdentity by remember {
        val restoredIndex = expandedPreviewColumnIndex(
            state = state,
            path = startupActiveSession?.expandedPreviewPath,
            treeId = startupActiveSession?.expandedPreviewTreeId
        )
        mutableStateOf(restoredIndex?.let { expandedPreviewIdentityForColumn(state, it) })
    }
    val expandedColumnIndex = expandedPreviewColumnIndex(state, expandedPreviewIdentity) ?: -1
    // saved tree columns for middle click collapse and restore
    var columnCollapseSnapshots by remember { mutableStateOf<Map<String, NavigationTreeState>>(emptyMap()) }
    var favoritesCollapsedByPreviewExpansion by remember { mutableStateOf(false) }

    // Target column selection state (for copying/moving).
    var selectedTargetColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var minimapScrollTarget by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusFirstItem by remember { mutableStateOf(false) }
    var requestedKeyboardFocusPreviewIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusReaderStage by remember { mutableStateOf<ReaderFocusStage?>(null) }
    var navigationMode by remember {
        mutableStateOf(startupActiveSession?.navigationMode ?: FinderNavigationMode.COLUMNS)
    }
    val graphCameras = remember { mutableStateMapOf<String, GraphCameraState>() }
    var graphSortBarNode by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var graphTargetNode by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var graphRequestedFocusNode by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var graphRequestedFocusFirstItem by remember { mutableStateOf(false) }
    var focusedDirectoryPath by remember {
        val savedActiveDirectoryPath = startupActiveSession?.activeDirectoryPath
        mutableStateOf(
            savedActiveDirectoryPath?.takeIf { savedPath ->
                state.columns.any { column ->
                    column is ColumnType.Directory && column.data.path == savedPath
                }
            }
        )
    }
    var focusedTreeId by remember {
        mutableStateOf(
            restoredActiveNavigationTreeId(
                state = state,
                savedTreeId = startupActiveSession?.activeTreeId,
                savedTreeIndex = startupActiveSession?.activeTreeIndex,
                savedDirectoryPath = startupActiveSession?.activeDirectoryPath
            )
        )
    }
    val focusedTreeIndex = focusedTreeId?.let { treeId ->
        state.navigationTrees.indexOfFirst { tree -> tree.id == treeId }.takeIf { it >= 0 }
    }
    var initialDirectoryFocusRequested by remember { mutableStateOf(false) }
    LaunchedEffect(columns, focusedDirectoryPath, focusedTreeId) {
        if (initialDirectoryFocusRequested) return@LaunchedEffect

        val focusIndex = focusedDirectoryColumnIndex(state, focusedDirectoryPath, focusedTreeId)
        if (focusIndex >= 0) {
            requestedKeyboardFocusIdentity = navigationColumnIdentityForColumn(state, focusIndex)
            val directory = columns[focusIndex] as ColumnType.Directory
            val selectedIndex = selectedIndices.getOrNull(focusIndex) ?: -1
            requestedKeyboardFocusFirstItem = selectedIndex !in directory.data.items.indices
            initialDirectoryFocusRequested = true
        }
    }
    LaunchedEffect(state, requestedKeyboardFocusIdentity) {
        if (requestedKeyboardFocusIdentity != null &&
            navigationTreeColumnLocation(state, requestedKeyboardFocusIdentity) == null
        ) {
            requestedKeyboardFocusIdentity = null
            requestedKeyboardFocusFirstItem = false
        }
    }

    fun requestKeyboardFocusBeforeReader(readerColumnIndex: Int) {
        val directoryIndex = state.columns
            .take(readerColumnIndex)
            .indexOfLast { it is ColumnType.Directory }
        if (directoryIndex < 0) return

        navigationColumnIdentityForColumn(state, directoryIndex)?.let { identity ->
            requestedKeyboardFocusIdentity = identity
            requestedKeyboardFocusFirstItem = false
        }
        requestedKeyboardFocusReaderStage = null
    }

    fun requestKeyboardFocusInActiveDirectory(focusFirstItem: Boolean) {
        val currentState = state
        val columnIndex = focusedDirectoryColumnIndex(currentState, focusedDirectoryPath, focusedTreeId)
        if (columnIndex < 0) return

        navigationColumnIdentityForColumn(currentState, columnIndex)?.let { identity ->
            requestedKeyboardFocusIdentity = identity
            requestedKeyboardFocusFirstItem = focusFirstItem
        }
    }

    var suppressedDirectorySelectionPath by remember { mutableStateOf<String?>(null) }
    var keyboardFolderPreviewTarget by remember { mutableStateOf<KeyboardFolderPreviewTarget?>(null) }
    var keyboardFilePreviewTarget by remember { mutableStateOf<KeyboardFilePreviewTarget?>(null) }
    var keyboardFolderPreviewData by remember { mutableStateOf<KeyboardFolderPreviewContent?>(null) }
    var keyboardFolderPreviewSortBarVisible by remember { mutableStateOf(false) }
    var keyboardStructuredPreviewTarget by remember { mutableStateOf<KeyboardStructuredPreviewTarget?>(null) }
    var requestedPreviewCloseScrollIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    val requestedPreviewCloseScrollColumnIndex =
        navigationColumnIndex(state, requestedPreviewCloseScrollIdentity) ?: -1
    var treeColumnCenters by remember { mutableStateOf<Map<Int, Float>>(emptyMap()) }
    var activeTreeDrag by remember { mutableStateOf<Pair<Int, Float>?>(null) }
    var columnStripLeftInWindow by remember { mutableFloatStateOf(0f) }
    var columnStripRightInWindow by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(
        state,
        selectedTargetColumnIdentity,
        sortBarVisibleColumnIdentity,
        imageToolBarVisibleColumnIdentity,
        textEditorToolBarVisibleColumnIdentity,
        requestedKeyboardFocusPreviewIdentity,
        requestedPreviewCloseScrollIdentity,
        keyboardFolderPreviewTarget,
        keyboardFilePreviewTarget,
        keyboardStructuredPreviewTarget
    ) {
        if (selectedTargetColumnIdentity != null &&
            navigationTreeColumnLocation(state, selectedTargetColumnIdentity) == null
        ) {
            selectedTargetColumnIdentity = null
        }
        if (sortBarVisibleColumnIdentity != null &&
            navigationTreeColumnLocation(state, sortBarVisibleColumnIdentity) == null
        ) {
            sortBarVisibleColumnIdentity = null
        }
        if (imageToolBarVisibleColumnIdentity != null &&
            navigationTreeColumnLocation(state, imageToolBarVisibleColumnIdentity) == null
        ) {
            imageToolBarVisibleColumnIdentity = null
        }
        if (textEditorToolBarVisibleColumnIdentity != null &&
            navigationTreeColumnLocation(state, textEditorToolBarVisibleColumnIdentity) == null
        ) {
            textEditorToolBarVisibleColumnIdentity = null
        }
        if (requestedKeyboardFocusPreviewIdentity != null &&
            navigationColumnIndex(state, requestedKeyboardFocusPreviewIdentity) == null
        ) {
            requestedKeyboardFocusPreviewIdentity = null
        }
        if (requestedPreviewCloseScrollIdentity != null &&
            navigationColumnIndex(state, requestedPreviewCloseScrollIdentity) == null
        ) {
            requestedPreviewCloseScrollIdentity = null
        }
        keyboardFolderPreviewTarget?.sourceColumnIdentity?.let { identity ->
            if (navigationColumnIndex(state, identity) == null) keyboardFolderPreviewTarget = null
        }
        keyboardFilePreviewTarget?.sourceColumnIdentity?.let { identity ->
            if (navigationColumnIndex(state, identity) == null) keyboardFilePreviewTarget = null
        }
        keyboardStructuredPreviewTarget?.sourceColumnIdentity?.let { identity ->
            if (navigationColumnIndex(state, identity) == null) keyboardStructuredPreviewTarget = null
        }
    }

    LaunchedEffect(mediaProgress) {
        if (mediaProgress.isNotEmpty()) {
            delay(350.milliseconds)
            database.updateMediaProgress(mediaProgress)
        }
    }

    LaunchedEffect(state) {
        val folders = state.navigationTrees.flatMap { tree ->
            tree.columns.mapNotNull { column ->
                (column as? ColumnType.Directory)?.data?.path
            }
        }.distinct()
        for (folder in folders) {
            recognizeBookFolder(folder)
        }
    }

    LaunchedEffect(audiobookRecognition) {
        while (true) {
            delay(BOOK_PROGRESS_FLUSH_INTERVAL_MS.milliseconds)
            flushBookProgress(audiobookRecognition.filterValues { it }.keys)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            flushBookProgressInBackground(audiobookRecognition.filterValues { it }.keys)
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // small helper to show one line feedback
    val showSnackbar: (String) -> Unit = { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }

    // label of the running long-running operation, null while idle
    var ioTaskLabel by remember { mutableStateOf<String?>(null) }
    var ioTaskProgress by remember { mutableStateOf<Float?>(null) }
    var ioTaskQueue by remember { mutableStateOf(emptyList<IoTaskRequest>()) }

    fun startNextIoTask() {
        val nextTask = ioTaskQueue.firstOrNull() ?: return
        ioTaskQueue = ioTaskQueue.drop(1)
        ioTaskLabel = nextTask.label
        ioTaskProgress = null
        coroutineScope.launch {
            try {
                nextTask.task()
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    ensureActive()
                }
                if (t !is CancellationException) {
                    showSnackbar(t.message ?: "Operation failed")
                }
            } finally {
                ioTaskLabel = null
                ioTaskProgress = null
                startNextIoTask()
            }
        }
    }

    fun launchIoTask(label: String, task: suspend () -> Unit): Boolean {
        ioTaskQueue = ioTaskQueue + IoTaskRequest(label, task)
        if (ioTaskLabel == null) {
            startNextIoTask()
        } else {
            showSnackbar("Operation queued")
        }
        return true
    }
    val reportOperationResult: (FileOperationResult) -> Unit = { result ->
        val firstFailure = result.failures.firstOrNull()?.message
        val message = if (firstFailure == null) result.summary() else "${result.summary()}: $firstFailure"
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
    val persistSettings: (com.github.gavr123456789.katana.data.AppSettings) -> Boolean = { nextSettings ->
        if (settingsManager.save(nextSettings)) {
            settings = nextSettings
            true
        } else {
            showSnackbar("Could not save settings")
            false
        }
    }

    // shared selection reset for all file operations
    val clearFileSelection: () -> Unit = {
        selectedFiles = emptySet()
        selectionAnchor = null
        isActionBarVisible = false
        selectedTargetColumnIdentity = null
    }
    val applyFavoritesCollapse: (PreviewFavoritesCollapseState) -> Unit = { next ->
        val persisted = next.favoritesCollapsed == settings.favoritesCollapsed ||
            persistSettings(settings.copy(favoritesCollapsed = next.favoritesCollapsed))
        if (persisted) favoritesCollapsedByPreviewExpansion = next.collapsedByPreviewExpansion
    }
    val collapseFavoritesForPreview: () -> Unit = {
        applyFavoritesCollapse(
            collapseFavoritesForPreviewExpansion(
                favoritesCollapsed = settings.favoritesCollapsed,
                collapsedByPreviewExpansion = favoritesCollapsedByPreviewExpansion
            )
        )
    }
    val restoreFavoritesAfterPreview: () -> Unit = {
        applyFavoritesCollapse(
            restoreFavoritesAfterPreviewCollapse(
                favoritesCollapsed = settings.favoritesCollapsed,
                collapsedByPreviewExpansion = favoritesCollapsedByPreviewExpansion
            )
        )
    }

    LaunchedEffect(state, expandedPreviewIdentity) {
        if (expandedPreviewIdentity != null && expandedColumnIndex < 0) {
            expandedPreviewIdentity = null
            restoreFavoritesAfterPreview()
        } else if (expandedPreviewIdentity == null) {
            restoreFavoritesAfterPreview()
        }
    }

    val persistedDirtyDrafts = textEditorDrafts
        .filterValues { it.isDirty }
        .mapValues { (_, draft) -> draft.text }

    val savedActiveDirectoryPath = activeDirectoryPath(state.columns, focusedDirectoryPath)
    val savedActiveTreeIndex = savedActiveDirectoryPath?.let { path ->
        focusedTreeIndex?.takeIf { treeIndex ->
            state.navigationTreeDirectoryColumnIndex(treeIndex, path) != null
        } ?: state.columns.indexOfFirst { column ->
            column is ColumnType.Directory && column.data.path == path
        }.takeIf { it >= 0 }?.let { columnIndex ->
            state.navigationTreeIndexOfColumn(columnIndex)
        }
    }
    val savedActiveTreeId = savedActiveTreeIndex?.let { treeIndex ->
        state.navigationTrees.getOrNull(treeIndex)?.id
    }
    val currentPath = lastDirectoryPath(state.columns, fileSystemProvider.getUserHome())
    val savedColumns = savedColumnsFromFinderState(
        state = state,
        audioPlaybackPositions = audioPlaybackPositions,
        columnWidthOverrides = columnWidthOverrides
    )
    val expandedPreview = state.columns.getOrNull(expandedColumnIndex)
    val currentSessionSnapshot = SessionState(
        id = sessionId,
        parentId = parentId,
        currentPath = currentPath,
        activeDirectoryPath = savedActiveDirectoryPath,
        columns = savedColumns,
        lastActive = getCurrentTimeMillis(),
        expandedPreviewPath = expandedPreview?.path,
        expandedPreviewTreeId = expandedPreview?.let { expandedPreviewIdentity?.treeId },
        textEditorDrafts = persistedDirtyDrafts,
        selectedPaths = selectedFiles,
        selectionAnchor = selectionAnchor,
        activeTreeIndex = savedActiveTreeIndex,
        activeTreeId = savedActiveTreeId,
        navigationMode = navigationMode,
        navigationGraphs = savedNavigationGraphsFromFinderState(state)
    )
    val latestSessionSnapshot = remember { mutableStateOf(currentSessionSnapshot) }
    SideEffect { latestSessionSnapshot.value = currentSessionSnapshot }

    fun workspaceSnapshotFor(workspaceId: String): SessionState? {
        return if (workspaceId == activeWorkspaceId) {
            latestSessionSnapshot.value
        } else {
            workspaceSessions[workspaceId]
        }
    }

    val persistWorkspaces: (String?) -> Unit = { requestedWorkspaceId ->
        val nextActiveWorkspaceId = requestedWorkspaceId ?: activeWorkspaceId
        val nextWorkspaces = workspaces.map { workspace ->
            workspace.copy(session = workspaceSnapshotFor(workspace.id))
        }
        database.updateWorkspaces(nextWorkspaces, nextActiveWorkspaceId)
    }

    DisposableEffect(database, sessionId) {
        onDispose {
            persistWorkspaces(activeWorkspaceId)
            database.updateSession(
                latestSessionSnapshot.value.copy(lastActive = getCurrentTimeMillis())
            )
        }
    }

    LaunchedEffect(
        state,
        expandedPreviewIdentity,
        persistedDirtyDrafts,
        audioPlaybackPositions,
        focusedDirectoryPath,
        focusedTreeId,
        selectedFiles,
        selectionAnchor,
        columnWidthOverrides,
        navigationMode
    ) {
        delay(350.milliseconds)
        val sessionSnapshot = latestSessionSnapshot.value
        workspaceSessions = workspaceSessions + (activeWorkspaceId to sessionSnapshot)
        persistWorkspaces(activeWorkspaceId)
        database.updateSession(sessionSnapshot)
    }

    val applyFinderState: (FinderState) -> Unit = { nextState ->
        selectedTargetColumnIdentity = selectedTargetColumnIdentity
            ?.takeIf { navigationColumnIndex(nextState, it) != null }
        sortBarVisibleColumnIdentity = sortBarVisibleColumnIdentity
            ?.takeIf { navigationColumnIndex(nextState, it) != null }
        imageToolBarVisibleColumnIdentity = imageToolBarVisibleColumnIdentity
            ?.takeIf { navigationColumnIndex(nextState, it) != null }
        textEditorToolBarVisibleColumnIdentity = textEditorToolBarVisibleColumnIdentity
            ?.takeIf { navigationColumnIndex(nextState, it) != null }
        val activeTreeWidthPrefixes = nextState.navigationTrees.map { "${it.id}::" }
        columnWidthOverrides = columnWidthOverrides.filterKeys { key ->
            activeTreeWidthPrefixes.any { prefix -> key.startsWith(prefix) }
        }
        state = nextState
        val openEditorPaths = nextState.columns
            .filterIsInstance<ColumnType.TextEditor>()
            .mapTo(mutableSetOf()) { it.path }
        textEditorDrafts = textEditorDrafts.filterKeys { it in openEditorPaths }
    }

    val refreshOpenDirectories: (Set<String>) -> Unit = { paths ->
        recursiveDirectorySizeCache = emptyMap()
        val refreshedState = refreshNavigationTreeDirectories(
            state = state,
            changedPaths = paths,
            pinnedItems = settings.directoryPinnedItems,
            listDirectory = directoryListingCache::listFiles
        )
        applyFinderState(refreshedState)
    }

    val requestDirtyEditorDecision: (List<String>, () -> Unit) -> Unit = { paths, continueAction ->
        val dirtyPaths = paths.distinct().filter { textEditorDrafts[it]?.isDirty == true }
        if (dirtyPaths.isEmpty()) {
            continueAction()
        } else {
            dirtyEditorSaveError = null
            pendingDirtyEditorAction = PendingDirtyEditorAction(dirtyPaths, continueAction)
        }
    }

    fun inheritNewColumnWidths(nextState: FinderState): Map<String, Float> {
        if (!settings.matchNewColumnWidth) return columnWidthOverrides
        var nextOverrides = columnWidthOverrides
        nextState.columns.forEachIndexed { index, column ->
            if (column !is ColumnType.Directory) return@forEachIndexed
            val identity = navigationColumnIdentityForColumn(nextState, index) ?: return@forEachIndexed
            val key = navigationColumnWidthKey(identity)
            if (nextOverrides.containsKey(key)) return@forEachIndexed
            val previousIndex = index - 1
            if (previousIndex < 0) return@forEachIndexed
            val previousIdentity = navigationColumnIdentityForColumn(nextState, previousIndex) ?: return@forEachIndexed
            if (previousIdentity.treeId != identity.treeId) return@forEachIndexed
            val previousKey = navigationColumnWidthKey(previousIdentity)
            columnWidthOverrides[previousKey]?.let { previousWidth ->
                nextOverrides = nextOverrides + (key to previousWidth)
            }
        }
        return nextOverrides
    }

    fun requestFinderState(nextState: FinderState, afterApply: () -> Unit = {}) {
        val removedDirtyEditors = dirtyEditorPathsRemoved(
            currentEditorPaths = state.columns.filterIsInstance<ColumnType.TextEditor>().map { it.path },
            nextEditorPaths = nextState.columns.filterIsInstance<ColumnType.TextEditor>().map { it.path },
            dirtyEditorPaths = textEditorDrafts.filterValues { it.isDirty }.keys
        )
        requestDirtyEditorDecision(removedDirtyEditors) {
            columnWidthOverrides = inheritNewColumnWidths(nextState)
            applyFinderState(nextState)
            afterApply()
        }
    }

    fun openDirectory(path: String, asNewTree: Boolean) {
        if (fileSystemProvider.isDirectory(path)) {
            directoryListingCache.invalidate(path)
            val rootColumn = ColumnType.Directory(loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems))
            val nextState = if (asNewTree) {
                appendNavigationTreeRoot(state, rootColumn)
            } else {
                replaceLastNavigationTreeRoot(state, rootColumn)
            }
            requestFinderState(nextState) {
                recursiveDirectorySizeCache = emptyMap()
                clearFileSelection()
                expandedPreviewIdentity = null
                restoreFavoritesAfterPreview()
                sortBarVisibleColumnIdentity = null
                imageToolBarVisibleColumnIdentity = null
                textEditorToolBarVisibleColumnIdentity = null
            }
        } else {
            showSnackbar("Folder is unavailable: $path")
        }
    }

    val openDirectoryRoot: (String) -> Unit = { path ->
        openDirectory(path, false)
    }

    val toggleColumnCollapse: (NavigationColumnIdentity) -> Unit = { identity ->
        toggleColumnCollapseTransition(state, identity, columnCollapseSnapshots)?.let { transition ->
            requestFinderState(transition.state) {
                columnCollapseSnapshots = transition.snapshots
            }
        }
    }

    // opens a command line folder as one more tree on first launch
    LaunchedEffect(startupDirectory, fileSystemProvider) {
        if (startupDirectory != null) {
            openDirectory(startupDirectory, true)
        }
    }

    val updateTextEditorDraft: (String, String, Boolean) -> Unit = { path, text, isDirty ->
        val savedVersion = textEditorDrafts[path]?.savedVersion ?: 0
        textEditorDrafts = textEditorDrafts + (path to TextEditorDraft(text, isDirty, savedVersion))
    }

    val saveTextEditorDraft: (String, String) -> Boolean = { path, text ->
        val exists = fileSystemProvider.listFiles(getParentPath(path)).any { it.path == path }
        when {
            !exists -> {
                val error = "File is no longer available: ${getFileName(path)}"
                dirtyEditorSaveError = error
                showSnackbar(error)
                false
            }
            !fileSystemProvider.writeText(path, text) -> {
                val error = "Could not save ${getFileName(path)}"
                dirtyEditorSaveError = error
                showSnackbar(error)
                false
            }
            else -> {
                val savedVersion = (textEditorDrafts[path]?.savedVersion ?: 0) + 1
                textEditorDrafts = textEditorDrafts + (path to TextEditorDraft(text, false, savedVersion))
                dirtyEditorSaveError = null
                val parentDirectory = getParentPath(path)
                directoryListingCache.invalidate(parentDirectory)
                refreshOpenDirectories(setOf(parentDirectory))
                true
            }
        }
    }

    val updateMediaPlaybackPosition: (String, Long) -> Unit = { path, positionMs ->
        val safePositionMs = positionMs.coerceAtLeast(0L)
        if (audioPlaybackPositions[path] != safePositionMs) {
            audioPlaybackPositions = audioPlaybackPositions + (path to safePositionMs)
        }
    }

    val finalizeMediaPlaybackPosition: (String, Long, SavedColumnType) -> Unit = { path, positionMs, savedType ->
        updateMediaPlaybackPosition(path, positionMs)
        val currentSnapshot = latestSessionSnapshot.value
        val nextColumns = currentSnapshot.columns.map { savedColumn ->
            if (savedColumn.type == savedType && savedColumn.path == path) {
                savedColumn.copy(playbackPositionMs = positionMs.coerceAtLeast(0L))
            } else {
                savedColumn
            }
        }
        if (nextColumns != currentSnapshot.columns) {
            val nextSnapshot = currentSnapshot.copy(
                columns = nextColumns,
                lastActive = getCurrentTimeMillis()
            )
            latestSessionSnapshot.value = nextSnapshot
            database.updateSession(nextSnapshot)
        }
    }

    val mediaPlayback = remember { FinderMediaPlayback(updateMediaPlaybackPosition, recordMediaProgress) }
    LaunchedEffect(activeWorkspaceId, state) {
        mediaPlayback.updatePreviews(activeWorkspaceId, state)
    }
    for (session in mediaPlayback.sessions) {
        key(session) {
            MaintainMediaPlayback(
                session = session,
                fileSystemProvider = fileSystemProvider,
                initialPlaybackPositionMs = audioPlaybackPositions[session.source.path] ?: 0L,
                savedMediaProgress = mediaProgress,
                onPlaybackPositionFinalized = { source, positionMs ->
                    val savedType = if (source.isVideo) SavedColumnType.VIDEO else SavedColumnType.AUDIO
                    finalizeMediaPlaybackPosition(source.path, positionMs, savedType)
                    flushBookProgressInBackground(setOf(getParentPath(source.path)))
                }
            )
        }
    }

    val terminalSessions = remember {
        FinderTerminalSessions { path, outputHistory ->
            createTerminalSessionHandle(path, outputHistory) { terminalPath, output ->
                coroutineScope.launch {
                    state = state.copy(
                        terminalStates = state.terminalStates +
                            (terminalPath to TerminalData(output))
                    )
                    withContext(Dispatchers.IO) {
                        database.updateTerminalState(terminalPath, output)
                    }
                }
            }
        }
    }
    LaunchedEffect(activeWorkspaceId, state) {
        terminalSessions.updateVisible(activeWorkspaceId, state)
    }
    DisposableEffect(terminalSessions) {
        onDispose {
            terminalSessions.closeAll()
        }
    }
    val backgroundTerminals = terminalSessions.background

    val backgroundMedia = mediaPlayback.background
    var footerHeight by remember { mutableIntStateOf(0) }
    var backgroundDirectoryVersion by remember { mutableIntStateOf(0) }
    val backgroundDirectoryPath = backgroundMedia?.source?.directoryPath
    val backgroundDirectory by produceState<ColumnData?>(
        initialValue = null,
        backgroundDirectoryPath,
        settings.directorySortPreferences,
        settings.directoryPinnedItems,
        backgroundDirectoryVersion
    ) {
        value = backgroundDirectoryPath?.let { path ->
            withContext(Dispatchers.IO) {
                applyDirectoryPinnedItems(
                    applyDirectorySortPreference(
                        ColumnData(
                            path,
                            fileSystemProvider.listFiles(path).filter { isAudioFile(it) || isVideoFile(it) }
                        ),
                        settings.directorySortPreferences[path]
                    ),
                    settings.directoryPinnedItems[path].orEmpty()
                )
            }
        }
    }
    val backgroundMediaItems = backgroundDirectory
        ?.takeIf { it.path == backgroundDirectoryPath }
        ?.items.orEmpty()
    val backgroundNeighbors = backgroundMedia?.let {
        mediaPreviewNeighbors(backgroundMediaItems, it.source.path)
    }
    val toggleAudioAutoNext: () -> Unit = {
        persistSettings(settings.copy(audioAutoNextEnabled = !settings.audioAutoNextEnabled))
    }

    val syncStateAfterChange: (FileOperationResult?) -> Unit = { operationResult ->
        if (operationResult != null) recursiveDirectorySizeCache = emptyMap()
        operationResult?.let { result ->
            val backgroundPath = mediaPlayback.background?.source?.directoryPath
            if (backgroundPath != null && result.affectedDirectories.any {
                    normalizeDirectoryListingPath(it) == normalizeDirectoryListingPath(backgroundPath)
                }
            ) {
                backgroundDirectoryVersion++
            }
            mediaPlayback.applyFileOperation(result)
            directoryListingCache.invalidateMany(result.affectedDirectories)
            result.pathMappings.forEach { (sourcePath, destinationPath) ->
                listOf(sourcePath, destinationPath)
                    .filter { it.isNotBlank() }
                    .forEach { changedPath ->
                        directoryListingCache.invalidateSubtree(changedPath)
                        getParentPath(changedPath)
                            .takeIf { it.isNotBlank() }
                            ?.let(directoryListingCache::invalidate)
                    }
            }
        }
        val mappings = operationResult
            ?.takeIf { it.operation in setOf("MOVE", "RENAME", "RESTORE") }
            ?.pathMappings
            .orEmpty()

        if (mappings.isNotEmpty()) {
            val remappedSettings = remapFileOperationSettings(settings, mappings)
            if (remappedSettings != settings) persistSettings(remappedSettings)
            val remappedTrees = mapNavigationTreeColumns(state) { _, _, _, oldColumn, oldSelectedIndex ->
                mapColumnAfterPathChanges(
                    column = oldColumn,
                    oldSelectedIndex = oldSelectedIndex,
                    mappings = mappings,
                    pinnedItems = settings.directoryPinnedItems,
                    listDirectory = directoryListingCache::listFiles
                )
            }
            val oldToNewColumnIndices = remappedTrees.oldToNewColumnIndices

            val remappedPathState = remapFileOperationPathState(
                FileOperationPathState(
                    terminalStates = state.terminalStates,
                    selectedPaths = selectedFiles,
                    selectionAnchor = selectionAnchor,
                    clipboardPaths = clipboardFiles,
                    textEditorDrafts = textEditorDrafts,
                    audioPlaybackPositions = audioPlaybackPositions,
                    focusedDirectoryPath = focusedDirectoryPath,
                    suppressedDirectorySelectionPath = suppressedDirectorySelectionPath,
                    keyboardFolderPreviewTarget = keyboardFolderPreviewTarget,
                    keyboardFilePreviewTarget = keyboardFilePreviewTarget
                ),
                mappings
            )
            val remappedFinderState = state.copyWithNavigationTrees(
                navigationTrees = remappedTrees.trees,
                terminalStates = remappedPathState.terminalStates
            )
            fun remapColumnIdentity(identity: NavigationColumnIdentity?): NavigationColumnIdentity? =
                remapNavigationColumnIdentity(
                    oldState = state,
                    newState = remappedFinderState,
                    identity = identity,
                    oldToNewColumnIndices = oldToNewColumnIndices
                )
            val remappedExpandedPreviewIdentity = remapColumnIdentity(expandedPreviewIdentity)
                ?.takeIf { expandedPreviewColumnIndex(remappedFinderState, it) != null }
            val remappedKeyboardFocusIdentity = remapColumnIdentity(requestedKeyboardFocusIdentity)
            val remappedKeyboardFocusFirstItem =
                requestedKeyboardFocusFirstItem && remappedKeyboardFocusIdentity != null
            val remappedKeyboardFocusPreviewIdentity =
                remapColumnIdentity(requestedKeyboardFocusPreviewIdentity)
            val remappedPreviewCloseScrollIdentity =
                remapColumnIdentity(requestedPreviewCloseScrollIdentity)
            fun remapPreviewSourceIdentity(
                identity: NavigationColumnIdentity?,
                legacyIndex: Int
            ): NavigationColumnIdentity? = remapColumnIdentity(
                identity ?: legacyIndex.takeIf { it >= 0 }
                    ?.let { navigationColumnIdentityForColumn(state, it) }
            )
            val remappedKeyboardFolderPreviewTarget =
                remappedPathState.keyboardFolderPreviewTarget?.let { target ->
                    remapPreviewSourceIdentity(target.sourceColumnIdentity, target.sourceColumnIndex)
                        ?.let { target.copy(sourceColumnIndex = -1, sourceColumnIdentity = it) }
                }
            val remappedKeyboardFilePreviewTarget =
                remappedPathState.keyboardFilePreviewTarget?.let { target ->
                    remapPreviewSourceIdentity(target.sourceColumnIdentity, target.sourceColumnIndex)
                        ?.let { target.copy(sourceColumnIndex = -1, sourceColumnIdentity = it) }
                }
            val remappedSelectedTargetIdentity = remapColumnIdentity(selectedTargetColumnIdentity)
            val remappedSortBarIdentity = remapColumnIdentity(sortBarVisibleColumnIdentity)
            val remappedImageToolBarIdentity = remapColumnIdentity(imageToolBarVisibleColumnIdentity)
            val remappedTextToolBarIdentity = remapColumnIdentity(textEditorToolBarVisibleColumnIdentity)
            textEditorDrafts = remappedPathState.textEditorDrafts
            audioPlaybackPositions = remappedPathState.audioPlaybackPositions
            focusedDirectoryPath = remappedPathState.focusedDirectoryPath
            suppressedDirectorySelectionPath = remappedPathState.suppressedDirectorySelectionPath
            treeColumnCenters = emptyMap()
            activeTreeDrag = null
            selectedFiles = remappedPathState.selectedPaths
            selectionAnchor = remappedPathState.selectionAnchor
            clipboardFiles = remappedPathState.clipboardPaths
            requestFinderState(remappedFinderState) {
                expandedPreviewIdentity = remappedExpandedPreviewIdentity
                requestedKeyboardFocusIdentity = remappedKeyboardFocusIdentity
                requestedKeyboardFocusFirstItem = remappedKeyboardFocusFirstItem
                selectedTargetColumnIdentity = remappedSelectedTargetIdentity
                sortBarVisibleColumnIdentity = remappedSortBarIdentity
                imageToolBarVisibleColumnIdentity = remappedImageToolBarIdentity
                textEditorToolBarVisibleColumnIdentity = remappedTextToolBarIdentity
                requestedKeyboardFocusPreviewIdentity = remappedKeyboardFocusPreviewIdentity
                requestedPreviewCloseScrollIdentity = remappedPreviewCloseScrollIdentity
                keyboardFolderPreviewTarget = remappedKeyboardFolderPreviewTarget
                keyboardFilePreviewTarget = remappedKeyboardFilePreviewTarget
            }
        } else {
            val affectedDirectories = operationResult?.affectedDirectories
                .orEmpty()
            val rebuiltTrees = rebuildAffectedNavigationTrees(
                state = state,
                affectedDirectories = affectedDirectories,
                directorySortPreferences = settings.directorySortPreferences,
                directoryPinnedItems = settings.directoryPinnedItems,
                isDirectory = fileSystemProvider::isDirectory,
                listDirectory = directoryListingCache::listFiles
            )

            requestFinderState(
                state.copyWithNavigationTrees(
                    navigationTrees = rebuiltTrees,
                    terminalStates = state.terminalStates
                )
            )
        }
        sortBarVisibleColumnIdentity = null
        imageToolBarVisibleColumnIdentity = null
        textEditorToolBarVisibleColumnIdentity = null
        expandedPreviewIdentity = null
        restoreFavoritesAfterPreview()
        selectedTargetColumnIdentity = null
    }

    val reportAndSyncOperation: (FileOperationResult) -> Unit = { result ->
        reportOperationResult(result)
        if (result.successful > 0) syncStateAfterChange(result)
    }

    suspend fun executeTransfer(plan: FileOperationPlan, policy: ConflictPolicy): FileOperationResult {
        val totalSteps = plan.steps.size
        ioTaskProgress = if (totalSteps > 0) 0f else null
        val result = withContext(Dispatchers.IO) {
            fileOperationService.execute(
                plan = plan.copy(conflictPolicy = policy),
                onProgress = { progress ->
                    if (totalSteps > 0) ioTaskProgress = progress.fraction
                }
            )
        }
        if (totalSteps > 0) ioTaskProgress = 1f
        reportOperationResult(result)
        syncStateAfterChange(result)
        if (showSelectedFilesDialog && result.successful > 0 && plan.operation == FileOperation.MOVE) {
            selectionPanelItemPaths = selectionPanelItemPaths - result.pathMappings.keys
        }
        clearFileSelection()
        return result
    }

    val startTransfer: (FileOperation) -> Unit = { operation ->
        val targetLocation = navigationTreeColumnLocation(state, selectedTargetColumnIdentity)
        if (targetLocation == null) {
            clipboardFiles = selectedFiles.toList()
            clipboardMode = if (operation == FileOperation.COPY) ClipboardMode.COPY else ClipboardMode.MOVE
            selectedFiles = emptySet()
            selectionAnchor = null
            isActionBarVisible = false
        } else {
            val targetColumn = state.navigationTrees[targetLocation.treeIndex]
                .columns.getOrNull(targetLocation.columnIndex)
            val targetDirectory = columnContextDirectoryPath(
                targetColumn,
                structuredFallback = fileSystemProvider.getUserHome()
            )
            if (targetDirectory == null) {
                showSnackbar("Choose a destination column first")
            } else {
                val sources = selectedFiles.toList()
                val label = (if (operation == FileOperation.COPY) "Copying" else "Moving") + " ${sources.size} item(s)"
                launchIoTask(label) {
                    val plan = withContext(Dispatchers.IO) {
                        fileOperationService.plan(
                            operation = operation,
                            sources = sources,
                            destinationDirectory = targetDirectory,
                            conflictPolicy = ConflictPolicy.ASK
                        )
                    }
                    if (plan.conflicts.isNotEmpty()) {
                        pendingClipboardPastePlan = null
                        pendingConflictPlan = plan
                    } else {
                        executeTransfer(plan, ConflictPolicy.ASK)
                    }
                }
            }
        }
    }

    val activateColumn: (NavigationColumnIdentity?, String) -> Unit = { identity, directoryPath ->
        if (identity != null) {
            val containingDirectoryPath = navigationTreeColumnLocation(state, identity)
                ?.let { location ->
                    state.navigationTrees[location.treeIndex].columns
                        .take(location.columnIndex + 1)
                        .asReversed()
                        .firstNotNullOfOrNull { column ->
                            (column as? ColumnType.Directory)?.data?.path
                        }
                } ?: directoryPath
            selectedTargetColumnIdentity = identity
            focusedDirectoryPath = containingDirectoryPath
            focusedTreeId = identity.treeId
            sortBarVisibleColumnIdentity = null
            imageToolBarVisibleColumnIdentity = null
            textEditorToolBarVisibleColumnIdentity = null
        }
    }

    val activePath = activeDirectoryPath(columns, focusedDirectoryPath) ?: fileSystemProvider.getUserHome()
    val displayedActivePath = fileSystemProvider.displayPathWithHomeAlias(activePath)
    var pathDraft by remember(activeWorkspaceId) { mutableStateOf<TextFieldValue?>(null) }
    var pathError by remember(activeWorkspaceId) { mutableStateOf<String?>(null) }
    var pathFocusRequest by remember { mutableIntStateOf(0) }
    val pathHome = fileSystemProvider.getUserHome()
    val pathCompletion = remember(pathDraft, pathHome, mountedVolumes) {
        pathDraft?.takeIf { it.selection.collapsed && it.selection.end == it.text.length }
            ?.let { navigationPathCompletion(it.text, pathHome, mountedVolumes) }
    }
    val completionDirectory = pathCompletion?.directory
    var completionItems by remember(completionDirectory) { mutableStateOf(emptyList<FileSystemItem>()) }
    LaunchedEffect(completionDirectory) {
        if (completionDirectory != null) {
            completionItems = withContext(Dispatchers.IO) { fileSystemProvider.listFiles(completionDirectory) }
        }
    }
    val pathSuggestions = remember(pathCompletion, pathHome, mountedVolumes, completionItems) {
        pathCompletion?.suggestions(completionItems, navigationPathRoots(pathHome, mountedVolumes)).orEmpty()
    }
    var pathReveal by remember(activeWorkspaceId) {
        mutableStateOf<Pair<NavigationColumnIdentity, String>?>(null)
    }
    val minimapDensity = LocalDensity.current
    val minimapAvailableWidthDp = with(minimapDensity) {
        (columnStripRightInWindow - columnStripLeftInWindow).toDp().value
    }
    val minimapExpandedWidthUnit = if (expandedColumnIndex >= 0) {
        expandedPreviewWidthDp(minimapAvailableWidthDp) / dimensions.columnWidth.value
    } else {
        null
    }
    val activateMinimapColumn: (NavigationColumnIdentity) -> Unit = { identity ->
        activateColumn(identity, activePath)
        minimapScrollTarget = identity
    }

    fun editActivePath() {
        requestedKeyboardFocusIdentity = null
        requestedKeyboardFocusPreviewIdentity = null
        val text = pathDraft?.text ?: displayedActivePath
        pathDraft = TextFieldValue(text, TextRange(0, text.length))
        pathFocusRequest++
    }

    fun cancelPathEdit() {
        pathDraft = null
        pathError = null
        requestKeyboardFocusInActiveDirectory(focusFirstItem = false)
    }

    fun submitPath(input: String) {
        val path = if (input == displayedActivePath) {
            activePath.withNavigationSeparators(pathHome)
        } else {
            resolveNavigationLocation(input, pathHome, mountedVolumes)
        }
        if (path == null) {
            pathError = "Enter an absolute path or a path starting with ~ or Home"
            return
        }
        val isFolder = fileSystemProvider.isDirectory(path)
        val parent = if (isFolder) path else typedNavigationParent(path)
        if (parent == null || (!isFolder && !fileSystemProvider.isDirectory(parent))) {
            pathError = "Path is unavailable"
            return
        }

        val ignoreCase = usesWindowsPaths(pathHome)
        val existingIndex = state.columns.indices
            .filter {
                (state.columns[it] as? ColumnType.Directory)?.path?.withNavigationSeparators(pathHome)
                    .equals(parent, ignoreCase = ignoreCase)
            }
            .maxByOrNull { navigationColumnIdentityForColumn(state, it)?.treeId == focusedTreeId }
        val directoryPath = existingIndex?.let { state.columns[it].path } ?: parent
        if (existingIndex == null || !isFolder) directoryListingCache.invalidate(directoryPath)
        var nextState = when {
            existingIndex == null -> {
                val data = loadColumnWithSavedSort(directoryPath, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
                replaceLastNavigationTreeRoot(state, ColumnType.Directory(data))
            }
            !isFolder -> refreshNavigationTreeDirectories(
                    state,
                    setOf(directoryPath),
                    settings.directoryPinnedItems,
                    directoryListingCache::listFiles
                )
            else -> state
        }
        val index = existingIndex ?: nextState.columns.lastIndex
        val identity = navigationColumnIdentityForColumn(nextState, index) ?: return
        val file = if (isFolder) null else {
            val directory = nextState.columns[index] as ColumnType.Directory
            directory.data.items.firstOrNull {
                it.path.withNavigationSeparators(pathHome).equals(path, ignoreCase = ignoreCase)
            }
        }
        if (!isFolder && file == null) {
            pathError = "File is unavailable in this folder"
            return
        }
        if (file != null) {
            val transition = openNavigationItemTransition(
                state = nextState,
                sourceIdentity = identity,
                itemPath = file.path,
                fromKeyboard = false,
                loadDirectory = {
                    loadColumnWithSavedSort(it, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
                }
            ) ?: return
            nextState = transition.state
        }

        requestFinderState(nextState) {
            pathDraft = null
            pathError = null
            clearFileSelection()
            expandedPreviewIdentity = null
            restoreFavoritesAfterPreview()
            keyboardFolderPreviewTarget = null
            keyboardFilePreviewTarget = null
            keyboardStructuredPreviewTarget = null
            suppressedDirectorySelectionPath = null
            activateColumn(identity, directoryPath)
            minimapScrollTarget = identity
            requestedKeyboardFocusIdentity = identity
            requestedKeyboardFocusFirstItem = false
            pathReveal = file?.let { identity to it.path }
            selectionAnchor = file?.let { SelectionAnchor(directoryPath, it.path) }
        }
    }
    val openDirectoryPaths = state.navigationTrees
        .flatMap { tree ->
            tree.graph.nodes.map { it.path } + tree.columns.filterIsInstance<ColumnType.Directory>().map { it.data.path }
        }
        .mapTo(linkedSetOf()) { it }

    LaunchedEffect(openDirectoryPaths) {
        if (openDirectoryPaths.isEmpty()) return@LaunchedEffect
        val changes = Channel<String>(Channel.UNLIMITED)
        val stopWatching = fileSystemProvider.watchDirectories(openDirectoryPaths) { changedPath ->
            changes.trySend(changedPath)
        }
        try {
            for (firstPath in changes) {
                delay(80.milliseconds)
                val changedPaths = linkedSetOf(firstPath)
                while (true) {
                    val nextPath = changes.tryReceive().getOrNull() ?: break
                    changedPaths += nextPath
                }
                changedPaths.forEach(directoryListingCache::invalidateSubtree)
                refreshOpenDirectories(changedPaths)
            }
        } finally {
            stopWatching()
            changes.close()
        }
    }

    LaunchedEffect(keyboardFolderPreviewTarget) {
        keyboardFolderPreviewSortBarVisible = false
    }

    LaunchedEffect(
        keyboardFolderPreviewTarget,
        settings.directorySortPreferences,
        settings.directoryPinnedItems
    ) {
        val target = keyboardFolderPreviewTarget ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.Default) {
            loadColumnWithSavedSort(
                target.folderPath,
                directoryListingCache,
                settings.directorySortPreferences,
                settings.directoryPinnedItems
            )
        }
        keyboardFolderPreviewData = applyKeyboardFolderPreviewLoad(
            previous = keyboardFolderPreviewData,
            activeTarget = keyboardFolderPreviewTarget,
            completedTarget = target,
            loadedData = loaded
        )
    }

    suspend fun performClipboardTransfer(plan: FileOperationPlan, policy: ConflictPolicy) {
        val result = executeTransfer(plan, policy)
        if (plan.operation == FileOperation.MOVE && result.pathMappings.isNotEmpty()) {
            val movedPaths = result.pathMappings.values.toSet()
            clipboardFiles = clipboardFiles.filterNot { it in movedPaths }
            if (clipboardFiles.isEmpty()) clipboardMode = null
        }
    }

    val requestRenameSelected: () -> Unit = {
        if (selectedFiles.isNotEmpty()) {
            if (selectedFiles.size == 1) {
                val fileName = getFileName(selectedFiles.first())
                val lastDot = fileName.lastIndexOf('.')
                val selectionEnd = if (lastDot > 0) lastDot else fileName.length
                renamePattern = TextFieldValue(
                    text = fileName,
                    selection = TextRange(0, selectionEnd)
                )
            } else {
                renamePattern = TextFieldValue("[name]")
            }
            showRenameDialog = true
        }
    }

    val requestDeletePaths: (List<String>) -> Unit = { requestedPaths ->
        val sources = requestedPaths.distinct()
        if (sources.isNotEmpty()) {
            val affectedDirtyEditors = textEditorDrafts
                .filterValues { it.isDirty }
                .keys
                .filter { editorPath ->
                    sources.any { sourcePath ->
                        editorPath == sourcePath ||
                            (fileSystemProvider.isDirectory(sourcePath) &&
                                isSameOrDescendantPath(sourcePath, editorPath))
                    }
                }
            requestDirtyEditorDecision(affectedDirtyEditors) {
                launchIoTask("Deleting ${sources.size} item(s)") {
                    val result = withContext(Dispatchers.IO) {
                        val plan = fileOperationService.plan(
                            operation = FileOperation.DELETE,
                            sources = sources
                        )
                        fileOperationService.execute(plan)
                    }
                    reportAndSyncOperation(result)
                    if (showSelectedFilesDialog && result.successful > 0) {
                        selectionPanelItemPaths = selectionPanelItemPaths - sources.toSet()
                    }
                    clearFileSelection()
                    requestKeyboardFocusInActiveDirectory(focusFirstItem = false)
                }
            }
        }
    }

    val requestDeleteSelected: () -> Unit = {
        requestDeletePaths(selectedFiles.toList())
    }

    val extractableSelectedArchives = selectedFiles.filter {
        FileTypeRegistry.isExtractableArchive(it) && !fileSystemProvider.isDirectory(it)
    }

    val extractSelectedArchives: () -> Unit = {
        if (extractableSelectedArchives.isNotEmpty()) {
            launchIoTask("Extracting ${extractableSelectedArchives.size} archive(s)") {
                val result = withContext(Dispatchers.IO) {
                    fileOperationService.extractArchives(extractableSelectedArchives)
                }
                reportAndSyncOperation(result)
                clearFileSelection()
            }
        }
    }

    // temporary artifacts from the selection panel are moved to trash when released
    val trashSelectionPanelPending: (Collection<String>) -> Unit = { paths ->
        val targets = paths.filter { it.isNotBlank() }.distinct()
        if (targets.isNotEmpty()) {
            launchIoTask("Moving ${targets.size} item(s) to trash") {
                val result = withContext(Dispatchers.IO) {
                    val plan = fileOperationService.plan(FileOperation.DELETE, sources = targets)
                    fileOperationService.execute(plan)
                }
                if (result.successful > 0) syncStateAfterChange(result)
            }
        }
    }

    // one shared close path for the panel cross and the count pill
    val closeSelectionPanel: () -> Unit = {
        val pending = selectionPanelPendingPaths
        selectionPanelPendingPaths = emptySet()
        showSelectedFilesDialog = false
        trashSelectionPanelPending(pending)
    }

    val archiveSelectedFiles: () -> Unit = {
        val sources = topLevelFilePaths(selectedFiles.toList())
        if (sources.isNotEmpty()) {
            val destinationDirectory = if (showSelectedFilesDialog) {
                selectionPanelBasePath
            } else {
                activePath
            }
            launchIoTask("Archiving ${sources.size} item(s)") {
                val result = withContext(Dispatchers.IO) {
                    fileOperationService.createArchive(sources, destinationDirectory)
                }
                reportAndSyncOperation(result)
                val createdArchivePath = result.pathMappings[""]
                if (showSelectedFilesDialog && createdArchivePath != null) {
                    // keep only the new archive selected and mark it temporary
                    selectedFiles = setOf(createdArchivePath)
                    selectionAnchor = SelectionAnchor(VIRTUAL_SELECTION_PATH, createdArchivePath)
                    selectionPanelPendingPaths = selectionPanelPendingPaths + createdArchivePath
                    selectionPanelItemPaths = selectionPanelItemPaths + createdArchivePath
                    isActionBarVisible = true
                } else {
                    clearFileSelection()
                }
            }
        }
    }

    val toggleActiveFavorite: () -> Unit = {
        if (fileSystemProvider.isDirectory(activePath)) {
            persistSettings(settings.copy(
                favoritePaths = com.github.gavr123456789.katana.data.toggleFavoritePaths(
                    settings.favoritePaths,
                    listOf(activePath)
                )
            ))
        }
    }

    // pins or unpins every selected item inside its own directory
    val toggleSelectedPinned: () -> Unit = {
        val targetPaths = topLevelFilePaths(selectedFiles.toList())
        if (targetPaths.isNotEmpty()) {
            var nextPinnedItems = settings.directoryPinnedItems
            targetPaths.groupBy(::getParentPath).forEach { (parentDirectory, paths) ->
                nextPinnedItems = toggleDirectoryPinnedItems(nextPinnedItems, parentDirectory, paths)
            }
            if (nextPinnedItems != settings.directoryPinnedItems &&
                persistSettings(settings.copy(directoryPinnedItems = nextPinnedItems))
            ) {
                requestFinderState(applyDirectoryPinsToState(state, nextPinnedItems))
            }
        }
    }

    fun createWorkspaceState(path: String): FinderState {
        directoryListingCache.invalidate(path)
        val rootColumn = ColumnType.Directory(
            loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
        )
        return FinderState(listOf(rootColumn), listOf(-1), state.terminalStates)
    }

    fun applyWorkspaceUiState(targetState: FinderState, targetSession: SessionState?) {
        val availablePaths = targetState.columns
            .filterIsInstance<ColumnType.Directory>()
            .flatMapTo(mutableSetOf()) { directory -> directory.data.items.map { it.path } }
        selectedFiles = targetSession?.selectedPaths.orEmpty().filter { it in availablePaths }.toSet()
        selectionAnchor = targetSession?.selectionAnchor?.takeIf { anchor ->
            targetState.columns.filterIsInstance<ColumnType.Directory>().any { directory ->
                directory.data.path == anchor.directoryPath &&
                    directory.data.items.any { item -> item.path == anchor.itemPath }
            }
        }
        isActionBarVisible = selectedFiles.isNotEmpty()
        showSelectedFilesDialog = false
        selectionPanelBasePath = ""
        selectionPanelPendingPaths = emptySet()
        selectionPanelItemPaths = emptySet()
        columnWidthOverrides = restoredColumnWidthOverrides(targetSession)
        textEditorDrafts = restoredTextEditorDrafts(targetState, targetSession)
        audioPlaybackPositions = restoredAudioPlaybackPositions(targetSession)
        selectedTargetColumnIdentity = null
        sortBarVisibleColumnIdentity = null
        imageToolBarVisibleColumnIdentity = null
        textEditorToolBarVisibleColumnIdentity = null
        val previewIndex = expandedPreviewColumnIndex(
            state = targetState,
            path = targetSession?.expandedPreviewPath,
            treeId = targetSession?.expandedPreviewTreeId
        )
        expandedPreviewIdentity = previewIndex?.let { expandedPreviewIdentityForColumn(targetState, it) }
        columnCollapseSnapshots = emptyMap()
        favoritesCollapsedByPreviewExpansion = false
        minimapScrollTarget = null
        requestedKeyboardFocusIdentity = null
        requestedKeyboardFocusFirstItem = false
        requestedKeyboardFocusPreviewIdentity = null
        requestedKeyboardFocusReaderStage = null
        suppressedDirectorySelectionPath = null
        keyboardFolderPreviewTarget = null
        keyboardFilePreviewTarget = null
        keyboardFolderPreviewData = null
        keyboardFolderPreviewSortBarVisible = false
        keyboardStructuredPreviewTarget = null
        requestedPreviewCloseScrollIdentity = null
        treeColumnCenters = emptyMap()
        activeTreeDrag = null
        columnStripLeftInWindow = 0f
        columnStripRightInWindow = 0f
        directoryScrollProgress = emptyMap()
        directoryScrollControllers = emptyMap()
        recursiveDirectorySizeCache = emptyMap()
        navigationMode = targetSession?.navigationMode ?: FinderNavigationMode.COLUMNS
        graphSortBarNode = null
        graphTargetNode = null
        graphRequestedFocusNode = null
        graphRequestedFocusFirstItem = false
        focusedTreeId = restoredActiveNavigationTreeId(
            state = targetState,
            savedTreeId = targetSession?.activeTreeId,
            savedTreeIndex = targetSession?.activeTreeIndex,
            savedDirectoryPath = targetSession?.activeDirectoryPath
        )
        initialDirectoryFocusRequested = false
    }

    fun captureSelectionPanelCarryState(): SelectionPanelCarryState {
        return SelectionPanelCarryState(
            selectedFiles = selectedFiles,
            selectionAnchor = selectionAnchor,
            isActionBarVisible = isActionBarVisible,
            showSelectedFilesDialog = showSelectedFilesDialog,
            selectionPanelBasePath = selectionPanelBasePath,
            selectionPanelPendingPaths = selectionPanelPendingPaths,
            selectionPanelItemPaths = selectionPanelItemPaths
        )
    }

    fun applySelectionPanelCarryState(carried: SelectionPanelCarryState) {
        selectedFiles = carried.selectedFiles
        selectionAnchor = carried.selectionAnchor
        isActionBarVisible = carried.isActionBarVisible
        showSelectedFilesDialog = carried.showSelectedFilesDialog
        selectionPanelBasePath = carried.selectionPanelBasePath
        selectionPanelPendingPaths = carried.selectionPanelPendingPaths
        selectionPanelItemPaths = carried.selectionPanelItemPaths
    }

    fun captureWorkspaceSnapshot(): WorkspaceSnapshot {
        return WorkspaceSnapshot(
            state = state,
            columnWidthOverrides = columnWidthOverrides,
            selectedFiles = selectedFiles,
            selectionAnchor = selectionAnchor,
            isActionBarVisible = isActionBarVisible,
            showSelectedFilesDialog = showSelectedFilesDialog,
            selectionPanelBasePath = selectionPanelBasePath,
            selectionPanelPendingPaths = selectionPanelPendingPaths,
            selectionPanelItemPaths = selectionPanelItemPaths,
            textEditorDrafts = textEditorDrafts,
            audioPlaybackPositions = audioPlaybackPositions,
            sortBarVisibleColumnIdentity = sortBarVisibleColumnIdentity,
            imageToolBarVisibleColumnIdentity = imageToolBarVisibleColumnIdentity,
            textEditorToolBarVisibleColumnIdentity = textEditorToolBarVisibleColumnIdentity,
            expandedPreviewIdentity = expandedPreviewIdentity,
            columnCollapseSnapshots = columnCollapseSnapshots,
            selectedTargetColumnIdentity = selectedTargetColumnIdentity,
            minimapScrollTarget = minimapScrollTarget,
            requestedKeyboardFocusIdentity = requestedKeyboardFocusIdentity,
            requestedKeyboardFocusFirstItem = requestedKeyboardFocusFirstItem,
            requestedKeyboardFocusPreviewIdentity = requestedKeyboardFocusPreviewIdentity,
            requestedKeyboardFocusReaderStage = requestedKeyboardFocusReaderStage,
            focusedTreeId = focusedTreeId,
            initialDirectoryFocusRequested = initialDirectoryFocusRequested,
            suppressedDirectorySelectionPath = suppressedDirectorySelectionPath,
            keyboardFolderPreviewTarget = keyboardFolderPreviewTarget,
            keyboardFilePreviewTarget = keyboardFilePreviewTarget,
            keyboardFolderPreviewData = keyboardFolderPreviewData,
            keyboardFolderPreviewSortBarVisible = keyboardFolderPreviewSortBarVisible,
            keyboardStructuredPreviewTarget = keyboardStructuredPreviewTarget,
            requestedPreviewCloseScrollIdentity = requestedPreviewCloseScrollIdentity,
            treeColumnCenters = treeColumnCenters,
            activeTreeDrag = activeTreeDrag,
            columnStripLeftInWindow = columnStripLeftInWindow,
            columnStripRightInWindow = columnStripRightInWindow,
            directoryScrollProgress = directoryScrollProgress,
            directoryScrollControllers = directoryScrollControllers,
            navigationMode = navigationMode,
            graphSortBarNode = graphSortBarNode,
            graphTargetNode = graphTargetNode,
            graphRequestedFocusNode = graphRequestedFocusNode,
            graphRequestedFocusFirstItem = graphRequestedFocusFirstItem
        )
    }

    fun applyWorkspaceSnapshot(snapshot: WorkspaceSnapshot) {
        state = snapshot.state
        columnWidthOverrides = snapshot.columnWidthOverrides
        selectedFiles = snapshot.selectedFiles
        selectionAnchor = snapshot.selectionAnchor
        isActionBarVisible = snapshot.isActionBarVisible
        showSelectedFilesDialog = snapshot.showSelectedFilesDialog
        selectionPanelBasePath = snapshot.selectionPanelBasePath
        selectionPanelPendingPaths = snapshot.selectionPanelPendingPaths
        selectionPanelItemPaths = snapshot.selectionPanelItemPaths
        textEditorDrafts = snapshot.textEditorDrafts
        audioPlaybackPositions = snapshot.audioPlaybackPositions
        sortBarVisibleColumnIdentity = snapshot.sortBarVisibleColumnIdentity
        imageToolBarVisibleColumnIdentity = snapshot.imageToolBarVisibleColumnIdentity
        textEditorToolBarVisibleColumnIdentity = snapshot.textEditorToolBarVisibleColumnIdentity
        expandedPreviewIdentity = snapshot.expandedPreviewIdentity
        columnCollapseSnapshots = snapshot.columnCollapseSnapshots
        selectedTargetColumnIdentity = snapshot.selectedTargetColumnIdentity
        minimapScrollTarget = snapshot.minimapScrollTarget
        requestedKeyboardFocusIdentity = snapshot.requestedKeyboardFocusIdentity
        requestedKeyboardFocusFirstItem = snapshot.requestedKeyboardFocusFirstItem
        requestedKeyboardFocusPreviewIdentity = snapshot.requestedKeyboardFocusPreviewIdentity
        requestedKeyboardFocusReaderStage = snapshot.requestedKeyboardFocusReaderStage
        focusedTreeId = snapshot.focusedTreeId
        initialDirectoryFocusRequested = snapshot.initialDirectoryFocusRequested
        suppressedDirectorySelectionPath = snapshot.suppressedDirectorySelectionPath
        keyboardFolderPreviewTarget = snapshot.keyboardFolderPreviewTarget
        keyboardFilePreviewTarget = snapshot.keyboardFilePreviewTarget
        keyboardFolderPreviewData = snapshot.keyboardFolderPreviewData
        keyboardFolderPreviewSortBarVisible = snapshot.keyboardFolderPreviewSortBarVisible
        keyboardStructuredPreviewTarget = snapshot.keyboardStructuredPreviewTarget
        requestedPreviewCloseScrollIdentity = snapshot.requestedPreviewCloseScrollIdentity
        treeColumnCenters = snapshot.treeColumnCenters
        activeTreeDrag = snapshot.activeTreeDrag
        columnStripLeftInWindow = snapshot.columnStripLeftInWindow
        columnStripRightInWindow = snapshot.columnStripRightInWindow
        directoryScrollProgress = snapshot.directoryScrollProgress
        directoryScrollControllers = snapshot.directoryScrollControllers
        navigationMode = snapshot.navigationMode
        graphSortBarNode = snapshot.graphSortBarNode
        graphTargetNode = snapshot.graphTargetNode
        graphRequestedFocusNode = snapshot.graphRequestedFocusNode
        graphRequestedFocusFirstItem = snapshot.graphRequestedFocusFirstItem
    }

    fun restoreWorkspace(workspaceId: String) {
        val snapshot = workspaceSnapshots[workspaceId]
        if (snapshot != null) {
            applyWorkspaceSnapshot(snapshot)
            return
        }
        val targetSession = workspaceSessions[workspaceId]
        val targetState = targetSession?.let { session ->
            restoredFinderState(
                lastSession = session,
                fileSystemProvider = fileSystemProvider,
                directoryListingCache = directoryListingCache,
                settings = settings,
                terminalStates = state.terminalStates
            )
        } ?: createWorkspaceState(activePath)
        state = targetState
        applyWorkspaceUiState(targetState, targetSession)
        workspaceSnapshots = workspaceSnapshots + (workspaceId to captureWorkspaceSnapshot())
    }

    fun switchWorkspace(workspaceId: String) {
        if (workspaceId == activeWorkspaceId) return
        val selectionCarry = captureSelectionPanelCarryState()
        workspaceSnapshots = workspaceSnapshots + (activeWorkspaceId to captureWorkspaceSnapshot())
        workspaceSessions = workspaceSessions + (activeWorkspaceId to latestSessionSnapshot.value)
        persistWorkspaces(activeWorkspaceId)
        activeWorkspaceId = workspaceId
        restoreWorkspace(workspaceId)
        applySelectionPanelCarryState(selectionCarry)
    }

    fun addWorkspace() {
        val previousWorkspaceId = activeWorkspaceId
        val workspaceId = "workspace_${getCurrentTimeMillis()}"
        val nextState = createWorkspaceState(activePath)
        workspaces = workspaces + WorkspaceState(
            id = workspaceId,
            name = "Workspace ${workspaces.size + 1}"
        )
        workspaceSnapshots = workspaceSnapshots + (previousWorkspaceId to captureWorkspaceSnapshot())
        workspaceSessions = workspaceSessions + (previousWorkspaceId to latestSessionSnapshot.value)
        persistWorkspaces(previousWorkspaceId)
        activeWorkspaceId = workspaceId
        workspaceSessions = workspaceSessions + (workspaceId to null)
        state = nextState
        applyWorkspaceUiState(nextState, null)
        workspaceSnapshots = workspaceSnapshots + (workspaceId to captureWorkspaceSnapshot())
    }

    fun removeWorkspace(workspaceId: String) {
        if (workspaces.size <= 1) return
        val index = workspaces.indexOfFirst { it.id == workspaceId }
        if (index < 0) return
        val nextWorkspaces = workspaces.toMutableList().apply { removeAt(index) }
        workspaces = nextWorkspaces
        workspaceSnapshots = workspaceSnapshots - workspaceId
        workspaceSessions = workspaceSessions - workspaceId
        if (workspaceId != activeWorkspaceId) {
            persistWorkspaces(activeWorkspaceId)
            return
        }
        val nextWorkspace = nextWorkspaces.getOrNull(index.coerceAtMost(nextWorkspaces.lastIndex)) ?: nextWorkspaces.first()
        activeWorkspaceId = nextWorkspace.id
        restoreWorkspace(nextWorkspace.id)
        persistWorkspaces(nextWorkspace.id)
    }

    fun reorderWorkspace(workspaceId: String, targetIndex: Int) {
        val currentIndex = workspaces.indexOfFirst { it.id == workspaceId }
        if (currentIndex < 0) return
        val reordered = workspaces.toMutableList()
        val workspace = reordered.removeAt(currentIndex)
        reordered.add(targetIndex.coerceIn(0, reordered.size), workspace)
        workspaces = reordered
        persistWorkspaces(activeWorkspaceId)
    }

    val handleFileShortcut: (FileKeyboardCommand) -> Unit = { command ->
        when (command) {
            FileKeyboardCommand.COPY, FileKeyboardCommand.CUT -> {
                if (selectedFiles.isNotEmpty()) {
                    clipboardFiles = topLevelFilePaths(selectedFiles.toList())
                    clipboardMode = if (command == FileKeyboardCommand.COPY) ClipboardMode.COPY else ClipboardMode.MOVE
                    val verb = if (command == FileKeyboardCommand.COPY) "Copied" else "Cut"
                    showSnackbar("$verb ${clipboardFiles.size} item(s); paste into a destination")
                }
            }
            FileKeyboardCommand.PASTE -> {
                val mode = clipboardMode
                if (clipboardFiles.isNotEmpty() && mode != null) {
                    val sources = clipboardFiles
                    val operation = if (mode == ClipboardMode.COPY) FileOperation.COPY else FileOperation.MOVE
                    val noun = if (operation == FileOperation.COPY) "Copying" else "Moving"
                    launchIoTask("$noun ${sources.size} item(s)") {
                        val plan = withContext(Dispatchers.IO) {
                            fileOperationService.plan(
                                operation = operation,
                                sources = sources,
                                destinationDirectory = activePath,
                                conflictPolicy = ConflictPolicy.ASK
                            )
                        }
                        if (plan.conflicts.isNotEmpty()) {
                            pendingClipboardPastePlan = plan
                            pendingConflictPlan = plan
                        } else {
                            performClipboardTransfer(plan, ConflictPolicy.ASK)
                        }
                    }
                }
            }
            FileKeyboardCommand.RENAME -> requestRenameSelected()
            FileKeyboardCommand.NEW_FILE -> { createDialogFolder = false; createItemName = "" }
            FileKeyboardCommand.NEW_FOLDER -> { createDialogFolder = true; createItemName = "" }
            FileKeyboardCommand.DELETE -> requestDeleteSelected()
            FileKeyboardCommand.TOGGLE_FAVORITES -> toggleActiveFavorite()
            FileKeyboardCommand.TOGGLE_PINNED -> toggleSelectedPinned()
            FileKeyboardCommand.ARCHIVE -> if (fileOperationService.supportsArchiveCreation) archiveSelectedFiles()
            FileKeyboardCommand.EXTRACT -> if (fileOperationService.supportsArchiveExtraction) extractSelectedArchives()
        }
    }

    fun openBackgroundTerminalInNewTree(session: TerminalSessionHandle) {
        if (terminalSessions.background.none { it === session }) return
        val path = session.path
        if (!fileSystemProvider.isDirectory(path)) {
            showSnackbar("Folder is unavailable: $path")
            return
        }
        directoryListingCache.invalidate(path)
        val root = ColumnType.Directory(
            loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
        )
        val withNewTree = appendNavigationTreeRoot(state, root)
        val treeId = withNewTree.navigationTrees.last().id
        val rootIdentity = NavigationColumnIdentity(treeId, columnStableKey(root))
        val transition = openTerminalNavigationTransition(withNewTree, rootIdentity)
            ?: run {
                showSnackbar("Could not open terminal for $path")
                return
            }
        requestFinderState(transition.state) {
            expandedPreviewIdentity = null
            restoreFavoritesAfterPreview()
            clearFileSelection()
            focusedTreeId = treeId
            activateColumn(rootIdentity, path)
        }
    }

    fun openBackgroundMediaInNewTree(session: MediaPlaybackSession) {
        if (mediaPlayback.background !== session) return
        val source = session.source
        directoryListingCache.invalidate(source.directoryPath)
        val root = ColumnType.Directory(
            loadColumnWithSavedSort(source.directoryPath, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
        )
        val withNewTree = appendNavigationTreeRoot(state, root)
        val treeId = withNewTree.navigationTrees.last().id
        val rootIdentity = NavigationColumnIdentity(treeId, columnStableKey(root))
        val transition = openNavigationItemTransition(
            state = withNewTree,
            sourceIdentity = rootIdentity,
            itemPath = source.path,
            fromKeyboard = false,
            loadDirectory = { path ->
                loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences, settings.directoryPinnedItems)
            }
        )
        val previewIdentity = transition?.openedColumnIdentity
        if (transition == null || previewIdentity == null) {
            showSnackbar("File is unavailable: ${source.fileName}")
            return
        }
        requestFinderState(transition.state) {
            expandedPreviewIdentity = null
            restoreFavoritesAfterPreview()
            clearFileSelection()
            activateColumn(rootIdentity, source.directoryPath)
            minimapScrollTarget = previewIdentity
            requestedKeyboardFocusPreviewIdentity = previewIdentity
        }
    }

    val fileShortcutsEnabled = ioTaskLabel == null && !showRenameDialog &&
        createDialogFolder == null &&
        !showTrashDialog &&
        pendingDirtyEditorAction == null &&
        pendingConflictPlan == null &&
        pendingRestoreItem == null

    @Suppress("DEPRECATION") // Shared text clipboard bridge; the replacement needs platform-specific ClipEntry creation.
    val clipboardManager = LocalClipboardManager.current

    MaterialTheme(colorScheme = currentTheme.toColorScheme()) {
        Box(
            modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                val hasPrimaryModifier = if (isMacOS()) event.isMetaPressed else event.isCtrlPressed
                if (event.key != Key.G || !hasPrimaryModifier || !event.isShiftPressed || event.isAltPressed) {
                    return@onPreviewKeyEvent false
                }
                if (!fileShortcutsEnabled || showSettingsDialog || showThemeDialog || editingThemeId != null) {
                    return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) editActivePath()
                true
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .animateContentSize()
            ) {
            // Header
//            Surface(
//                modifier = Modifier.fillMaxWidth(),
//                color = MaterialTheme.colorScheme.primaryContainer,
//                tonalElevation = 2.dp
//            ) {
//                Text(
//                    text = "Katana Finder",
//                    modifier = Modifier.padding(16.dp),
//                    style = MaterialTheme.typography.headlineSmall
//                )
//            }


            // Action Bar
            val topLevelSelectedPaths = topLevelFilePaths(selectedFiles.toList())
            val allSelectedPinned = topLevelSelectedPaths.isNotEmpty() &&
                topLevelSelectedPaths.all { path ->
                    settings.directoryPinnedItems[getParentPath(path)]?.contains(path) == true
                }
            ActionBar(
                selectedCount = selectedFiles.size,
                visible = isActionBarVisible,
                allSelectedPinned = allSelectedPinned,
                onTogglePinned = toggleSelectedPinned,
                onShowSelectedFiles = {
                    if (showSelectedFilesDialog) {
                        closeSelectionPanel()
                    } else {
                        val topLevel = topLevelFilePaths(selectedFiles.toList())
                        val parents = topLevel.map(::getParentPath).distinct()
                        selectionPanelBasePath = parents.singleOrNull() ?: activePath
                        selectionPanelItemPaths = topLevel.toSet()
                        showSelectedFilesDialog = true
                    }
                },
                onCopy = { startTransfer(FileOperation.COPY) },
                onRename = requestRenameSelected,
                onMove = { startTransfer(FileOperation.MOVE) },
                showCreateFolderFromSelection = selectedFiles.size > 1,
                onCreateFolderFromSelection = {
                    val sources = topLevelFilePaths(selectedFiles.toList())
                    val commonParent = sources.map(::getParentPath).distinct().singleOrNull()
                    val anchorParent = selectionAnchor?.directoryPath?.takeIf { parent ->
                        sources.any { getParentPath(it) == parent }
                    }
                    createFolderFromSelectionPaths = sources
                    createFolderParentPath = if (showSelectedFilesDialog) {
                        selectionPanelBasePath
                    } else {
                        commonParent ?: anchorParent ?: activePath
                    }
                    createItemName = ""
                    createDialogFolder = true
                },
                onDelete = requestDeleteSelected,
                showArchive = fileOperationService.supportsArchiveCreation && selectedFiles.isNotEmpty(),
                onArchive = archiveSelectedFiles,
                showExtract = fileOperationService.supportsArchiveExtraction &&
                    extractableSelectedArchives.isNotEmpty(),
                onExtract = extractSelectedArchives,
                onDismiss = clearFileSelection
            )

            // loading strip that slides out from the action bar while a long operation runs
            OperationProgressStrip(
                label = ioTaskLabel.orEmpty(),
                visible = ioTaskLabel != null,
                progress = ioTaskProgress,
                queuedCount = ioTaskQueue.size
            )

            // Rename Dialog
            if (showRenameDialog) {
                RenameDialog(
                    currentPattern = renamePattern,
                    onPatternChange = { newPattern -> renamePattern = newPattern },
                    onConfirm = {
                        // Perform rename operation
                        val renameTargets = buildRenameTargets(
                            paths = selectedFiles.toList(),
                            pattern = renamePattern.text
                        )
                        val started = launchIoTask("Renaming ${renameTargets.size} item(s)") {
                            val result = withContext(Dispatchers.IO) {
                                fileOperationService.rename(renameTargets)
                            }
                            reportOperationResult(result)
                            syncStateAfterChange(result)

                            // Clear selection and hide dialogs
                            selectedFiles = setOf()
                            selectionAnchor = null
                            isActionBarVisible = false
                        }
                        if (started) {
                            showRenameDialog = false
                            renamePattern = TextFieldValue("")
                        }
                    },
                    onDismiss = {
                        showRenameDialog = false
                        renamePattern = TextFieldValue("")
                    }
                )
            }

            createDialogFolder?.let { folder ->
                FileCreationDialog(
                    folder = folder,
                    name = createItemName,
                    selectedItemsToMove = createFolderFromSelectionPaths?.size ?: 0,
                    onNameChange = { createItemName = it },
                    onDismiss = {
                        createDialogFolder = null
                        createFolderFromSelectionPaths = null
                        createFolderParentPath = null
                    },
                    onCreate = {
                        val targetColumn = navigationTreeColumnLocation(state, selectedTargetColumnIdentity)
                            ?.let { location ->
                                state.navigationTrees[location.treeIndex].columns.getOrNull(location.columnIndex)
                            }
                        val targetDirectory = columnContextDirectoryPath(
                            targetColumn,
                            structuredFallback = fileSystemProvider.getUserHome()
                        ) ?: state.navigationTrees.asReversed()
                            .firstNotNullOfOrNull { tree -> tree.columns.lastOrNull { it is ColumnType.Directory }?.path }
                            ?: fileSystemProvider.getUserHome()
                        val groupingSources = createFolderFromSelectionPaths
                        val grouping = folder && groupingSources != null
                        val createParentDirectory = if (grouping) {
                            createFolderParentPath ?: targetDirectory
                        } else {
                            targetDirectory
                        }
                        val itemName = createItemName
                        val label = if (grouping) "Creating folder and moving items" else if (folder) "Creating folder" else "Creating file"
                        val started = launchIoTask(label) {
                            val result = withContext(Dispatchers.IO) {
                                if (folder) {
                                    fileOperationService.createDirectory(createParentDirectory, itemName)
                                } else {
                                    fileOperationService.createFile(createParentDirectory, itemName)
                                }
                            }
                            reportOperationResult(result)
                            if (result.successful > 0) {
                                syncStateAfterChange(result)
                                if (folder && groupingSources != null) {
                                    val createdFolderPath = result.pathMappings[""]
                                    if (createdFolderPath == null) {
                                        showSnackbar("Could not locate the new folder")
                                    } else {
                                        val initialPlan = withContext(Dispatchers.IO) {
                                            fileOperationService.plan(
                                                operation = FileOperation.MOVE,
                                                sources = groupingSources,
                                                destinationDirectory = createdFolderPath,
                                                conflictPolicy = ConflictPolicy.ASK
                                            )
                                        }
                                        val seenDestinations = mutableSetOf<String>()
                                        val duplicateDestinations = linkedSetOf<String>()
                                        val steps = initialPlan.steps.map { step ->
                                            val destination = step.destination
                                            if (destination != null && !seenDestinations.add(destination)) {
                                                duplicateDestinations += destination
                                                step.copy(conflict = true)
                                            } else {
                                                step
                                            }
                                        }
                                        val plan = initialPlan.copy(
                                            steps = steps,
                                            conflicts = (initialPlan.conflicts + duplicateDestinations).distinct()
                                        )
                                        when {
                                            plan.validationErrors.isNotEmpty() -> {
                                                val forcedResult = withContext(Dispatchers.IO) {
                                                    fileOperationService.execute(plan)
                                                }
                                                reportOperationResult(forcedResult)
                                            }
                                            plan.conflicts.isNotEmpty() -> pendingConflictPlan = plan
                                            else -> executeTransfer(plan, ConflictPolicy.ASK)
                                        }
                                        if (showSelectedFilesDialog) {
                                            // keep grouping result selected inside the panel
                                            selectedFiles = setOf(createdFolderPath)
                                            selectionAnchor = SelectionAnchor(VIRTUAL_SELECTION_PATH, createdFolderPath)
                                            selectionPanelItemPaths = selectionPanelItemPaths + createdFolderPath
                                            isActionBarVisible = true
                                        }
                                    }
                                }
                            }
                        }
                        if (started) {
                            createDialogFolder = null
                            createItemName = ""
                            createFolderFromSelectionPaths = null
                            createFolderParentPath = null
                        }
                    }
                )
            }

            if (showTrashDialog) {
                TrashDialog(
                    listing = trashListing,
                    onRestore = { item ->
                        launchIoTask("Restoring item") {
                            val result = withContext(Dispatchers.IO) {
                                fileOperationService.restore(item.trashedPath, item.originalPath)
                            }
                            val needsConflictChoice = result.failures.any {
                                it.message.contains("Destination already exists")
                            }
                            if (needsConflictChoice) {
                                pendingRestoreItem = item
                            } else {
                                reportOperationResult(result)
                                if (result.successful > 0) syncStateAfterChange(result)
                                trashListing = withContext(Dispatchers.IO) {
                                    fileOperationService.listTrash()
                                }
                            }
                        }
                    },
                    onDismiss = { showTrashDialog = false }
                )
            }

            pendingDirtyEditorAction?.let { pendingAction ->
                AlertDialog(
                    onDismissRequest = {
                        pendingDirtyEditorAction = null
                        requestedKeyboardFocusIdentity = null
                        requestedKeyboardFocusFirstItem = false
                        requestedKeyboardFocusPreviewIdentity = null
                        dirtyEditorSaveError = null
                    },
                    title = { Text("Unsaved changes") },
                    text = {
                        Column {
                            Text("Save changes before continuing?")
                            Text(
                                text = pendingAction.paths.joinToString("\n") { getFileName(it) },
                                modifier = Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            dirtyEditorSaveError?.let { error ->
                                Text(
                                    text = error,
                                    modifier = Modifier.padding(top = 8.dp),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val saveFailed = false
                                pendingAction.paths.forEach { path ->
                                    val draft = textEditorDrafts[path]
                                    if (draft?.isDirty == true && !saveTextEditorDraft(path, draft.text)) {
                                        return@TextButton
                                    }
                                }
                                if (!saveFailed) {
                                    pendingDirtyEditorAction = null
                                    dirtyEditorSaveError = null
                                    pendingAction.continueAction()
                                }
                            }
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        Row {
                            TextButton(
                                onClick = {
                                    pendingAction.paths.forEach { path ->
                                        val draft = textEditorDrafts[path] ?: return@forEach
                                        val exists = fileSystemProvider.listFiles(getParentPath(path))
                                            .any { it.path == path }
                                        val baseline = if (exists) fileSystemProvider.readText(path) else ""
                                        textEditorDrafts = textEditorDrafts + (
                                            path to draft.copy(
                                                text = baseline,
                                                isDirty = false,
                                                savedVersion = draft.savedVersion + 1
                                            )
                                        )
                                    }
                                    pendingDirtyEditorAction = null
                                    dirtyEditorSaveError = null
                                    pendingAction.continueAction()
                                }
                            ) {
                                Text("Discard")
                            }
                            TextButton(
                                onClick = {
                                    pendingDirtyEditorAction = null
                                    requestedKeyboardFocusIdentity = null
                                    requestedKeyboardFocusFirstItem = false
                                    requestedKeyboardFocusPreviewIdentity = null
                                    dirtyEditorSaveError = null
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                )
            }

            if (pendingConflictPlan != null || pendingRestoreItem != null) {
                val plan = pendingConflictPlan
                val restoreItem = pendingRestoreItem
                ConflictResolutionDialog(
                    operation = plan?.operation?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Restore",
                    conflicts = plan?.conflicts ?: listOfNotNull(restoreItem?.originalPath),
                    onResolve = { policy ->
                        pendingConflictPlan = null
                        pendingRestoreItem = null
                        if (plan != null) {
                            val wasPastePlan = pendingClipboardPastePlan == plan
                            pendingClipboardPastePlan = null
                            val verb = if (plan.operation == FileOperation.COPY) "Copying" else "Moving"
                            launchIoTask("$verb ${plan.steps.size} item(s)") {
                                val result = executeTransfer(plan, policy)
                                if (wasPastePlan && plan.operation == FileOperation.MOVE && result.pathMappings.isNotEmpty()) {
                                    val movedPaths = result.pathMappings.values.toSet()
                                    clipboardFiles = clipboardFiles.filterNot { it in movedPaths }
                                    if (clipboardFiles.isEmpty()) clipboardMode = null
                                }
                            }
                        } else if (restoreItem != null) {
                            launchIoTask("Restoring item") {
                                val result = withContext(Dispatchers.IO) {
                                    fileOperationService.restore(
                                        restoreItem.trashedPath,
                                        restoreItem.originalPath,
                                        policy
                                    )
                                }
                                reportOperationResult(result)
                                if (result.successful > 0) syncStateAfterChange(result)
                                trashListing = withContext(Dispatchers.IO) {
                                    fileOperationService.listTrash()
                                }
                            }
                        }
                    },
                    onCancel = {
                        pendingConflictPlan = null
                        pendingClipboardPastePlan = null
                        pendingRestoreItem = null
                    }
                )
            }

            // Columns container
            val scrollState = rememberScrollState()

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxSize()) {
                FavoritesSidebar(
                    favoritePaths = settings.favoritePaths,
                    mountedVolumes = mountedVolumes,
                    collapsed = settings.favoritesCollapsed,
                    activePath = activePath,
                    workspaces = workspaces,
                    activeWorkspaceId = activeWorkspaceId,
                    navigationMode = navigationMode,
                    onNavigationModeChange = { mode -> navigationMode = mode },
                    isAvailable = fileSystemProvider::isDirectory,
                    onOpen = openDirectoryRoot,
                    onOpenAsNewTree = { path -> openDirectory(path, true) },
                    onRemove = { path ->
                        persistSettings(settings.copy(
                            favoritePaths = com.github.gavr123456789.katana.data.toggleFavoritePaths(settings.favoritePaths, listOf(path))
                        ))
                    },
                    onOpenWorkspace = { workspaceId -> switchWorkspace(workspaceId) },
                    onRenameWorkspace = { workspaceId, name ->
                        workspaces = workspaces.map { workspace ->
                            if (workspace.id == workspaceId) workspace.copy(name = name) else workspace
                        }
                        persistWorkspaces(activeWorkspaceId)
                    },
                    onAddWorkspace = { addWorkspace() },
                    onRemoveWorkspace = { workspaceId -> removeWorkspace(workspaceId) },
                    onReorderWorkspace = { workspaceId, targetIndex -> reorderWorkspace(workspaceId, targetIndex) },
                    onToggleActiveFavorite = toggleActiveFavorite,
                    onReorder = { path, targetIndex ->
                        val reordered = com.github.gavr123456789.katana.data.reorderFavoritePaths(settings.favoritePaths, path, targetIndex)
                        if (reordered != settings.favoritePaths) persistSettings(settings.copy(favoritePaths = reordered))
                    },
                    onToggleCollapsed = {
                        persistSettings(settings.copy(favoritesCollapsed = !settings.favoritesCollapsed))
                    }
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                // Calculate expanded width dynamically
                val containerPadding = dimensions.containerPadding
                val columnPadding = dimensions.columnPadding
                val normalColumnWidth = dimensions.columnWidth

                fun defaultColumnWidth(columnIndex: Int): Dp {
                    val column = columns.getOrNull(columnIndex)
                    val isWidePreview = column is ColumnType.ImagePreview ||
                        column is ColumnType.AudioPreview ||
                        column is ColumnType.VideoPreview ||
                        column is ColumnType.TextEditor ||
                        column is ColumnType.PdfPreview || column is ColumnType.EpubPreview ||
                        column is ColumnType.SqlitePreview || column is ColumnType.Terminal ||
                        column is ColumnType.NotesPreview
                    return if (isWidePreview) {
                        (normalColumnWidth.value * 2.5f)
                            .coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)
                            .dp
                    } else {
                        normalColumnWidth
                    }
                }

                // maxWidth is the space left beside favorites; remove the column-row padding and tree gaps.
                val treeGap = 16.dp
                val treeCount = state.navigationTrees.size
                val totalTreeGaps = treeGap * (treeCount - 1).coerceAtLeast(0)
                val availableWidth = (maxWidth - (containerPadding * 2) - totalTreeGaps).coerceAtLeast(0.dp)
                val graphViewportWidth = (maxWidth - containerPadding * 2).coerceAtLeast(0.dp)

                // Match Godot's preview panel width, including its 320 dp minimum.
                val expandedWidth = expandedPreviewWidthDp(availableWidth.value).dp

                val density = LocalDensity.current

                fun resizeColumns(
                    sourceIdentity: NavigationColumnIdentity,
                    sourceColumnIndex: Int,
                    deltaWidthDp: Float,
                    shiftPressed: Boolean
                ) {
                    if (shiftPressed) {
                        var nextOverrides = columnWidthOverrides
                        columns.forEachIndexed { index, _ ->
                            if (index == expandedColumnIndex) return@forEachIndexed
                            val identity = navigationColumnIdentityForColumn(state, index) ?: return@forEachIndexed
                            val key = navigationColumnWidthKey(identity)
                            val currentWidth = columnWidthOverrides[key] ?: defaultColumnWidth(index).value
                            val nextWidth = (currentWidth + deltaWidthDp)
                                .coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)
                            if (nextWidth != currentWidth) {
                                nextOverrides = nextOverrides + (key to nextWidth)
                            }
                        }
                        columnWidthOverrides = nextOverrides
                        return
                    }

                    val key = navigationColumnWidthKey(sourceIdentity)
                    val currentWidth = columnWidthOverrides[key] ?: defaultColumnWidth(sourceColumnIndex).value
                    val nextWidth = (currentWidth + deltaWidthDp)
                        .coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)
                    if (nextWidth != currentWidth) {
                        columnWidthOverrides = columnWidthOverrides + (key to nextWidth)
                    }
                }

                fun columnWidth(columnIndex: Int): Dp {
                    if (expandedColumnIndex == columnIndex) return expandedWidth
                    val identity = navigationColumnIdentityForColumn(state, columnIndex)
                    val savedWidth = identity?.let { columnWidthOverrides[navigationColumnWidthKey(it)] }
                    return normalizedColumnWidth(savedWidth)?.dp ?: defaultColumnWidth(columnIndex)
                }

                fun columnStartOffset(columnIndex: Int): Int {
                    var offset = 0.dp
                    for (index in 0 until columnIndex) {
                        if (index > 0 && state.isNavigationTreeRootColumn(index)) offset += treeGap
                        offset += columnWidth(index)
                    }
                    if (columnIndex > 0 && state.isNavigationTreeRootColumn(columnIndex)) offset += treeGap
                    return (offset.value * density.density).toInt()
                }

                fun columnScrollOffset(columnIndex: Int): Int =
                    columnStartOffset(columnIndex).coerceIn(0, scrollState.maxValue)

                fun savedColumnWidth(columnIndex: Int): Dp {
                    val identity = navigationColumnIdentityForColumn(state, columnIndex)
                    val savedWidth = identity?.let { columnWidthOverrides[navigationColumnWidthKey(it)] }
                    return normalizedColumnWidth(savedWidth)?.dp ?: defaultColumnWidth(columnIndex)
                }

                fun expandedColumnScrollOffset(columnIndex: Int): Int {
                    val startPx = columnStartOffset(columnIndex).toFloat()
                    val expandedPx = with(density) { expandedWidth.toPx() }
                    val viewportPx = with(density) { maxWidth.toPx() }
                    val edgePaddingPx = with(density) { containerPadding.toPx() }
                    // align the expanded edge with the inner content edge not the window edge
                    return (startPx + expandedPx + edgePaddingPx - viewportPx)
                        .toInt()
                        .coerceIn(0, scrollState.maxValue)
                }


                LaunchedEffect(state, minimapScrollTarget) {
                    val targetIndex = navigationColumnIndex(state, minimapScrollTarget) ?: return@LaunchedEffect
                    val targetOffset = if (expandedColumnIndex == targetIndex) {
                        expandedColumnScrollOffset(targetIndex)
                    } else {
                        columnScrollOffset(targetIndex)
                    }
                    scrollState.animateScrollTo(targetOffset)
                    minimapScrollTarget = null
                }

                val horizontalDecayAnimation = rememberSplineBasedDecay<Float>()
                val horizontalWheelScalePx = with(density) { 10.dp.toPx() }
                val basePreviewWidth = if (expandedColumnIndex in columns.indices) {
                    savedColumnWidth(expandedColumnIndex)
                } else {
                    normalColumnWidth
                }
                val expansionScrollAllowance =
                    (expandedWidth - basePreviewWidth).coerceAtLeast(48.dp)

                var previousColumnCount by remember { mutableIntStateOf(columns.size) }

                // scroll to the right when new columns appear beyond the viewport
                LaunchedEffect(columns.size, expandedColumnIndex, requestedPreviewCloseScrollIdentity) {
                    val hasNewColumns = columns.size > previousColumnCount
                    previousColumnCount = columns.size
                    when {
                        requestedPreviewCloseScrollColumnIndex in columns.indices -> {
                            scrollState.animateScrollTo(columnScrollOffset(requestedPreviewCloseScrollColumnIndex))
                            requestedPreviewCloseScrollIdentity = null
                        }
                        hasNewColumns -> {
                            val targetIndex = columns.lastIndex
                            val rangeStart = with(density) {
                                containerPadding.roundToPx() + columnStartOffset(targetIndex)
                            }
                            val rangeEnd = rangeStart + with(density) {
                                columnWidth(targetIndex).roundToPx() + 32.dp.roundToPx()
                            }
                            val targetOffset = minimalScrollOffsetToRevealRange(
                                currentScrollOffset = scrollState.value,
                                viewportWidth = with(density) { maxWidth.roundToPx() },
                                rangeStart = rangeStart,
                                rangeEnd = rangeEnd
                            ).coerceIn(0, scrollState.maxValue)
                            if (targetOffset != scrollState.value) {
                                scrollState.animateScrollTo(targetOffset)
                            }
                        }
                        expandedColumnIndex in columns.indices ->
                            scrollState.animateScrollTo(expandedColumnScrollOffset(expandedColumnIndex))
                    }
                }

                LaunchedEffect(keyboardFolderPreviewTarget, keyboardFilePreviewTarget) {
                    val sourceColumnIndex = keyboardFolderPreviewTarget?.let { target ->
                        target.sourceColumnIdentity?.let { navigationColumnIndex(state, it) }
                            ?: target.sourceColumnIndex.takeIf { it >= 0 }
                    } ?: keyboardFilePreviewTarget?.let { target ->
                        target.sourceColumnIdentity?.let { navigationColumnIndex(state, it) }
                            ?: target.sourceColumnIndex.takeIf { it >= 0 }
                    } ?: keyboardStructuredPreviewTarget?.let { target ->
                        target.sourceColumnIdentity?.let { navigationColumnIndex(state, it) }
                            ?: target.sourceColumnIndex.takeIf { it >= 0 }
                    } ?: return@LaunchedEffect
                    if (sourceColumnIndex !in columns.indices) return@LaunchedEffect
                    val rangeStart = with(density) {
                        containerPadding.roundToPx() + columnStartOffset(sourceColumnIndex)
                    }
                    val previewRangeWidth = columnWidth(sourceColumnIndex) + normalColumnWidth
                    val rangeEnd = rangeStart + with(density) { previewRangeWidth.roundToPx() }
                    val nextScrollOffset = minimalScrollOffsetToRevealRange(
                        currentScrollOffset = scrollState.value,
                        viewportWidth = with(density) { maxWidth.roundToPx() },
                        rangeStart = rangeStart,
                        rangeEnd = rangeEnd
                    ).coerceIn(0, scrollState.maxValue)
                    if (nextScrollOffset != scrollState.value) {
                        scrollState.animateScrollTo(nextScrollOffset)
                    }
                }

                val onTreeShortcut: (Int) -> Boolean = { treeIndex ->
                    val rootIndex = state.navigationTreeRootColumnIndex(treeIndex)
                    val rootColumn = rootIndex?.let { columns.getOrNull(it) as? ColumnType.Directory }
                    if (rootIndex == null || rootColumn == null || rootColumn.data.items.isEmpty()) {
                        false
                    } else {
                        focusedTreeId = state.navigationTrees.getOrNull(treeIndex)?.id
                        requestedKeyboardFocusIdentity = navigationColumnIdentityForColumn(state, rootIndex)
                        requestedKeyboardFocusFirstItem = true

                        var rootOffset = 0.dp
                        for (index in 0 until rootIndex) {
                            if (index > 0 && state.isNavigationTreeRootColumn(index)) rootOffset += treeGap
                            rootOffset += columnWidth(index)
                        }
                        if (rootIndex > 0 && state.isNavigationTreeRootColumn(rootIndex)) rootOffset += treeGap
                        val targetScroll = (rootOffset.value * density.density).toInt()
                            .coerceIn(0, scrollState.maxValue)
                        coroutineScope.launch { scrollState.animateScrollTo(targetScroll) }
                        true
                    }
                }

                val onTreeDragChanged: (Int, Float, Boolean) -> Unit = { sourceTreeIndex, pointerX, finished ->
                    if (finished) {
                        activeTreeDrag = null
                        val treeCount = state.navigationTrees.size
                        val targetTreeIndex = treeColumnCenters.filterKeys { it in 0 until treeCount }.minByOrNull { (_, centerX) ->
                            kotlin.math.abs(centerX - pointerX)
                        }?.key
                        if (targetTreeIndex != null) {
                            val reordered = reorderNavigationTree(state, sourceTreeIndex, targetTreeIndex)
                            if (reordered != null) {

                                requestFinderState(reordered.state)
                            }
                        }
                    } else {
                        activeTreeDrag = sourceTreeIndex to pointerX
                    }
                }

                LaunchedEffect(activeTreeDrag?.first, columnStripLeftInWindow, columnStripRightInWindow) {
                    val maxEdgeZonePx = with(density) { 64.dp.toPx() }
                    while (activeTreeDrag != null) {
                        val pointerX = activeTreeDrag?.second ?: break
                        val viewportWidth = columnStripRightInWindow - columnStripLeftInWindow
                        if (viewportWidth <= 0f) {
                            delay(16.milliseconds)
                            continue
                        }

                        val edgeZonePx = minOf(maxEdgeZonePx, viewportWidth * 0.2f).coerceAtLeast(1f)
                        val leftStrength = (
                            (columnStripLeftInWindow + edgeZonePx - pointerX) / edgeZonePx
                        ).coerceIn(0f, 1f)
                        val rightStrength = (
                            (pointerX - (columnStripRightInWindow - edgeZonePx)) / edgeZonePx
                        ).coerceIn(0f, 1f)
                        val direction = when {
                            leftStrength > 0f && leftStrength >= rightStrength -> -1f
                            rightStrength > 0f -> 1f
                            else -> 0f
                        }

                        if (direction == 0f) {
                            delay(16.milliseconds)
                            continue
                        }

                        val strength = maxOf(leftStrength, rightStrength)
                        val distance = direction * (300f + 1500f * strength) * 0.016f
                        val target = (scrollState.value + distance)
                            .toInt()
                            .coerceIn(0, scrollState.maxValue)
                        if (target == scrollState.value) {
                            delay(16.milliseconds)
                        } else {
                            scrollState.animateScrollTo(
                                target,
                                animationSpec = tween(durationMillis = 16, easing = LinearEasing)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coordinates ->
                            val bounds = coordinates.boundsInWindow()
                            columnStripLeftInWindow = bounds.left
                            columnStripRightInWindow = bounds.right
                        }
                ) {
                    val linearColumnsModifier = if (navigationMode == FinderNavigationMode.GRAPH) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .horizontalScroll(scrollState, enabled = false)
                            .pointerInput(scrollState, horizontalWheelScalePx) {
                                awaitPointerEventScope {
                                    var lockedAxis: ScrollAxis? = null
                                    var lastScrollTimeMillis: Long? = null
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val eventTimeMillis = event.changes.firstOrNull()?.uptimeMillis
                                        if (event.type != PointerEventType.Scroll) {
                                            if (eventTimeMillis != null && lastScrollTimeMillis != null &&
                                                eventTimeMillis - lastScrollTimeMillis > 150L
                                            ) {
                                                lockedAxis = null
                                                lastScrollTimeMillis = null
                                            }
                                            continue
                                        }
                                        if (eventTimeMillis != null && lastScrollTimeMillis != null &&
                                            eventTimeMillis - lastScrollTimeMillis > 150L
                                        ) {
                                            lockedAxis = null
                                        }
                                        lastScrollTimeMillis = eventTimeMillis
                                        val scrollDelta = event.changes.fold(Offset.Zero) { total, change ->
                                            total + change.scrollDelta
                                        }
                                        val deltaX = scrollDelta.x * horizontalWheelScalePx
                                        val deltaY = -scrollDelta.y * horizontalWheelScalePx
                                        val absoluteDeltaX = kotlin.math.abs(deltaX)
                                        val absoluteDeltaY = kotlin.math.abs(deltaY)
                                        if (absoluteDeltaX <= 0.01f && absoluteDeltaY <= 0.01f) continue

                                        if (lockedAxis == null) {
                                            lockedAxis = if (
                                                event.keyboardModifiers.isShiftPressed && absoluteDeltaX <= 0.01f
                                            ) {
                                                ScrollAxis.Horizontal
                                            } else if (absoluteDeltaX >= absoluteDeltaY) {
                                                ScrollAxis.Horizontal
                                            } else {
                                                ScrollAxis.Vertical
                                            }
                                        }

                                        if (lockedAxis == ScrollAxis.Horizontal) {
                                            val wheelDelta = when {
                                                absoluteDeltaX > 0.01f -> deltaX
                                                event.keyboardModifiers.isShiftPressed -> deltaY
                                                else -> 0f
                                            }
                                            if (wheelDelta != 0f) {
                                                scrollState.dispatchRawDelta(wheelDelta)
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            }
                    }
                    Row(
                        modifier = linearColumnsModifier
                            .padding(containerPadding)
                    ) {
                    if (navigationMode == FinderNavigationMode.GRAPH) {
                        val graphCameraState = remember(activeWorkspaceId) {
                            mutableStateOf(graphCameras[activeWorkspaceId] ?: GraphCameraState())
                        }
                        SideEffect {
                            graphCameras[activeWorkspaceId] = graphCameraState.value
                        }
                        fun applyGraphSelection(fileItem: FileSystemItem, additive: Boolean, rangeSelect: Boolean) {
                            val update = applySelectionGesture(
                                currentPaths = selectedFiles,
                                anchor = selectionAnchor,
                                directoryPath = getParentPath(fileItem.path),
                                targetPath = fileItem.path,
                                orderedPaths = emptyList(),
                                additive = additive,
                                rangeSelect = rangeSelect
                            )
                            selectedFiles = update.selectedPaths
                            selectionAnchor = update.anchor
                            isActionBarVisible = selectedFiles.isNotEmpty()
                        }

                        GraphFinderView(
                            state = state,
                            dimensions = dimensions,
                            viewportWidth = graphViewportWidth,
                            fileSystemProvider = fileSystemProvider,
                            cachedRecursiveDirectorySizes = recursiveDirectorySizeCache,
                            onRecursiveDirectorySizesCalculated = { calculatedSizes ->
                                recursiveDirectorySizeCache = recursiveDirectorySizeCache + calculatedSizes
                            },
                            selectedFiles = selectedFiles,
                            fileShortcutsEnabled = fileShortcutsEnabled,
                            onFileShortcut = handleFileShortcut,
                            onTreeShortcut = { treeIndex ->
                                val tree = state.navigationTrees.getOrNull(treeIndex) ?: return@GraphFinderView false
                                focusedTreeId = tree.id
                                val rootKey = tree.graph.nodes.firstOrNull { it.parentKey == null }?.key
                                if (rootKey != null) {
                                    graphRequestedFocusNode = tree.id to rootKey
                                    graphRequestedFocusFirstItem = true
                                }
                                true
                            },
                            sortBarNode = graphSortBarNode,
                            targetNode = graphTargetNode,
                            requestedFocusNode = graphRequestedFocusNode,
                            requestedFocusFirstItem = graphRequestedFocusFirstItem,
                            focusedTreeId = focusedTreeId,
                            directoryPinnedItems = settings.directoryPinnedItems,
                            collapsedGroupTitles = state.navigationTrees
                                .flatMap { tree -> tree.graph.nodes }
                                .mapNotNull { node ->
                                    val titles = settings.collapsedDirectoryGroups[node.path]
                                        .orEmpty()[node.columnData.sortType.name]
                                        .orEmpty()
                                        .toSet()
                                    if (titles.isEmpty()) null else node.path to titles
                                }
                                .toMap(),
                            camera = graphCameraState,
                            onCameraChange = { graphCameraState.value = it },
                            onOpenChild = { treeId, nodeKey, item, fromKeyboard ->
                                val transition = openNavigationGraphChild(
                                    state = state,
                                    treeId = treeId,
                                    sourceNodeKey = nodeKey,
                                    itemPath = item.path,
                                    fromKeyboard = fromKeyboard,
                                    loadDirectory = { path ->
                                        loadColumnWithSavedSort(
                                            path,
                                            directoryListingCache,
                                            settings.directorySortPreferences,
                                            settings.directoryPinnedItems
                                        )
                                    }
                                ) ?: return@GraphFinderView
                                selectionAnchor = SelectionAnchor(
                                    transition.state.navigationTrees
                                        .firstOrNull { it.id == treeId }
                                        ?.graph?.node(nodeKey)?.path.orEmpty(),
                                    item.path
                                )
                                requestFinderState(transition.state) {
                                    focusedTreeId = treeId
                                    focusedDirectoryPath = if (item.isDirectory) item.path else getParentPath(item.path)
                                    graphTargetNode = if (transition.isDirectory) transition.childNodeKey?.let { treeId to it } else null
                                    if (transition.isDirectory) {
                                        graphRequestedFocusNode = transition.childNodeKey?.let { treeId to it }
                                        graphRequestedFocusFirstItem = fromKeyboard
                                    }
                                }
                            },
                            onActivateNode = { treeId, nodeKey ->
                                activateNavigationGraphNode(state, treeId, nodeKey)?.let { nextState ->
                                    requestFinderState(nextState) {
                                        focusedTreeId = treeId
                                        focusedDirectoryPath = nextState.navigationTrees
                                            .firstOrNull { it.id == treeId }
                                            ?.graph?.node(nodeKey)?.path
                                        graphTargetNode = treeId to nodeKey
                                    }
                                }
                            },
                            onCloseNode = { treeId, nodeKey ->
                                closeNavigationGraphNode(state, treeId, nodeKey)?.let { nextState ->
                                    val nextFocusedTreeId = focusedTreeId?.takeIf { treeId ->
                                        nextState.navigationTrees.any { it.id == treeId }
                                    } ?: nextState.navigationTrees.firstOrNull()?.id
                                    requestFinderState(nextState) {
                                        focusedTreeId = nextFocusedTreeId
                                        focusedDirectoryPath = nextFocusedTreeId?.let { id ->
                                            nextState.navigationTrees.firstOrNull { it.id == id }
                                                ?.graph?.activeKey
                                                ?.let { key -> nextState.navigationTrees.firstOrNull { it.id == id }?.graph?.node(key)?.path }
                                        }
                                        graphRequestedFocusNode = null
                                    }
                                }
                            },
                            onOpenTerminal = { treeId, nodeKey ->
                                openNavigationGraphTerminal(state, treeId, nodeKey)?.let { transition ->
                                    requestFinderState(transition.state) {
                                        focusedTreeId = treeId
                                    }
                                }
                            },
                            onOpenNativeTerminal = ::openNativeTerminal,
                            onToggleSortBar = { treeId, nodeKey ->
                                val nodeKeyPair = treeId to nodeKey
                                graphSortBarNode = if (graphSortBarNode == nodeKeyPair) null else nodeKeyPair
                            },
                            onSortChange = { treeId, nodeKey, sortType ->
                                sortNavigationGraphNode(
                                    state = state,
                                    treeId = treeId,
                                    nodeKey = nodeKey,
                                    sortType = sortType,
                                    pinnedItems = settings.directoryPinnedItems,
                                    loadDirectory = { path ->
                                        loadColumnWithSavedSort(
                                            path,
                                            directoryListingCache,
                                            settings.directorySortPreferences,
                                            settings.directoryPinnedItems
                                        )
                                    }
                                )?.let { transition ->
                                    val preference = DirectorySortPreference(transition.sortType, transition.sortOrder)
                                    val nextPreferences = settings.directorySortPreferences + (transition.path to preference)
                                    if (nextPreferences != settings.directorySortPreferences) {
                                        persistSettings(settings.copy(directorySortPreferences = nextPreferences))
                                    }
                                    requestFinderState(transition.state)
                                }
                            },
                            onKeyboardFocusGained = { treeId, nodeKey, path ->
                                focusedTreeId = treeId
                                focusedDirectoryPath = path
                                graphTargetNode = treeId to nodeKey
                            },
                            onKeyboardFocusRequestConsumed = {
                                graphRequestedFocusNode = null
                                graphRequestedFocusFirstItem = false
                            },
                            onSelectionClick = { item, additive, rangeSelect ->
                                applyGraphSelection(item, additive, rangeSelect)
                            },
                            onRightClick = { item ->
                                applyGraphSelection(item, additive = true, rangeSelect = false)
                            },
                            onSelectAll = { paths ->
                                selectedFiles = selectAllPaths(paths)
                                isActionBarVisible = selectedFiles.isNotEmpty()
                            },
                            onClearSelection = {
                                selectedFiles = emptySet()
                                selectionAnchor = null
                                isActionBarVisible = false
                            },
                            onCollapsedGroupTitlesChange = { path, titles ->
                                val nextGroups = updateCollapsedDirectoryGroups(
                                    settings.collapsedDirectoryGroups,
                                    path,
                                    settings.directorySortPreferences[path]?.sortType?.name ?: SortType.NAME.name,
                                    titles
                                )
                                if (nextGroups != settings.collapsedDirectoryGroups) {
                                    persistSettings(settings.copy(collapsedDirectoryGroups = nextGroups))
                                }
                            },
                            tailContent = { tailTreeId, tailSourceNodeKey, tailColumn ->
                                val tailTreeIndex = state.navigationTrees.indexOfFirst { it.id == tailTreeId }
                                val tailIdentity = NavigationColumnIdentity(
                                    treeId = tailTreeId,
                                    columnKey = columnStableKey(tailColumn)
                                )
                                val closeTail: () -> Unit = {
                                    val projectedState = projectNavigationTreeToNode(
                                        state,
                                        tailTreeId,
                                        tailSourceNodeKey
                                    ) ?: state
                                    val transition = closeColumnAndFollowingDependents(
                                        projectedState,
                                        tailIdentity
                                    )
                                    if (transition != null) {
                                        requestFinderState(transition.state) {
                                            graphRequestedFocusNode = null
                                        }
                                    }
                                }
                                when (tailColumn) {
                                    is ColumnType.Terminal -> {
                                        val session = terminalSessions.visibleSession(activeWorkspaceId, tailIdentity)
                                        if (session != null) {
                                            LocalTerminalColumn(
                                                session = session,
                                                dimensions = dimensions,
                                                shape = MaterialTheme.shapes.medium,
                                                onClose = {
                                                    terminalSessions.discardVisible(activeWorkspaceId, tailIdentity)
                                                    closeTail()
                                                }
                                            )
                                        }
                                    }
                                    is ColumnType.TextEditor -> TextEditorColumn(
                                        path = tailColumn.path,
                                        fileName = tailColumn.fileName,
                                        fileSystemProvider = fileSystemProvider,
                                        isToolBarVisible = false,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        draft = textEditorDrafts[tailColumn.path],
                                        savedMediaProgress = mediaProgress,
                                        onMediaProgressChanged = recordMediaProgress,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onDraftChange = updateTextEditorDraft,
                                        onSaveDraft = saveTextEditorDraft,
                                        onCloseRequest = closeTail,
                                        onHeaderRightClick = {},
                                        onExpandClick = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled
                                    )
                                    is ColumnType.ImagePreview -> ImagePreviewColumn(
                                        imagePath = tailColumn.path,
                                        fileName = tailColumn.fileName,
                                        preloadImagePaths = emptyList(),
                                        isToolBarVisible = false,
                                        isExpanded = false,
                                        isTargetSelected = true,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onHeaderClick = {},
                                        onHeaderRightClick = {},
                                        canNavigatePrevious = false,
                                        canNavigateNext = false,
                                        onNavigatePrevious = {},
                                        onNavigateNext = {},
                                        shouldRequestKeyboardFocus = false,
                                        onKeyboardFocusRequestConsumed = {},
                                        onExpandClick = {},
                                        onCloseRequest = closeTail,
                                        onDeleteRequest = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled,
                                        readImageBytes = { path -> fileSystemProvider.readBytes(path) }
                                    )
                                    is ColumnType.AudioPreview, is ColumnType.VideoPreview -> {
                                        val mediaSession = mediaPlayback.preview(activeWorkspaceId, tailIdentity)
                                        if (mediaSession != null) KiteMediaPreviewColumn(
                                            session = mediaSession,
                                            fileSystemProvider = fileSystemProvider,
                                            autoNextEnabled = settings.audioAutoNextEnabled,
                                            onToggleAutoNext = toggleAudioAutoNext,
                                            isTargetSelected = true,
                                            dimensions = dimensions,
                                            shape = MaterialTheme.shapes.medium,
                                            treeIndex = tailTreeIndex,
                                            onTreeDragChanged = { _, _, _ -> },
                                            canNavigatePrevious = false,
                                            canNavigateNext = false,
                                            onNavigatePrevious = {},
                                            onNavigateNext = {},
                                            shouldRequestKeyboardFocus = false,
                                            onKeyboardFocusRequestConsumed = {},
                                            onHeaderClick = {},
                                            onHeaderRightClick = {},
                                            onExpandClick = {},
                                            onCloseRequest = closeTail,
                                            onDeleteRequest = {},
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.NotesPreview -> NotesPreviewColumn(
                                        path = tailColumn.path,
                                        fileName = tailColumn.fileName,
                                        fileSystemProvider = fileSystemProvider,
                                        isExpanded = false,
                                        isTargetSelected = true,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onHeaderClick = {},
                                        onHeaderRightClick = {},
                                        onExpandClick = {},
                                        onCloseRequest = closeTail,
                                        onShowFiles = {},
                                        shouldRequestKeyboardFocus = false,
                                        onKeyboardFocusRequestConsumed = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled
                                    )
                                    is ColumnType.PdfPreview, is ColumnType.EpubPreview -> PdfPreviewColumn(
                                        path = tailColumn.path,
                                        fileName = getFileName(tailColumn.path),
                                        fileSystemProvider = fileSystemProvider,
                                        isExpanded = false,
                                        isTargetSelected = true,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onHeaderClick = {},
                                        onHeaderRightClick = {},
                                        onExpandClick = {},
                                        onCloseRequest = closeTail,
                                        onDeleteRequest = {},
                                        shouldRequestKeyboardFocus = false,
                                        onKeyboardFocusRequestConsumed = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled,
                                        savedMediaProgress = mediaProgress,
                                        onMediaProgressChanged = recordMediaProgress
                                    )
                                    is ColumnType.SqlitePreview -> SqlitePreviewColumn(
                                        path = tailColumn.path,
                                        fileName = tailColumn.fileName,
                                        isExpanded = false,
                                        isTargetSelected = true,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onHeaderClick = {},
                                        onHeaderRightClick = {},
                                        onExpandClick = {},
                                        onCloseRequest = closeTail,
                                        onDeleteRequest = {},
                                        shouldRequestKeyboardFocus = false,
                                        onKeyboardFocusRequestConsumed = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled,
                                        isEditorTarget = tailColumn.path == activeSqlitePath,
                                        onEditorStateChanged = { nextSqliteState ->
                                            if (nextSqliteState.path in state.columns.map { (it as? ColumnType.SqlitePreview)?.path }) {
                                                sqliteEditorState = nextSqliteState
                                            }
                                        },
                                        editorRequest = sqliteEditorRequest,
                                        onEditorActionHandled = { id ->
                                            if (sqliteEditorRequest?.id == id) sqliteEditorRequest = null
                                        }
                                    )
                                    is ColumnType.StructuredPreview -> StructuredTreePreviewColumn(
                                        format = tailColumn.format,
                                        path = tailColumn.path,
                                        fileName = tailColumn.fileName,
                                        readText = fileSystemProvider::readText,
                                        writeText = fileSystemProvider::writeText,
                                        isExpanded = false,
                                        isTargetSelected = true,
                                        dimensions = dimensions,
                                        shape = MaterialTheme.shapes.medium,
                                        treeIndex = tailTreeIndex,
                                        onTreeDragChanged = { _, _, _ -> },
                                        onHeaderClick = {},
                                        onHeaderRightClick = {},
                                        onExpandClick = {},
                                        onCloseRequest = closeTail,
                                        onDeleteRequest = {},
                                        shouldRequestKeyboardFocus = false,
                                        onKeyboardFocusRequestConsumed = {},
                                        keyboardShortcutsEnabled = fileShortcutsEnabled,
                                        onKeyboardFocusedItemChanged = {},
                                        onOpenStructuredItem = { item, fromKeyboard ->
                                            openStructuredItemTransition(
                                                state = projectNavigationTreeToNode(
                                                    state,
                                                    tailTreeId,
                                                    tailSourceNodeKey
                                                ) ?: state,
                                                sourceIdentity = tailIdentity,
                                                itemPath = item.path,
                                                fromKeyboard = fromKeyboard,
                                                readText = fileSystemProvider::readText
                                            )?.let { transition ->
                                                requestFinderState(transition.state)
                                            }
                                        }
                                    )
                                    else -> Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tailColumn.path,
                                                    modifier = Modifier.weight(1f),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                                IconButton(onClick = closeTail) {
                                                    Icon(
                                                        Icons.Filled.Close,
                                                        contentDescription = "Close preview"
                                                    )
                                                }
                                            }
                                            HorizontalDivider()
                                            Box(
                                                modifier = Modifier.fillMaxSize().padding(16.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Preview keeps this branch open",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                        }
                        )
                    } else {
                    val displayColumns = finderColumnPresentations(
                        state,
                        keyboardFolderPreviewTarget,
                        keyboardFilePreviewTarget,
                        keyboardFolderPreviewData,
                        keyboardStructuredPreviewTarget
                    )
                    displayColumns.forEachIndexed { displayIndex, displayColumn ->
                        val columnIndex = displayColumn.stateColumnIndex
                        val column = displayColumn.column
                        val isFolderPreview = displayColumn.isFolderPreview
                        val isFilePreview = displayColumn.isFilePreview
                        val isFolderPreviewLoading = isFolderPreview &&
                            keyboardFolderPreviewData?.target != keyboardFolderPreviewTarget
                        val isStructuredPreview = displayColumn.isStructuredPreview
                        val isKeyboardPreview = isFolderPreview || isFilePreview || isStructuredPreview
                        val isPreviewColumn = column is ColumnType.ImagePreview ||
                            column is ColumnType.AudioPreview ||
                            column is ColumnType.VideoPreview ||
                            column is ColumnType.TextEditor ||
                            column is ColumnType.PdfPreview || column is ColumnType.EpubPreview ||
                            column is ColumnType.SqlitePreview || column is ColumnType.StructuredPreview ||
                            column is ColumnType.NotesPreview
                        val stableColumnIdentity = if (isKeyboardPreview) null
                            else navigationColumnIdentityForColumn(state, columnIndex)
                        val stableColumnLocation = navigationTreeColumnLocation(state, stableColumnIdentity)
                        val treeIndex = state.navigationTreeIndexOfColumn(columnIndex) ?: -1
                        val startsTree = !isKeyboardPreview && state.isNavigationTreeRootColumn(columnIndex)
                        val endsTree = displayIndex == displayColumns.lastIndex ||
                            displayColumns.getOrNull(displayIndex + 1)?.let { next ->
                                !next.isFolderPreview && !next.isFilePreview && !next.isStructuredPreview &&
                                    state.isNavigationTreeRootColumn(next.stateColumnIndex)
                            } == true
                        val columnShape: Shape = RoundedCornerShape(
                            topStart = if (startsTree) columnCornerRadius else 0.dp,
                            bottomStart = if (startsTree) columnCornerRadius else 0.dp,
                            topEnd = if (endsTree) columnCornerRadius else 0.dp,
                            bottomEnd = if (endsTree) columnCornerRadius else 0.dp
                        )
                        if (displayIndex > 0 && startsTree) {
                            Spacer(Modifier.width(treeGap))
                        }

                        // Generate unique key for each column based on its content
                        val columnKey = when {
                            isFolderPreview -> keyboardFolderPreviewTarget?.sourceColumnIdentity?.let { identity ->
                                "tree_${identity.treeId}_${columnStableKey(column)}"
                            } ?: "folder_peek_${columnIndex}_${column.path}"
                            isFilePreview -> "file_peek_$columnIndex"
                            isStructuredPreview -> keyboardStructuredPreviewTarget?.sourceColumnIdentity?.let { identity ->
                                "tree_${identity.treeId}_${columnStableKey(column)}"
                            } ?: "structured_peek_${columnIndex}_${column.path}"
                            else -> stableColumnIdentity?.let { identity ->
                                "tree_${identity.treeId}_${identity.columnKey}"
                            } ?: columnStableKey(column)
                        }
                        val isExpandedColumn = !isKeyboardPreview && expandedColumnIndex == columnIndex
                        val mediaNavigation = stableColumnIdentity?.let { mediaPreviewNavigation(state, it) }
                        val togglePreviewExpansion: () -> Unit = {
                            if (isExpandedColumn) {
                                expandedPreviewIdentity = null
                                restoreFavoritesAfterPreview()
                            } else {
                                expandedPreviewIdentity = expandedPreviewIdentityForColumn(state, columnIndex)
                                if (expandedPreviewIdentity != null) collapseFavoritesForPreview()
                            }
                        }
                        val closePreviewColumn: () -> Unit = {
                            val transition = stableColumnIdentity?.let { closeColumnAndFollowingDependents(state, it) }
                            if (transition != null) {
                                val nextState = transition.state
                                val removedDirtyEditors = dirtyEditorPathsRemoved(
                                    currentEditorPaths = state.columns
                                        .filterIsInstance<ColumnType.TextEditor>()
                                        .map { it.path },
                                    nextEditorPaths = nextState.columns
                                        .filterIsInstance<ColumnType.TextEditor>()
                                        .map { it.path },
                                    dirtyEditorPaths = textEditorDrafts
                                        .filterValues { it.isDirty }
                                        .keys
                                )
                                val directoryIdentity = previewDirectoryColumnIdentity(state, stableColumnIdentity)
                                requestDirtyEditorDecision(removedDirtyEditors) {
                                    val focusIdentity: NavigationColumnIdentity? = directoryIdentity?.let {
                                        target: NavigationColumnIdentity ->
                                        if (navigationTreeColumnLocation(nextState, target) != null) target else null
                                    }
                                    if (focusIdentity != null) {
                                        requestedKeyboardFocusIdentity = focusIdentity
                                        requestedKeyboardFocusFirstItem = false
                                        requestedPreviewCloseScrollIdentity = focusIdentity
                                    }
                                    mediaPlayback.discardPreview(activeWorkspaceId, stableColumnIdentity)
                                    applyFinderState(nextState)
                                }
                            }
                        }
                        val navigateMedia: (String?) -> Unit = { targetPath ->
                            if (targetPath != null) {
                                val nextState = stableColumnIdentity?.let { navigateMediaPreview(state, it, targetPath) }
                                if (stableColumnIdentity != null && nextState != null) {
                                    val nextTree = nextState.navigationTrees.firstOrNull { it.id == stableColumnIdentity.treeId }
                                    val nextPreview = nextTree?.columns?.firstOrNull { column ->
                                        column.path == targetPath &&
                                            (column is ColumnType.ImagePreview || column is ColumnType.AudioPreview || column is ColumnType.VideoPreview)
                                    }
                                    val nextPreviewIdentity = nextPreview?.let { column ->
                                        navigationColumnIdentityForKey(
                                            nextState,
                                            stableColumnIdentity.treeId,
                                            columnStableKey(column)
                                        )
                                    }
                                    if (expandedPreviewIdentity == stableColumnIdentity) {
                                        if (nextPreview is ColumnType.ImagePreview && nextPreviewIdentity != null) {
                                            expandedPreviewIdentity = nextPreviewIdentity
                                        } else {
                                            expandedPreviewIdentity = null
                                            restoreFavoritesAfterPreview()
                                        }
                                    }
                                    requestFinderState(nextState) {
                                        mediaPlayback.discardPreview(activeWorkspaceId, stableColumnIdentity)
                                        requestedKeyboardFocusPreviewIdentity = nextPreviewIdentity
                                    }
                                }
                            }
                        }

                        // peek previews borrow the source column identity so strips never vanish
                        val resizeHandleIdentity = when {
                            isFolderPreview -> keyboardFolderPreviewTarget?.sourceColumnIdentity
                            isFilePreview -> keyboardFilePreviewTarget?.sourceColumnIdentity
                            isStructuredPreview -> keyboardStructuredPreviewTarget?.sourceColumnIdentity
                            else -> stableColumnIdentity
                        }
                        // key by column position so duplicate folders never share a strip
                        val scrollIndicatorKey = "col_$columnIndex"
                        // edge strips live inside each column so rounded edges stay intact
                        val canShowColumnResizeStrip = resizeHandleIdentity != null &&
                            !isExpandedColumn
                        val resizeColumnAtEdge: (Float, Boolean) -> Unit = { deltaWidthDp, shiftPressed ->
                            if (displayIndex == displayColumns.lastIndex &&
                                isPreviewColumn &&
                                stableColumnIdentity != null
                            ) {
                                val key = navigationColumnWidthKey(stableColumnIdentity)
                                val currentWidth = columnWidthOverrides[key]
                                    ?: defaultColumnWidth(columnIndex).value
                                val nextWidth = (currentWidth + deltaWidthDp)
                                    .coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)
                                if (nextWidth != currentWidth) {
                                    if (shiftPressed) {
                                        resizeColumns(
                                            sourceIdentity = stableColumnIdentity,
                                            sourceColumnIndex = columnIndex,
                                            deltaWidthDp = deltaWidthDp,
                                            shiftPressed = true
                                        )
                                    } else {
                                        columnWidthOverrides = columnWidthOverrides + (key to nextWidth)
                                        coroutineScope.launch {
                                            withFrameNanos { }
                                            scrollState.scrollTo(
                                                scrollState.value +
                                                    with(density) { (nextWidth - currentWidth).dp.toPx() }.toInt()
                                            )
                                        }
                                    }
                                }
                            } else {
                                resizeHandleIdentity?.let { identity ->
                                    resizeColumns(
                                        sourceIdentity = identity,
                                        sourceColumnIndex = columnIndex,
                                        deltaWidthDp = deltaWidthDp,
                                        shiftPressed = shiftPressed
                                    )
                                }
                            }
                        }

                        key(columnKey) {
                            val storedWidth = stableColumnIdentity?.let { identity ->
                                columnWidthOverrides[navigationColumnWidthKey(identity)]
                            }?.let(::normalizedColumnWidth)
                            val targetWidth = if (isExpandedColumn) {
                                expandedWidth
                            } else {
                                storedWidth?.dp ?: defaultColumnWidth(columnIndex)
                            }
                            val isResizingThisColumn = resizingColumnIdentity == stableColumnIdentity
                            val animatedWidth by animateDpAsState(
                                targetValue = targetWidth,
                                animationSpec = if (isResizingThisColumn) snap() else tween(300)
                            )

                            val columnModifier = Modifier
                                .width(animatedWidth)
                                .fillMaxHeight()
                                .padding(vertical = columnPadding)
                                .then(
                                    if (stableColumnIdentity == null) {
                                        Modifier
                                    } else {
                                        Modifier.pointerInput(stableColumnIdentity) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    if (event.type == PointerEventType.Press &&
                                                        event.buttons.isTertiaryPressed
                                                    ) {
                                                        var tertiaryDown = true
                                                        while (tertiaryDown) {
                                                            val next = awaitPointerEvent()
                                                            tertiaryDown = next.buttons.isTertiaryPressed
                                                        }
                                                        toggleColumnCollapse(stableColumnIdentity)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )

                            Box(modifier = columnModifier) {
                                if (isFilePreview) {
                                    displayColumn.filePreviewItem?.let { item ->
                                        KeyboardFilePreviewColumn(
                                            item = item,
                                            sourceColumnIndex = columnIndex,
                                            fileSystemProvider = fileSystemProvider,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                    val previewTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity
                                    val previewFocusIdentity = navigationColumnIdentityForColumn(state, columnIndex)
                                    val previewFocusRequested = requestedKeyboardFocusPreviewIdentity == previewFocusIdentity
                                    val togglePreviewTarget = {
                                        selectedTargetColumnIdentity = if (previewTargetSelected) null else stableColumnIdentity
                                    }
                                    val activatePreviewColumn: () -> Unit = {
                                        stableColumnIdentity?.let { identity ->
                                            activateColumn(identity, getParentPath(column.path))
                                        }
                                    }
                                    val deletePreviewColumn = { requestDeletePaths(listOf(column.path)) }
                                    val consumePreviewFocus = {
                                        if (requestedKeyboardFocusPreviewIdentity == previewFocusIdentity) {
                                            requestedKeyboardFocusPreviewIdentity = null
                                        }
                                    }
                                    val consumeReaderFocus = {
                                        if (requestedKeyboardFocusPreviewIdentity == previewFocusIdentity) {
                                            requestedKeyboardFocusPreviewIdentity = null
                                            requestedKeyboardFocusReaderStage = null
                                        }
                                    }

                                    when (column) {
                                    is ColumnType.Directory -> {
                                        val loadDirectory: (String) -> ColumnData = { path ->
                                            val previewTarget = keyboardFolderPreviewTarget
                                            val previewData = keyboardFolderPreviewData
                                                ?.takeIf { it.target == previewTarget }
                                                ?.columnData
                                            val expectedSourceIdentity = if (isFolderPreview) {
                                                previewTarget?.sourceColumnIdentity
                                            } else {
                                                stableColumnIdentity
                                            }
                                            val loadedData = if (previewTarget != null && previewTarget.folderPath == path &&
                                                previewTarget.sourceColumnIdentity == expectedSourceIdentity &&
                                                previewData != null
                                            ) {
                                                previewData
                                            } else {
                                                loadColumnWithSavedSort(
                                                    path,
                                                    directoryListingCache,
                                                    settings.directorySortPreferences,
                                                    settings.directoryPinnedItems
                                                )
                                            }
                                            if (column.data.sortType == SortType.SIZE &&
                                                column.data.sortOrder != SortOrder.NONE
                                            ) {
                                                val inheritedPreference = DirectorySortPreference(
                                                    SortType.SIZE,
                                                    column.data.sortOrder
                                                )
                                                if (settings.directorySortPreferences[path] != inheritedPreference) {
                                                    persistSettings(
                                                        settings.copy(
                                                            directorySortPreferences = settings.directorySortPreferences +
                                                                (path to inheritedPreference)
                                                        )
                                                    )
                                                }
                                                loadedData.copy(
                                                    sortType = inheritedPreference.sortType,
                                                    sortOrder = inheritedPreference.sortOrder,
                                                    items = withPinnedItemsFirst(
                                                        sortItems(
                                                            loadedData.items,
                                                            inheritedPreference.sortType,
                                                            inheritedPreference.sortOrder
                                                        ),
                                                        settings.directoryPinnedItems[path].orEmpty()
                                                    )
                                                )
                                            } else {
                                                loadedData
                                            }
                                        }
                                        val openFolderPreview: () -> Pair<KeyboardFolderPreviewTarget, OpenNavigationItemTransition>? = {
                                            if (isFolderPreviewLoading) {
                                                null
                                            } else {
                                                val target = keyboardFolderPreviewTarget
                                                val identity = target?.sourceColumnIdentity
                                                val transition = if (target != null && identity != null) {
                                                    openNavigationItemTransition(
                                                        state = state,
                                                        sourceIdentity = identity,
                                                        itemPath = target.folderPath,
                                                        fromKeyboard = false,
                                                        loadDirectory = loadDirectory
                                                    )
                                                } else {
                                                    null
                                                }
                                                if (target != null && transition != null) target to transition else null
                                            }
                                        }
                                        fun applyItemSelection(
                                            fileItem: FileSystemItem,
                                            additive: Boolean,
                                            rangeSelect: Boolean
                                        ) {
                                            if (isFolderPreviewLoading) return
                                            val currentData = if (isFolderPreview) column.data else stableColumnLocation?.let { location ->
                                                state.navigationTrees[location.treeIndex].columns
                                                    .getOrNull(location.columnIndex) as? ColumnType.Directory
                                            }?.data
                                            if (currentData == null) return
                                            val update = applySelectionGesture(
                                                currentPaths = selectedFiles,
                                                anchor = selectionAnchor,
                                                directoryPath = currentData.path,
                                                targetPath = fileItem.path,
                                                orderedPaths = currentData.items.map { it.path },
                                                additive = additive,
                                                rangeSelect = rangeSelect
                                            )
                                            selectedFiles = update.selectedPaths
                                            selectionAnchor = update.anchor
                                            isActionBarVisible = selectedFiles.isNotEmpty()
                                        }

                                        fun copiedColumnWidths(
                                            sourceTree: NavigationTreeState,
                                            sourceColumnIndex: Int,
                                            duplicate: NavigationTreeDuplicateTransition
                                        ): Map<String, Float> = sourceTree.columns.withIndex().mapNotNull { (index, copiedColumn) ->
                                            val width = columnWidthOverrides[
                                                navigationColumnWidthKey(sourceTree.id, columnStableKey(copiedColumn))
                                            ] ?: return@mapNotNull null
                                            val nextTreeId = if (index <= sourceColumnIndex) {
                                                duplicate.sourceTreeId
                                            } else {
                                                duplicate.duplicateTreeId
                                            }
                                            navigationColumnWidthKey(nextTreeId, columnStableKey(copiedColumn)) to width
                                        }.toMap()

                                        DirectoryColumn(
                                            columnData = column.data,
                                            fileSystemProvider = fileSystemProvider,
                                            cachedRecursiveDirectorySizes = recursiveDirectorySizeCache,
                                            onRecursiveDirectorySizesCalculated = { calculatedSizes ->
                                                recursiveDirectorySizeCache = recursiveDirectorySizeCache + calculatedSizes
                                            },
                                            columnTitle = fileSystemProvider.displayNameWithHomeAlias(column.data.path),
                                            selectedIndex = stableColumnLocation?.let { location ->
                                                state.navigationTrees[location.treeIndex].selectedIndices
                                                    .getOrNull(location.columnIndex)
                                            } ?: -1,
                                            selectedFiles = selectedFiles,
                                            revealItemPath = pathReveal?.takeIf { it.first == stableColumnIdentity }?.second,
                                            onRevealItemConsumed = { pathReveal = null },
                                            isSelectionSuppressed = suppressedDirectorySelectionPath == column.data.path,
                                            isSortBarVisible = if (isFolderPreview) {
                                                keyboardFolderPreviewSortBarVisible
                                            } else {
                                                sortBarVisibleColumnIdentity == stableColumnIdentity
                                            },
                                            isTargetSelected = !isFolderPreview &&
                                                selectedTargetColumnIdentity == stableColumnIdentity,
                                            canCloseTree = startsTree && state.navigationTrees.size > 1,
                                            isNotesPreviewAvailable = !isFolderPreview && isNotesFolder(column.data.items),
                                            onShowNotesPreview = {
                                                val identity = stableColumnIdentity ?: return@DirectoryColumn
                                                val replacement = ColumnType.NotesPreview(
                                                    column.path,
                                                    getFileName(column.path)
                                                )
                                                val nextState = replaceNavigationTreeFromColumn(
                                                    state = state,
                                                    identity = identity,
                                                    replacementColumns = listOf(replacement),
                                                    replacementSelectedIndices = listOf(-1)
                                                ) ?: return@DirectoryColumn
                                                val replacementIndex = navigationColumnIndex(state, identity) ?: -1
                                                val replacementIdentity = navigationColumnIdentityForColumn(
                                                    nextState,
                                                    replacementIndex
                                                )
                                                val nextExpandedIdentity = expandedPreviewIdentity?.takeIf { expanded ->
                                                    navigationTreeColumnLocation(nextState, expanded) != null
                                                }
                                                requestFinderState(nextState) {
                                                    expandedPreviewIdentity = nextExpandedIdentity
                                                    if (nextExpandedIdentity == null) {
                                                        restoreFavoritesAfterPreview()
                                                    }
                                                    focusedDirectoryPath = getParentPath(column.path)
                                                    focusedTreeId = identity.treeId
                                                    requestedKeyboardFocusPreviewIdentity = replacementIdentity
                                                }
                                            },
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            onOpenNativeTerminal = {
                                                openNativeTerminal(column.data.path)
                                            },
                                            onItemDoubleClick = { fileItem ->
                                                if (isMacApplication(fileItem) || !fileItem.isDirectory) {
                                                    openFileInDefaultApp(fileItem.path)
                                                }
                                            },
                                            onOpenTerminal = {
                                                if (isFolderPreview) {
                                                    val (target, opened) = openFolderPreview()
                                                        ?: return@DirectoryColumn
                                                    val identity = opened.openedColumnIdentity
                                                        ?: return@DirectoryColumn
                                                    val terminal = openTerminalNavigationTransition(opened.state, identity)
                                                        ?: return@DirectoryColumn
                                                    requestFinderState(terminal.state) {
                                                        if (keyboardFolderPreviewTarget == target) {
                                                            keyboardFolderPreviewTarget = null
                                                        }
                                                    }
                                                    return@DirectoryColumn
                                                }
                                                val identity = stableColumnIdentity ?: return@DirectoryColumn
                                                openTerminalNavigationTransition(state, identity)
                                                    ?.state
                                                    ?.let(::requestFinderState)
                                            },
                                            onCloseColumn = {
                                                val identity = stableColumnIdentity ?: return@DirectoryColumn
                                                val nextState = closeColumnAndFollowingDependents(state, identity)?.state
                                                    ?: return@DirectoryColumn
                                                val removedTreeId = state.navigationTrees.getOrNull(treeIndex)?.id
                                                val removingFocusedTree = startsTree && focusedTreeId == removedTreeId
                                                val nextFocusedTreeId = when {
                                                    !startsTree -> focusedTreeId
                                                    removingFocusedTree -> nextState.navigationTrees
                                                        .getOrNull(treeIndex.coerceAtMost(nextState.navigationTrees.lastIndex))
                                                        ?.id
                                                    else -> focusedTreeId?.takeIf { treeId ->
                                                        nextState.navigationTrees.any { it.id == treeId }
                                                    }
                                                }
                                                val nextFocusedDirectoryPath = if (removingFocusedTree) {
                                                    nextFocusedTreeId?.let { treeId ->
                                                        nextState.navigationTrees.firstOrNull { it.id == treeId }
                                                            ?.columns
                                                            ?.let { activeDirectoryPath(it, null) }
                                                    }
                                                } else {
                                                    focusedDirectoryPath
                                                }
                                                requestFinderState(
                                                    nextState
                                                ) {
                                                    focusedTreeId = nextFocusedTreeId
                                                    focusedDirectoryPath = nextFocusedDirectoryPath
                                                }
                                            },
                                            shouldRequestKeyboardFocus = !isFolderPreview &&
                                                requestedKeyboardFocusIdentity == stableColumnIdentity,
                                            requestFirstItemKeyboardFocus =
                                                !isFolderPreview && requestedKeyboardFocusIdentity == stableColumnIdentity &&
                                                    requestedKeyboardFocusFirstItem,
                                            onKeyboardFocusRequestConsumed = {
                                                if (!isFolderPreview && requestedKeyboardFocusIdentity == stableColumnIdentity) {
                                                    requestedKeyboardFocusIdentity = null
                                                    requestedKeyboardFocusFirstItem = false
                                                }
                                            },
                                            onKeyboardFocusGained = {
                                                if (!isFolderPreview) {
                                                    focusedDirectoryPath = column.data.path
                                                    focusedTreeId = state.navigationTrees.getOrNull(treeIndex)?.id
                                                    if (suppressedDirectorySelectionPath == column.data.path) {
                                                        suppressedDirectorySelectionPath = null
                                                    }
                                                }
                                            },
                                            onKeyboardFocusLeft = {
                                                if (!isFolderPreview && focusedDirectoryPath != column.data.path) {
                                                    suppressedDirectorySelectionPath = column.data.path
                                                }
                                            },
                                            onKeyboardNavigateRight = { fileItem ->
                                                val identity = stableColumnIdentity ?: return@DirectoryColumn false
                                                val location = navigationTreeColumnLocation(state, identity)
                                                    ?: return@DirectoryColumn false
                                                val preview = state.navigationTrees.getOrNull(location.treeIndex)
                                                    ?.columns
                                                    ?.getOrNull(location.columnIndex + 1)
                                                val isReaderFile = isPdfFile(fileItem) || isEpubFile(fileItem) || FileTypeRegistry.isReaderDocument(fileItem.path)
                                                if (isReaderFile && preview?.path == fileItem.path) {
                                                    requestedKeyboardFocusReaderStage = ReaderFocusStage.OUTLINE
                                                    requestedKeyboardFocusPreviewIdentity = navigationColumnIdentityForColumn(
                                                        state,
                                                        location.columnIndex + 1
                                                    )
                                                    true
                                                } else {
                                                    false
                                                }
                                            },
                                            onKeyboardFocusedItemChanged = { item ->
                                                if (!isFolderPreview) {
                                                    val sourceIdentity = navigationColumnIdentityForColumn(state, columnIndex)
                                                    // already open preview wins over transient keyboard preview
                                                    val nextColumn = sourceIdentity
                                                        ?.let { identity -> navigationTreeColumnLocation(state, identity) }
                                                        ?.let { location ->
                                                            state.navigationTrees.getOrNull(location.treeIndex)
                                                                ?.columns?.getOrNull(location.columnIndex + 1)
                                                        }
                                                    val nextColumnShowsItem = nextColumn != null &&
                                                        item != null && nextColumn.path == item.path
                                                    keyboardFolderPreviewTarget = item
                                                        ?.takeIf { it.isDirectory && !nextColumnShowsItem }
                                                        ?.let { folder ->
                                                            sourceIdentity?.let { identity ->
                                                                KeyboardFolderPreviewTarget(
                                                                    folderPath = folder.path,
                                                                    sourceColumnIdentity = identity
                                                                )
                                                            }
                                                        }
                                                    keyboardFilePreviewTarget = item
                                                        ?.takeIf { !it.isDirectory && !nextColumnShowsItem }
                                                        ?.let { file ->
                                                            sourceIdentity?.let { identity ->
                                                                KeyboardFilePreviewTarget(
                                                                    filePath = file.path,
                                                                    sourceColumnIdentity = identity
                                                                )
                                                            }
                                                        }
                                                }
                                            },
                                            fileShortcutsEnabled = fileShortcutsEnabled && !isFolderPreviewLoading,
                                            onFileShortcut = handleFileShortcut,
                                            onTreeShortcut = onTreeShortcut,
                                            treeIndex = treeIndex,
                                            isTreeRoot = startsTree,
                                            onTreeColumnCenter = { treeIndex, centerX ->
                                                if (treeColumnCenters[treeIndex] != centerX) {
                                                    treeColumnCenters = treeColumnCenters + (treeIndex to centerX)
                                                }
                                            },
                                            onTreeDragChanged = if (isFolderPreview) {
                                                { _, _, _ -> }
                                            } else {
                                                onTreeDragChanged
                                            },
                                            onItemClick = { _, fileItem, fromKeyboard ->
                                                if (isFolderPreviewLoading) return@DirectoryColumn
                                                val identity = if (isFolderPreview) {
                                                    keyboardFolderPreviewTarget?.sourceColumnIdentity
                                                } else {
                                                    stableColumnIdentity
                                                } ?: return@DirectoryColumn
                                                val transition = if (isFolderPreview) {
                                                    val previewTarget = keyboardFolderPreviewTarget
                                                        ?: return@DirectoryColumn
                                                    val openedPreviewFolder = openNavigationItemTransition(
                                                        state = state,
                                                        sourceIdentity = identity,
                                                        itemPath = previewTarget.folderPath,
                                                        fromKeyboard = false,
                                                        loadDirectory = loadDirectory
                                                    ) ?: return@DirectoryColumn
                                                    val previewIdentity = openedPreviewFolder.openedColumnIdentity
                                                        ?: return@DirectoryColumn
                                                    openNavigationItemTransition(
                                                        state = openedPreviewFolder.state,
                                                        sourceIdentity = previewIdentity,
                                                        itemPath = fileItem.path,
                                                        fromKeyboard = fromKeyboard,
                                                        loadDirectory = loadDirectory
                                                    )
                                                } else {
                                                    openNavigationItemTransition(
                                                        state = state,
                                                        sourceIdentity = identity,
                                                        itemPath = fileItem.path,
                                                        fromKeyboard = fromKeyboard,
                                                        loadDirectory = loadDirectory
                                                    )
                                                } ?: return@DirectoryColumn

                                                selectionAnchor = SelectionAnchor(
                                                    transition.sourceDirectoryPath,
                                                    transition.item.path
                                                )
                                                requestFinderState(transition.state) {
                                                    if (keyboardFolderPreviewTarget?.sourceColumnIdentity == identity) {
                                                        if (isFolderPreview && keyboardFolderPreviewSortBarVisible) {
                                                            transition.openedColumnIdentity?.let { openedIdentity ->
                                                                sortBarVisibleColumnIdentity = openedIdentity
                                                            }
                                                        }
                                                        keyboardFolderPreviewTarget = null
                                                    }
                                                    if (keyboardFilePreviewTarget?.sourceColumnIdentity == identity) {
                                                        keyboardFilePreviewTarget = null
                                                    }
                                                    if (!isFolderPreview) {
                                                        focusedDirectoryPath = if (transition.item.isDirectory) {
                                                            transition.item.path
                                                        } else {
                                                            transition.sourceDirectoryPath
                                                        }
                                                    }
                                                    focusedTreeId = identity.treeId
                                                    if (transition.shouldFocusOpenedDirectory) {
                                                        transition.openedColumnIdentity?.let { focusIdentity ->
                                                            requestedKeyboardFocusIdentity = focusIdentity
                                                            requestedKeyboardFocusFirstItem = true
                                                        }
                                                    }
                                                    if (transition.shouldFocusOpenedPreview) {
                                                        requestedKeyboardFocusPreviewIdentity =
                                                            transition.openedColumnIdentity
                                                        if (isPdfFile(transition.item) || isEpubFile(transition.item) || FileTypeRegistry.isReaderDocument(transition.item.path)) {
                                                            requestedKeyboardFocusReaderStage = ReaderFocusStage.OUTLINE
                                                        }
                                                    }
                                                }
                                            },
                                            onItemSelectionClick = { fileItem, additive, rangeSelect ->
                                                applyItemSelection(fileItem, additive, rangeSelect)
                                            },
                                            onItemMiddleClick = { fileItem ->
                                                if (fileItem.isDirectory) openDirectory(fileItem.path, true)
                                            },
                                            onItemRightClick = { fileItem ->
                                                applyItemSelection(fileItem, additive = true, rangeSelect = false)
                                            },
                                            onActivateDirectory = {
                                                stableColumnIdentity?.let { identity ->
                                                    selectedTargetColumnIdentity = null
                                                    focusedDirectoryPath = column.data.path
                                                    focusedTreeId = identity.treeId
                                                    sortBarVisibleColumnIdentity = null
                                                    imageToolBarVisibleColumnIdentity = null
                                                    textEditorToolBarVisibleColumnIdentity = null
                                                }
                                            },
                                            onSelectAllItems = { paths ->
                                                if (!isFolderPreviewLoading) {
                                                    selectedFiles = selectAllPaths(paths)
                                                    isActionBarVisible = selectedFiles.isNotEmpty()
                                                }
                                            },
                                            onClearSelection = {
                                                selectedFiles = emptySet()
                                                selectionAnchor = null
                                                isActionBarVisible = false
                                            },
                                            onHeaderClick = {
                                                if (isFolderPreview) {
                                                    val (target, opened) = openFolderPreview()
                                                        ?: return@DirectoryColumn
                                                    val identity = opened.openedColumnIdentity
                                                        ?: return@DirectoryColumn
                                                    requestFinderState(opened.state) {
                                                        if (keyboardFolderPreviewTarget == target) {
                                                            selectedTargetColumnIdentity = identity
                                                            keyboardFolderPreviewTarget = null
                                                        }
                                                    }
                                                } else {
                                                    selectedTargetColumnIdentity = if (selectedTargetColumnIdentity == stableColumnIdentity) {
                                                        null
                                                    } else {
                                                        stableColumnIdentity
                                                    }
                                                }
                                            },
                                            onHeaderRightClick = {
                                                if (isFolderPreview) {
                                                    keyboardFolderPreviewSortBarVisible = !keyboardFolderPreviewSortBarVisible
                                                } else {
                                                    stableColumnIdentity?.let { identity ->
                                                        val showSortBar = sortBarVisibleColumnIdentity != identity
                                                        activateColumn(identity, column.data.path)
                                                        sortBarVisibleColumnIdentity = identity.takeIf { showSortBar }
                                                    }
                                                }
                                            },
                                            onCopyColumn = { placement ->
                                                if (isFolderPreview) {
                                                    val (target, opened) = openFolderPreview()
                                                        ?: return@DirectoryColumn
                                                    val identity = opened.openedColumnIdentity
                                                        ?: return@DirectoryColumn
                                                    val location = navigationTreeColumnLocation(opened.state, identity)
                                                        ?: return@DirectoryColumn
                                                    val sourceTree = opened.state.navigationTrees[location.treeIndex]
                                                    val duplicate = duplicateNavigationTreeFromColumn(
                                                        opened.state,
                                                        identity,
                                                        placement
                                                    ) ?: return@DirectoryColumn
                                                    val copiedWidths = copiedColumnWidths(
                                                        sourceTree,
                                                        location.columnIndex,
                                                        duplicate
                                                    )
                                                    if (copiedWidths.isNotEmpty()) {
                                                        columnWidthOverrides = columnWidthOverrides + copiedWidths
                                                    }
                                                    requestFinderState(duplicate.state) {
                                                        if (keyboardFolderPreviewTarget == target) {
                                                            keyboardFolderPreviewTarget = null
                                                        }
                                                    }
                                                    return@DirectoryColumn
                                                }
                                                stableColumnIdentity?.let { identity ->
                                                    val location = navigationTreeColumnLocation(state, identity)
                                                        ?: return@DirectoryColumn
                                                    val sourceTree = state.navigationTrees[location.treeIndex]
                                                    val duplicate = duplicateNavigationTreeFromColumn(state, identity, placement)
                                                        ?: return@DirectoryColumn
                                                    val copiedWidths = copiedColumnWidths(
                                                        sourceTree,
                                                        location.columnIndex,
                                                        duplicate
                                                    )
                                                    if (copiedWidths.isNotEmpty()) {
                                                        columnWidthOverrides = columnWidthOverrides + copiedWidths
                                                    }
                                                    requestFinderState(duplicate.state)
                                                }
                                            },
                                            collapsedGroupTitles = settings.collapsedDirectoryGroups[column.data.path]
                                                .orEmpty()[column.data.sortType.name].orEmpty().toSet(),
                                            pinnedItemPaths = settings.directoryPinnedItems[column.data.path]
                                                .orEmpty().toSet(),
                                            onCollapsedGroupTitlesChange = { titles ->
                                                if (!isFolderPreviewLoading) {
                                                    val nextGroups = updateCollapsedDirectoryGroups(
                                                        settings.collapsedDirectoryGroups,
                                                        column.data.path,
                                                        column.data.sortType.name,
                                                        titles
                                                    )
                                                    if (nextGroups != settings.collapsedDirectoryGroups) {
                                                        persistSettings(settings.copy(collapsedDirectoryGroups = nextGroups))
                                                    }
                                                }
                                            },
                                            onSortChange = { sortType ->
                                                if (isFolderPreviewLoading) return@DirectoryColumn
                                                if (isFolderPreview) {
                                                    val sortOrder = if (column.data.sortType == sortType) {
                                                        when (column.data.sortOrder) {
                                                            SortOrder.NONE -> initialDirectorySortOrder(sortType)
                                                            SortOrder.ASCENDING -> SortOrder.DESCENDING
                                                            SortOrder.DESCENDING -> SortOrder.ASCENDING
                                                        }
                                                    } else {
                                                        initialDirectorySortOrder(sortType)
                                                    }
                                                    val sortedData = column.data.copy(
                                                        sortType = sortType,
                                                        sortOrder = sortOrder,
                                                        items = withPinnedItemsFirst(
                                                            sortItems(column.data.items, sortType, sortOrder),
                                                            settings.directoryPinnedItems[column.data.path].orEmpty()
                                                        )
                                                    )
                                                    keyboardFolderPreviewTarget?.let { target ->
                                                        keyboardFolderPreviewData = KeyboardFolderPreviewContent(target, sortedData)
                                                    }
                                                    val nextSortPreferences = settings.directorySortPreferences +
                                                        (column.data.path to DirectorySortPreference(sortType, sortOrder))
                                                    if (nextSortPreferences != settings.directorySortPreferences) {
                                                        persistSettings(settings.copy(directorySortPreferences = nextSortPreferences))
                                                    }
                                                } else {
                                                    val identity = stableColumnIdentity ?: return@DirectoryColumn
                                                    val transition = sortDirectoryNavigationTransition(
                                                        state = state,
                                                        identity = identity,
                                                        sortType = sortType,
                                                        pinnedItems = settings.directoryPinnedItems,
                                                        loadDirectory = loadDirectory
                                                    ) ?: return@DirectoryColumn
                                                    val baseSortPreferences = settings.directorySortPreferences +
                                                        (transition.path to DirectorySortPreference(transition.sortType, transition.sortOrder))
                                                    val selectedChildDirectory = navigationColumnIndex(transition.state, identity)
                                                        ?.let { transition.state.columns.getOrNull(it + 1) as? ColumnType.Directory }
                                                    val nextSortPreferences = if (sortType == SortType.SIZE &&
                                                        selectedChildDirectory != null
                                                    ) {
                                                        baseSortPreferences + (
                                                            selectedChildDirectory.path to
                                                                DirectorySortPreference(sortType, transition.sortOrder)
                                                            )
                                                    } else {
                                                        baseSortPreferences
                                                    }
                                                    if (nextSortPreferences != settings.directorySortPreferences) {
                                                        persistSettings(settings.copy(directorySortPreferences = nextSortPreferences))
                                                    }
                                                    requestFinderState(transition.state)
                                                }
                                            },
                                            onScrollHorizontally = { scrollDelta ->
                                                coroutineScope.launch {
                                                    val newPosition = (scrollState.value - scrollDelta * 50f).coerceIn(0f, scrollState.maxValue.toFloat())
                                                    scrollState.animateScrollTo(newPosition.toInt())
                                                }
                                            },
                                            onDragHorizontally = { deltaX ->
                                                scrollState.dispatchRawDelta(-deltaX)
                                            },
                                            onDragReleased = { pointerVelocity ->
                                                val velocity = (-pointerVelocity).coerceIn(-12000f, 12000f)
                                                if (kotlin.math.abs(velocity) > 500f) {
                                                    coroutineScope.launch {
                                                        var lastValue = 0f
                                                        val state = AnimationState(initialValue = 0f, initialVelocity = velocity)
                                                        state.animateDecay(horizontalDecayAnimation) {
                                                            val delta = value - lastValue
                                                            val consumed = scrollState.dispatchRawDelta(delta)
                                                            lastValue = value
                                                            if (kotlin.math.abs(delta - consumed) > 0.5f) cancelAnimation()
                                                        }
                                                    }
                                                }
                                            },
                                            horizontalScrollOffset = { scrollState.value },
                                            onScrollProgressChange = { progress ->
                                                scrollIndicatorKey.let { key ->
                                                    directoryScrollProgress = if (progress == null) {
                                                        directoryScrollProgress - key
                                                    } else {
                                                        directoryScrollProgress + (key to progress)
                                                    }
                                                }
                                            },
                                            onScrollControllerChange = { controller ->
                                                scrollIndicatorKey.let { key ->
                                                    directoryScrollControllers = if (controller == null) {
                                                        directoryScrollControllers - key
                                                    } else {
                                                        directoryScrollControllers + (key to controller)
                                                    }
                                                }
                                            },
                                            isLoading = isFolderPreviewLoading
                                        )
                                    }
                                    is ColumnType.ImagePreview -> {
                                        ImagePreviewColumn(
                                            imagePath = column.path,
                                            fileName = column.fileName,
                                            preloadImagePaths = mediaNavigation?.nextImagePaths.orEmpty(),
                                            isToolBarVisible = imageToolBarVisibleColumnIdentity == stableColumnIdentity,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = togglePreviewTarget,
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    val showToolbar = imageToolBarVisibleColumnIdentity != identity
                                                    activateColumn(identity, getParentPath(column.path))
                                                    imageToolBarVisibleColumnIdentity = identity.takeIf { showToolbar }
                                                }
                                            },
                                            canNavigatePrevious = mediaNavigation?.previousPath != null,
                                            canNavigateNext = mediaNavigation?.nextPath != null,
                                            onNavigatePrevious = { navigateMedia(mediaNavigation?.previousPath) },
                                            onNavigateNext = { navigateMedia(mediaNavigation?.nextPath) },
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumePreviewFocus,
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = deletePreviewColumn,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled,
                                            readImageBytes = { imagePath -> fileSystemProvider.readBytes(imagePath) }
                                        )
                                    }
                                    is ColumnType.AudioPreview, is ColumnType.VideoPreview -> {
                                        val session = mediaPlayback.preview(activeWorkspaceId, stableColumnIdentity)
                                        if (session != null) KiteMediaPreviewColumn(
                                            session = session,
                                            isExpanded = isExpandedColumn,
                                            fileSystemProvider = fileSystemProvider,
                                            autoNextEnabled = settings.audioAutoNextEnabled,
                                            onToggleAutoNext = toggleAudioAutoNext,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            canNavigatePrevious = mediaNavigation?.previousPath != null,
                                            canNavigateNext = mediaNavigation?.nextPath != null,
                                            onNavigatePrevious = { navigateMedia(mediaNavigation?.previousPath) },
                                            onNavigateNext = { navigateMedia(mediaNavigation?.nextPath) },
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumePreviewFocus,
                                            onHeaderClick = togglePreviewTarget,
                                            onHeaderRightClick = activatePreviewColumn,
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = deletePreviewColumn,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.NotesPreview -> {
                                        NotesPreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            fileSystemProvider = fileSystemProvider,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = togglePreviewTarget,
                                            onHeaderRightClick = activatePreviewColumn,
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onShowFiles = {
                                                val identity = stableColumnIdentity ?: return@NotesPreviewColumn
                                                val replacement = ColumnType.Directory(
                                                    loadColumnWithSavedSort(
                                                        column.path,
                                                        directoryListingCache,
                                                        settings.directorySortPreferences,
                                                        settings.directoryPinnedItems
                                                    )
                                                )
                                                val nextState = replaceNavigationTreeFromColumn(
                                                    state = state,
                                                    identity = identity,
                                                    replacementColumns = listOf(replacement),
                                                    replacementSelectedIndices = listOf(-1)
                                                ) ?: return@NotesPreviewColumn
                                                val replacementIndex = navigationColumnIndex(state, identity) ?: -1
                                                val replacementIdentity = navigationColumnIdentityForColumn(
                                                    nextState,
                                                    replacementIndex
                                                )
                                                requestFinderState(nextState) {
                                                    expandedPreviewIdentity = null
                                                    restoreFavoritesAfterPreview()
                                                    focusedDirectoryPath = column.path
                                                    focusedTreeId = identity.treeId
                                                    requestedKeyboardFocusIdentity = replacementIdentity
                                                    requestedKeyboardFocusFirstItem = false
                                                }
                                            },
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumePreviewFocus,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.TextEditor -> {
                                        TextEditorColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            fileSystemProvider = fileSystemProvider,
                                            isToolBarVisible = textEditorToolBarVisibleColumnIdentity == stableColumnIdentity,
                                            isExpanded = isExpandedColumn,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            draft = textEditorDrafts[column.path],
                                            savedMediaProgress = mediaProgress,
                                            onMediaProgressChanged = recordMediaProgress,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onDraftChange = updateTextEditorDraft,
                                            onSaveDraft = saveTextEditorDraft,
                                            onCloseRequest = closePreviewColumn,
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    val showToolbar = textEditorToolBarVisibleColumnIdentity != identity
                                                    activateColumn(identity, getParentPath(column.path))
                                                    textEditorToolBarVisibleColumnIdentity = identity.takeIf { showToolbar }
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.EpubPreview, is ColumnType.PdfPreview -> {
                                        PdfPreviewColumn(
                                            path = column.path,
                                            fileName = getFileName(column.path),
                                            fileSystemProvider = fileSystemProvider,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = togglePreviewTarget,
                                            onHeaderRightClick = activatePreviewColumn,
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = deletePreviewColumn,
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumeReaderFocus,
                                            onKeyboardOutlineLeft = {
                                                requestKeyboardFocusBeforeReader(columnIndex)
                                            },
                                            keyboardShortcutsEnabled = fileShortcutsEnabled,
                                            keyboardFocusStage = requestedKeyboardFocusReaderStage,
                                            savedMediaProgress = mediaProgress,
                                            onMediaProgressChanged = recordMediaProgress
                                        )
                                    }
                                    is ColumnType.SqlitePreview -> {
                                        SqlitePreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = togglePreviewTarget,
                                            onHeaderRightClick = activatePreviewColumn,
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = deletePreviewColumn,
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumePreviewFocus,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled,
                                            isEditorTarget = column.path == activeSqlitePath,
                                            onEditorStateChanged = { newState ->
                                                if (newState.path in state.columns.map { (it as? ColumnType.SqlitePreview)?.path }) {
                                                    sqliteEditorState = newState
                                                }
                                            },
                                            editorRequest = sqliteEditorRequest,
                                            onEditorActionHandled = { id ->
                                                if (sqliteEditorRequest?.id == id) sqliteEditorRequest = null
                                            }
                                        )
                                    }
                                    is ColumnType.StructuredPreview -> {
                                        val openStructuredColumn: (FileSystemItem, Boolean) -> Unit = { item, fromKeyboard ->
                                            val identity = if (isStructuredPreview) {
                                                keyboardStructuredPreviewTarget?.sourceColumnIdentity
                                            } else {
                                                stableColumnIdentity
                                            }
                                            if (identity != null) {
                                                openStructuredItemTransition(state, identity, item.path, fromKeyboard, fileSystemProvider::readText)
                                                    ?.let { transition ->
                                                        requestFinderState(transition.state) {
                                                            if (keyboardStructuredPreviewTarget?.sourceColumnIdentity == identity) {
                                                                keyboardStructuredPreviewTarget = null
                                                            }
                                                            if (transition.shouldFocusOpenedColumn) {
                                                                requestedKeyboardFocusPreviewIdentity =
                                                                    transition.openedColumnIdentity
                                                            }
                                                        }
                                                    }
                                            }
                                        }
                                        StructuredTreePreviewColumn(
                                            format = column.format,
                                            path = column.path,
                                            fileName = column.fileName,
                                            readText = fileSystemProvider::readText,
                                            writeText = fileSystemProvider::writeText,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = previewTargetSelected,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = if (isStructuredPreview) ({ _, _, _ -> }) else onTreeDragChanged,
                                            onHeaderClick = if (isStructuredPreview) ({}) else togglePreviewTarget,
                                            onHeaderRightClick = {},
                                            onExpandClick = if (isStructuredPreview) ({}) else togglePreviewExpansion,
                                            onCloseRequest = if (isStructuredPreview) ({
                                                keyboardStructuredPreviewTarget = null
                                            }) else closePreviewColumn,
                                            onDeleteRequest = if (isStructuredPreview) ({}) else {
                                                {
                                                    structuredPreviewSourcePath(column.path)
                                                        ?.let { requestDeletePaths(listOf(it)) }
                                                }
                                            },
                                            shouldRequestKeyboardFocus = previewFocusRequested,
                                            onKeyboardFocusRequestConsumed = consumePreviewFocus,
                                            keyboardShortcutsEnabled = fileShortcutsEnabled,
                                            onKeyboardFocusedItemChanged = { item ->
                                                if (isStructuredPreview) return@StructuredTreePreviewColumn
                                                val sourceIdentity = navigationColumnIdentityForColumn(state, columnIndex)
                                                keyboardStructuredPreviewTarget = item
                                                    ?.takeIf { it.isDirectory }
                                                    ?.let { structuredItem ->
                                                        sourceIdentity?.let { identity ->
                                                            KeyboardStructuredPreviewTarget(
                                                                format = column.format,
                                                                itemPath = structuredItem.path,
                                                                itemTitle = structuredItem.name,
                                                                sourceColumnIdentity = identity
                                                            )
                                                        }
                                                    }
                                            },
                                            onOpenStructuredItem = openStructuredColumn
                                        )
                                    }
                                    is ColumnType.Terminal -> {
                                        val terminalSession = terminalSessions.visibleSession(
                                            activeWorkspaceId,
                                            stableColumnIdentity
                                        )
                                        if (terminalSession != null) {
                                            LocalTerminalColumn(
                                                session = terminalSession,
                                                dimensions = dimensions,
                                                shape = columnShape,
                                                onClose = {
                                                    stableColumnIdentity?.let { identity ->
                                                        terminalSessions.discardVisible(activeWorkspaceId, identity)
                                                        closeColumnAndFollowingDependents(state, identity)
                                                    }
                                                        ?.state
                                                        ?.let(::requestFinderState)
                                                }
                                            )
                                        }
                                    }
                                    }
                                    }
                                    if (canShowColumnResizeStrip) {
                                        resizeHandleIdentity.let { identity ->
                                            ColumnResizeHandle(
                                                identity = identity,
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .fillMaxHeight()
                                                    .width(columnResizeHandleWidth)
                                                    .clip(columnShape),
                                                scrollIndicator = scrollIndicatorKey.let(directoryScrollProgress::get),
                                                onScrollToFraction = scrollIndicatorKey.let(directoryScrollControllers::get) ?: {},
                                                onDragStart = { resizingColumnIdentity = identity },
                                                onDragEnd = {
                                                    if (resizingColumnIdentity == identity) resizingColumnIdentity = null
                                                },
                                                onResize = resizeColumnAtEdge
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    }
                    Spacer(Modifier.width(expansionScrollAllowance))
                    }
                    }
                    activeTreeDrag?.let { (_, pointerX) ->
                        val dropIndicatorColor = MaterialTheme.colorScheme.primary
                        Canvas(Modifier.fillMaxSize()) {
                            val x = pointerX - columnStripLeftInWindow
                            drawLine(
                                color = dropIndicatorColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }
            }
                if (showSelectedFilesDialog) {
                    // selected files panel stays under the action bar
                    VirtualSelectionPanel(
                        itemPaths = selectionPanelItemPaths,
                        selectedFiles = selectedFiles,
                        pendingPaths = selectionPanelPendingPaths,
                        basePathLabel = fileSystemProvider.displayPathWithHomeAlias(selectionPanelBasePath),
                        fileSystemProvider = fileSystemProvider,
                        dimensions = dimensions,
                        shape = MaterialTheme.shapes.large,
                        onItemGesture = { item, additive, rangeSelect, orderedPaths ->
                            val update = applySelectionGesture(
                                currentPaths = selectedFiles,
                                anchor = selectionAnchor,
                                directoryPath = VIRTUAL_SELECTION_PATH,
                                targetPath = item.path,
                                orderedPaths = orderedPaths,
                                additive = additive,
                                rangeSelect = rangeSelect
                            )
                            val removedPending = selectionPanelPendingPaths intersect
                                (selectedFiles - update.selectedPaths)
                            selectedFiles = update.selectedPaths
                            selectionAnchor = update.anchor
                            if (removedPending.isNotEmpty()) {
                                selectionPanelPendingPaths = selectionPanelPendingPaths - removedPending
                                trashSelectionPanelPending(removedPending)
                            }
                            isActionBarVisible = selectedFiles.isNotEmpty()
                        },
                        onSelectAllItems = { paths ->
                            selectedFiles = selectAllPaths(paths)
                            selectionAnchor = paths.firstOrNull()?.let { itemPath ->
                                SelectionAnchor(VIRTUAL_SELECTION_PATH, itemPath)
                            }
                            isActionBarVisible = selectedFiles.isNotEmpty()
                        },
                        onClearSelection = {
                            val pending = selectionPanelPendingPaths
                            selectedFiles = emptySet()
                            selectionAnchor = null
                            selectionPanelPendingPaths = emptySet()
                            isActionBarVisible = false
                            trashSelectionPanelPending(pending)
                        },
                        onOpenDirectory = { path ->
                            showSelectedFilesDialog = false
                            openDirectoryRoot(path)
                        },
                        onFileShortcut = handleFileShortcut,
                        onClose = closeSelectionPanel
                    )
                }
            }
            }
            Surface(
                modifier = Modifier.fillMaxWidth().onSizeChanged { footerHeight = it.height },
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
                BackgroundMediaBar(
                    session = backgroundMedia,
                    neighbors = backgroundNeighbors,
                    dimensions = dimensions,
                    fileSystemProvider = fileSystemProvider,
                    autoNextEnabled = settings.audioAutoNextEnabled,
                    onToggleAutoNext = toggleAudioAutoNext,
                    onNavigate = { session, path ->
                        backgroundMediaItems.firstOrNull { it.path == path }?.let { item ->
                            mediaPlayback.replaceBackground(
                                session,
                                MediaPlaybackSource(item.path, item.name, session.source.directoryPath, isVideoFile(item))
                            )
                        }
                    },
                    onStop = { mediaPlayback.replaceBackground(it) },
                    onOpenInNewTree = ::openBackgroundMediaInNewTree
                )
                BackgroundTerminalBar(
                    sessions = backgroundTerminals,
                    dimensions = dimensions,
                    onOpen = ::openBackgroundTerminalInNewTree,
                    onStop = terminalSessions::stop
                )
                StateMinimap(
                    state = state,
                    activePath = activePath,
                    focusedTreeId = focusedTreeId,
                    selectedTargetColumnIdentity = selectedTargetColumnIdentity,
                    expandedPreviewIdentity = expandedPreviewIdentity,
                    columnWidthOverrides = columnWidthOverrides,
                    expandedWidthUnit = minimapExpandedWidthUnit,
                    dimensions = dimensions,
                    onColumnClick = activateMinimapColumn
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2)
                        .padding(start = dimensions.rowHorizontalPadding, end = dimensions.rowHorizontalPadding / 2),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavigationPathField(
                        displayedPath = displayedActivePath,
                        draft = pathDraft,
                        hasError = pathError != null,
                        suggestions = pathSuggestions,
                        focusRequest = pathFocusRequest,
                        dimensions = dimensions,
                        modifier = Modifier.weight(1f),
                        onEdit = ::editActivePath,
                        onDraftChange = {
                            if (it.text != pathDraft?.text) pathError = null
                            pathDraft = it
                        },
                        onSubmit = ::submitPath,
                        onCancel = ::cancelPathEdit
                    )
                    if (pathDraft == null) {
                        PreviewHeaderIconButton(
                            tooltip = "Copy path",
                            icon = Icons.Filled.ContentCopy,
                            contentDescription = "Copy path",
                            dimensions = dimensions
                        ) {
                            clipboardManager.setText(AnnotatedString(displayedActivePath))
                            showSnackbar("Path copied to clipboard")
                        }
                    }
                    PreviewHeaderIconButton(
                        tooltip = "Create file",
                        icon = Icons.AutoMirrored.Filled.NoteAdd,
                        contentDescription = "Create file",
                        dimensions = dimensions,
                        onClick = { createDialogFolder = false; createItemName = "" }
                    )
                    PreviewHeaderIconButton(
                        tooltip = "Create folder",
                        icon = Icons.Filled.CreateNewFolder,
                        contentDescription = "Create folder",
                        dimensions = dimensions,
                        onClick = { createDialogFolder = true; createItemName = "" }
                    )
                    PreviewHeaderIconButton(
                        tooltip = "Open trash",
                        icon = Icons.Filled.DeleteOutline,
                        contentDescription = "Open trash",
                        dimensions = dimensions,
                        onClick = {
                        coroutineScope.launch {
                            trashListing = withContext(Dispatchers.IO) { fileOperationService.listTrash() }
                            showTrashDialog = true
                        }
                        }
                        )
                        PreviewHeaderIconButton(
                        tooltip = "Choose theme",
                        icon = Icons.Filled.Settings,
                        contentDescription = "Choose theme",
                        dimensions = dimensions,
                        onClick = { showSettingsDialog = true }
                    )
                }
                pathError?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = dimensions.rowHorizontalPadding),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                SqliteDatabaseBar(
                    state = activeSqliteEditorState,
                    dimensions = dimensions,
                    onAction = requestSqliteEditorAction
                )
                }
            }
            }
            if (showSettingsDialog) {
                SettingsDialog(
                    themeLabel = currentTheme.label,
                    matchNewColumnWidth = settings.matchNewColumnWidth,
                    onThemeClick = {
                        showSettingsDialog = false
                        showThemeDialog = true
                    },
                    onMatchNewColumnWidthChange = { enabled ->
                        if (settings.matchNewColumnWidth != enabled) {
                            persistSettings(settings.copy(matchNewColumnWidth = enabled))
                        }
                    },
                    onClose = { showSettingsDialog = false }
                )
            }

            if (showThemeDialog) {
                ThemeListDialog(
                    themes = settings.themes,
                    selectedThemeId = settings.theme,
                    onSelect = { theme ->
                        if (settings.theme != theme.id) {
                            persistSettings(settings.copy(theme = theme.id))
                        }
                        showThemeDialog = false
                    },
                    onEdit = { theme ->
                        editingThemeId = theme.id
                        showThemeDialog = false
                    },
                    onCreate = {
                        val newTheme = currentTheme.copy(
                            id = "custom_" + getCurrentTimeMillis(),
                            label = "New theme"
                        )
                        if (persistSettings(settings.copy(themes = settings.themes + newTheme))) {
                            editingThemeId = newTheme.id
                            showThemeDialog = false
                        }
                    },
                    onClose = { showThemeDialog = false }
                )
            }

            val editingTheme = editingThemeId?.let { id -> settings.themes.firstOrNull { it.id == id } }
            if (editingTheme != null) {
                ThemeEditorDialog(
                    theme = editingTheme,
                    canDelete = settings.themes.size > 1,
                    onSave = { updated ->
                        val nextThemes = settings.themes.map {
                            if (it.id == updated.id) updated else it
                        }
                        persistSettings(settings.copy(themes = nextThemes))
                    },
                    onDelete = {
                        val nextThemes = settings.themes.filterNot { it.id == editingTheme.id }
                        val nextSelectedId = if (settings.theme == editingTheme.id) {
                            nextThemes.first().id
                        } else {
                            settings.theme
                        }
                        persistSettings(settings.copy(themes = nextThemes, theme = nextSelectedId))
                        editingThemeId = null
                    },
                    onClose = { editingThemeId = null }
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = with(LocalDensity.current) { footerHeight.toDp() })
            )
        }
    }
}
