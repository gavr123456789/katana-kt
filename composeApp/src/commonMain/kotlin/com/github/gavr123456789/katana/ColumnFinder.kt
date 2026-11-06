package com.github.gavr123456789.katana

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import com.github.gavr123456789.katana.models.*
import com.github.gavr123456789.katana.ui.components.*
import com.github.gavr123456789.katana.ui.dialogs.ConflictResolutionDialog
import com.github.gavr123456789.katana.ui.dialogs.FileCreationDialog
import com.github.gavr123456789.katana.ui.dialogs.RenameDialog
import com.github.gavr123456789.katana.ui.dialogs.TrashDialog
import com.github.gavr123456789.katana.utils.*
import com.github.gavr123456789.katana.data.KatanaDatabase
import com.github.gavr123456789.katana.data.SettingsManager
import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.applyDirectorySortPreference
import com.github.gavr123456789.katana.data.remapFileOperationSettings
import com.github.gavr123456789.katana.data.updateCollapsedDirectoryGroups
import com.github.gavr123456789.katana.data.SessionState
import com.github.gavr123456789.katana.data.SavedColumn
import com.github.gavr123456789.katana.data.SavedColumnType
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.ui.AppTheme
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.ui.getDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PendingDirtyEditorAction(
    val paths: List<String>,
    val continueAction: () -> Unit
)

private const val MIN_COLUMN_WIDTH_DP = 160f
private const val MAX_COLUMN_WIDTH_DP = 720f
private val columnResizeHandleWidth = 12.dp
private val columnCornerRadius = 8.dp

internal fun navigationColumnWidthKey(treeId: Long, columnKey: String): String =
    "$treeId::$columnKey"

internal fun navigationColumnWidthKey(identity: NavigationColumnIdentity): String =
    navigationColumnWidthKey(identity.treeId, identity.columnKey)

private fun savedColumnWidthKey(column: SavedColumn): String? {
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
        SavedColumnType.TERMINAL -> "term_${column.path}"
    }
    return navigationColumnWidthKey(treeId, stableKey)
}

private fun normalizedColumnWidth(widthDp: Float?): Float? =
    widthDp?.takeIf { it.isFinite() }?.coerceIn(MIN_COLUMN_WIDTH_DP, MAX_COLUMN_WIDTH_DP)

private fun loadColumnWithSavedSort(
    path: String,
    directoryListingCache: DirectoryListingCache,
    preferences: Map<String, DirectorySortPreference>
): ColumnData = applyDirectorySortPreference(
    ColumnData(path = path, items = directoryListingCache.listFiles(path)),
    preferences[path]
)

@Composable
fun ColumnFinder(
    startupDirectory: String? = null,
    onRequestDirectoryAccess: (((String) -> Unit) -> Unit)? = null
) {
    val fileSystemProvider = remember { FileSystemProvider() }
    val directoryListingCache = remember(fileSystemProvider) { DirectoryListingCache(fileSystemProvider) }
    val fileOperationService = remember { FileOperationService() }
    val database = remember { KatanaDatabase(fileSystemProvider) }
    val settingsManager = remember { SettingsManager(fileSystemProvider) }
    var settings by remember { mutableStateOf(settingsManager.load()) }
    val currentTheme = AppTheme.fromId(settings.theme)
    var showThemeDialog by remember { mutableStateOf(false) }
    val dimensions = remember(settings.size) { getDimensions(settings.size) }
    var mountedVolumes by remember { mutableStateOf(emptyList<MountedVolume>()) }
    var recursiveDirectorySizeCache by remember(fileSystemProvider) {
        mutableStateOf(emptyMap<String, Long>())
    }

    LaunchedEffect(fileSystemProvider) {
        while (true) {
            mountedVolumes = withContext(Dispatchers.Default) { fileSystemProvider.mountedVolumes() }
            delay(3_000L)
        }
    }

    val lastSession = remember { database.getMostRecentSession() }
    val sessionId = remember { lastSession?.id ?: "session_${getCurrentTimeMillis()}" }
    val parentId = remember { lastSession?.parentId }
    val initialTerminalStates = remember { database.load().terminalStates }

    var state by remember {
        val restoredColumns = mutableListOf<ColumnType>()
        val restoredIndices = mutableListOf<Int>()
        val restoredSelectedPaths = mutableListOf<String?>()
        val restoredTreeIds = mutableListOf<Long?>()

        if (lastSession != null) {
            if (lastSession.columns.isNotEmpty()) {
                // Restore from new format
                lastSession.columns.forEach { savedCol ->
                    when (savedCol.type) {
                        SavedColumnType.DIRECTORY -> {
                            if (fileSystemProvider.isDirectory(savedCol.path)) {
                                restoredColumns.add(
                                    ColumnType.Directory(
                                        loadColumnWithSavedSort(savedCol.path, directoryListingCache, settings.directorySortPreferences),
                                        isPinned = savedCol.isPinned
                                    )
                                )
                                restoredSelectedPaths.add(savedCol.selectedItemPath)
                                restoredTreeIds.add(savedCol.treeId)
                            }
                        }
                        SavedColumnType.IMAGE -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.ImagePreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.AUDIO -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.AudioPreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.VIDEO -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.VideoPreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.TEXT -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.TextEditor(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.PDF -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.PdfPreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.EPUB -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.EpubPreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.SQLITE -> {
                            val name = getFileName(savedCol.path)
                            restoredColumns.add(ColumnType.SqlitePreview(savedCol.path, name, savedCol.isPinned))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                        SavedColumnType.JSON -> {
                            try {
                                loadStructuredTreeColumn(savedCol.path, fileSystemProvider::readText)
                                restoredColumns.add(
                                    ColumnType.StructuredPreview(
                                        format = "json",
                                        path = savedCol.path,
                                        fileName = structuredPreviewTitle(savedCol.path, fileSystemProvider::readText),
                                        isPinned = savedCol.isPinned
                                    )
                                )
                                restoredSelectedPaths.add(null)
                                restoredTreeIds.add(savedCol.treeId)
                            } catch (_: Throwable) {
                            }
                        }
                        SavedColumnType.STRUCTURED -> {
                            val format = savedCol.structuredFormat
                            if (format != null) {
                                try {
                                    loadStructuredTreeColumn(savedCol.path, fileSystemProvider::readText)
                                    restoredColumns.add(
                                        ColumnType.StructuredPreview(
                                            format = format,
                                            path = savedCol.path,
                                            fileName = structuredPreviewTitle(savedCol.path, fileSystemProvider::readText),
                                            isPinned = savedCol.isPinned
                                        )
                                    )
                                    restoredSelectedPaths.add(null)
                                    restoredTreeIds.add(savedCol.treeId)
                                } catch (_: Throwable) {
                                }
                            }
                        }
                        SavedColumnType.TERMINAL -> {
                            restoredColumns.add(
                                ColumnType.Terminal(
                                    savedCol.path,
                                    isPinned = savedCol.isPinned
                                )
                            )
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(savedCol.treeId)
                        }
                    }
                }
            } else if (lastSession.expandedPaths.isNotEmpty()) {
                // Legacy restore
                lastSession.expandedPaths.forEach { path ->
                    if (fileSystemProvider.isDirectory(path)) {
                        restoredColumns.add(ColumnType.Directory(loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences)))
                        restoredSelectedPaths.add(null)
                        restoredTreeIds.add(null)
                    } else {
                        val name = getFileName(path)
                        if (isImageFile(path)) {
                            restoredColumns.add(ColumnType.ImagePreview(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isAudioFile(path)) {
                            restoredColumns.add(ColumnType.AudioPreview(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isVideoFile(path)) {
                            restoredColumns.add(ColumnType.VideoPreview(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isTextFile(path)) {
                            restoredColumns.add(ColumnType.TextEditor(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isSqliteFile(path)) {
                            restoredColumns.add(ColumnType.SqlitePreview(path, name))
                        } else if (isStructuredTreeFile(path)) {
                            restoredColumns.add(requireNotNull(structuredPreviewColumnForFile(path, name)))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isEpubFile(path)) {
                            restoredColumns.add(ColumnType.EpubPreview(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        } else if (isPdfFile(path)) {
                            restoredColumns.add(ColumnType.PdfPreview(path, name))
                            restoredSelectedPaths.add(null)
                            restoredTreeIds.add(null)
                        }
                    }
                }
            }

            // Restore selection indices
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
        }

        if (restoredColumns.isEmpty()) {
            val savedStartPath = lastSession?.currentPath?.takeIf(fileSystemProvider::isDirectory)
            val startPath = savedStartPath ?: fileSystemProvider.getUserHome()
            restoredColumns.add(ColumnType.Directory(loadColumnWithSavedSort(startPath, directoryListingCache, settings.directorySortPreferences)))
            restoredIndices.add(-1)
            restoredTreeIds.add(null)
        }

        mutableStateOf(
            FinderState(
                columns = restoredColumns,
                selectedIndices = restoredIndices,
                terminalStates = initialTerminalStates,
                treeIds = restoredTreeIds
            )
        )
    }

    var columnWidthOverrides by remember {
        mutableStateOf(
            lastSession?.columns.orEmpty().mapNotNull { savedColumn ->
                val key = savedColumnWidthKey(savedColumn) ?: return@mapNotNull null
                normalizedColumnWidth(savedColumn.widthDp)?.let { key to it }
            }.toMap()
        )
    }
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
        mutableStateOf<Set<String>>(lastSession?.selectedPaths.orEmpty().filter { it in availablePaths }.toSet())
    }
    var selectionAnchor by remember {
        val restoredAnchor = lastSession?.selectionAnchor?.takeIf { anchor ->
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
    var trashListing by remember { mutableStateOf(fileOperationService.listTrash()) }
    var pendingConflictPlan by remember { mutableStateOf<FileOperationPlan?>(null) }
    var pendingClipboardPastePlan by remember { mutableStateOf<FileOperationPlan?>(null) }
    var pendingRestoreItem by remember { mutableStateOf<TrashedItem?>(null) }
    var textEditorDrafts by remember {
        val restoredTextPaths = state.columns
            .filterIsInstance<ColumnType.TextEditor>()
            .mapTo(mutableSetOf()) { it.path }
        val restoredDrafts = lastSession?.textEditorDrafts.orEmpty()
            .filterKeys { it in restoredTextPaths }
            .mapValues { (_, text) -> TextEditorDraft(text = text, isDirty = true) }
        mutableStateOf<Map<String, TextEditorDraft>>(restoredDrafts)
    }
    var audioPlaybackPositions by remember {
        val restoredPositions = lastSession?.columns.orEmpty()
            .filter { it.type == SavedColumnType.AUDIO && it.playbackPositionMs > 0L }
            .associate { it.path to it.playbackPositionMs }
        mutableStateOf(restoredPositions)
    }
    var mediaProgress by remember { mutableStateOf(database.load().mediaProgress) }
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
            path = lastSession?.expandedPreviewPath,
            treeId = lastSession?.expandedPreviewTreeId
        )
        mutableStateOf(restoredIndex?.let { expandedPreviewIdentityForColumn(state, it) })
    }
    val expandedColumnIndex = expandedPreviewColumnIndex(state, expandedPreviewIdentity) ?: -1
    var favoritesCollapsedByPreviewExpansion by remember { mutableStateOf(false) }

    // Target column selection state (for copying/moving).
    var selectedTargetColumnIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var minimapScrollTarget by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusFirstItem by remember { mutableStateOf(false) }
    var requestedKeyboardFocusPreviewIdentity by remember { mutableStateOf<NavigationColumnIdentity?>(null) }
    var requestedKeyboardFocusReaderStage by remember { mutableStateOf<ReaderFocusStage?>(null) }
    var focusedDirectoryPath by remember {
        val savedActiveDirectoryPath = lastSession?.activeDirectoryPath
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
                savedTreeId = lastSession?.activeTreeId,
                savedTreeIndex = lastSession?.activeTreeIndex,
                savedDirectoryPath = lastSession?.activeDirectoryPath
            )
        )
    }
    val focusedTreeIndex = focusedTreeId?.let { treeId ->
        state.navigationTrees.indexOfFirst { tree -> tree.id == treeId }.takeIf { it >= 0 }
    }
    var initialDirectoryFocusRequested by remember { mutableStateOf(false) }
    LaunchedEffect(columns, focusedDirectoryPath, focusedTreeId) {
        if (initialDirectoryFocusRequested) return@LaunchedEffect

        val activePath = activeDirectoryPath(columns, focusedDirectoryPath)
        val focusIndex = focusedTreeIndex
            ?.let { treeIndex -> activePath?.let { path -> state.navigationTreeDirectoryColumnIndex(treeIndex, path) } }
            ?: columns.indexOfFirst { column ->
                column is ColumnType.Directory && column.data.path == activePath
            }.takeIf { it >= 0 }
            ?: columns.indexOfLast { it is ColumnType.Directory }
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
        val activePath = activeDirectoryPath(currentState.columns, focusedDirectoryPath)
        val activeTreeIndex = focusedTreeId?.let { treeId ->
            currentState.navigationTrees.indexOfFirst { tree -> tree.id == treeId }.takeIf { it >= 0 }
        }
        val columnIndex = activeTreeIndex
            ?.let { treeIndex ->
                activePath?.let { path -> currentState.navigationTreeDirectoryColumnIndex(treeIndex, path) }
            }
            ?: currentState.columns.indexOfFirst { column ->
                column is ColumnType.Directory && column.data.path == activePath
            }.takeIf { it >= 0 }
            ?: currentState.columns.indexOfLast { it is ColumnType.Directory }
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
            delay(350)
            database.updateMediaProgress(mediaProgress)
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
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
            coroutineScope.launch { snackbarHostState.showSnackbar("Could not save settings") }
            false
        }
    }

    val collapseFavoritesForPreview: () -> Unit = {
        val next = collapseFavoritesForPreviewExpansion(
            favoritesCollapsed = settings.favoritesCollapsed,
            collapsedByPreviewExpansion = favoritesCollapsedByPreviewExpansion
        )
        val persisted = next.favoritesCollapsed == settings.favoritesCollapsed ||
            persistSettings(settings.copy(favoritesCollapsed = next.favoritesCollapsed))
        if (persisted) favoritesCollapsedByPreviewExpansion = next.collapsedByPreviewExpansion
    }

    val restoreFavoritesAfterPreview: () -> Unit = {
        val next = restoreFavoritesAfterPreviewCollapse(
            favoritesCollapsed = settings.favoritesCollapsed,
            collapsedByPreviewExpansion = favoritesCollapsedByPreviewExpansion
        )
        val persisted = next.favoritesCollapsed == settings.favoritesCollapsed ||
            persistSettings(settings.copy(favoritesCollapsed = next.favoritesCollapsed))
        if (persisted) favoritesCollapsedByPreviewExpansion = next.collapsedByPreviewExpansion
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
    val currentPath = (state.columns.lastOrNull { it is ColumnType.Directory } as? ColumnType.Directory)?.data?.path
        ?: (state.columns.firstOrNull() as? ColumnType.Directory)?.data?.path
        ?: fileSystemProvider.getUserHome()
    val savedColumns = state.columns.mapIndexed { columnIndex, col ->
        val treeId = state.navigationTreeIdForColumn(columnIndex)
        val widthKey = treeId?.let { id -> navigationColumnWidthKey(id, columnStableKey(col)) }
        val widthDp = widthKey?.let { columnWidthOverrides[it] }
        val isPinnedTreeRoot = state.navigationTreeIndexOfColumn(columnIndex)?.let { it > 0 } == true &&
            state.isNavigationTreeRootColumn(columnIndex)
        val savedColumn = when (col) {
            is ColumnType.Directory -> SavedColumn(
                SavedColumnType.DIRECTORY,
                col.path,
                isPinned = isPinnedTreeRoot,
                selectedItemPath = col.data.items
                    .getOrNull(state.selectedIndices.getOrElse(columnIndex) { -1 })
                    ?.path,
                treeId = treeId
            )
            is ColumnType.ImagePreview -> SavedColumn(
                SavedColumnType.IMAGE,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.AudioPreview -> SavedColumn(
                SavedColumnType.AUDIO,
                col.path,
                isPinned = isPinnedTreeRoot,
                playbackPositionMs = audioPlaybackPositions[col.path]?.coerceAtLeast(0L) ?: 0L,
                treeId = treeId
            )
            is ColumnType.VideoPreview -> SavedColumn(
                SavedColumnType.VIDEO,
                col.path,
                isPinned = isPinnedTreeRoot,
                playbackPositionMs = audioPlaybackPositions[col.path]?.coerceAtLeast(0L) ?: 0L,
                treeId = treeId
            )
            is ColumnType.TextEditor -> SavedColumn(
                SavedColumnType.TEXT,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.EpubPreview -> SavedColumn(
                SavedColumnType.EPUB,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.SqlitePreview -> SavedColumn(
                SavedColumnType.SQLITE,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.StructuredPreview -> SavedColumn(
                SavedColumnType.STRUCTURED,
                col.path,
                isPinned = isPinnedTreeRoot,
                structuredFormat = col.format,
                treeId = treeId
            )
            is ColumnType.PdfPreview -> SavedColumn(
                SavedColumnType.PDF,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
            is ColumnType.Terminal -> SavedColumn(
                SavedColumnType.TERMINAL,
                col.path,
                isPinned = isPinnedTreeRoot,
                treeId = treeId
            )
        }
        savedColumn.copy(widthDp = widthDp)
    }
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
        activeTreeId = savedActiveTreeId
    )
    val latestSessionSnapshot = remember { mutableStateOf(currentSessionSnapshot) }
    SideEffect { latestSessionSnapshot.value = currentSessionSnapshot }

    DisposableEffect(database, sessionId) {
        onDispose {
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
        columnWidthOverrides
    ) {
        delay(350)
        val sessionSnapshot = latestSessionSnapshot.value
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

    fun requestFinderState(nextState: FinderState, afterApply: () -> Unit = {}) {
        val removedDirtyEditors = dirtyEditorPathsRemoved(
            currentEditorPaths = state.columns.filterIsInstance<ColumnType.TextEditor>().map { it.path },
            nextEditorPaths = nextState.columns.filterIsInstance<ColumnType.TextEditor>().map { it.path },
            dirtyEditorPaths = textEditorDrafts.filterValues { it.isDirty }.keys
        )
        requestDirtyEditorDecision(removedDirtyEditors) {
            applyFinderState(nextState)
            afterApply()
        }
    }

    fun openDirectory(path: String, asNewTree: Boolean) {
        if (fileSystemProvider.isDirectory(path)) {
            recursiveDirectorySizeCache = emptyMap()
            directoryListingCache.invalidate(path)
            val rootColumn = ColumnType.Directory(loadColumnWithSavedSort(path, directoryListingCache, settings.directorySortPreferences))
            val nextState = if (asNewTree) {
                appendNavigationTreeRoot(state, rootColumn)
            } else {
                replaceLastNavigationTreeRoot(state, rootColumn)
            }
            requestFinderState(nextState)
            selectedFiles = emptySet()
            selectionAnchor = null
            isActionBarVisible = false
            selectedTargetColumnIdentity = null
            expandedPreviewIdentity = null
            restoreFavoritesAfterPreview()
            sortBarVisibleColumnIdentity = null
            imageToolBarVisibleColumnIdentity = null
            textEditorToolBarVisibleColumnIdentity = null
        } else {
            coroutineScope.launch { snackbarHostState.showSnackbar("Folder is unavailable: $path") }
        }
    }

    val openDirectoryRoot: (String) -> Unit = { path ->
        openDirectory(path, false)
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
                coroutineScope.launch { snackbarHostState.showSnackbar(error) }
                false
            }
            !fileSystemProvider.writeText(path, text) -> {
                val error = "Could not save ${getFileName(path)}"
                dirtyEditorSaveError = error
                coroutineScope.launch { snackbarHostState.showSnackbar(error) }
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

    val syncStateAfterChange: (FileOperationResult?) -> Unit = { operationResult ->
        if (operationResult != null) recursiveDirectorySizeCache = emptyMap()
        operationResult?.let { result ->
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
                val mappedPath = remapFilePath(oldColumn.path, mappings)
                when (oldColumn) {
                    is ColumnType.Directory -> {
                        if (fileSystemProvider.isDirectory(mappedPath)) {
                            val items = sortItems(
                                directoryListingCache.listFiles(mappedPath),
                                oldColumn.data.sortType,
                                oldColumn.data.sortOrder
                            )
                            val oldSelectedPath = oldColumn.data.items
                                .getOrNull(oldSelectedIndex)
                                ?.path
                                ?.let { remapFilePath(it, mappings) }
                            val selectedIndex = oldSelectedPath?.let { selectedPath ->
                                items.indexOfFirst { it.path == selectedPath }
                            } ?: -1
                            ColumnType.Directory(oldColumn.data.copy(path = mappedPath, items = items)) to selectedIndex
                        } else {
                            null
                        }
                    }
                    is ColumnType.StructuredPreview -> {
                        val location = structuredTreeLocation(oldColumn.path)
                        if (location == null) {
                            null
                        } else {
                            val mappedSource = remapFilePath(location.sourcePath, mappings)
                            val exists = directoryListingCache.listFiles(getParentPath(mappedSource))
                                .any { it.path == mappedSource }
                            if (exists) {
                                oldColumn.copy(
                                    path = structuredTreePath(oldColumn.format, mappedSource, location.pointer)
                                ) to -1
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
                    is ColumnType.EpubPreview -> {
                        val exists = directoryListingCache.listFiles(getParentPath(mappedPath))
                            .any { it.path == mappedPath }
                        if (exists) {
                            val previewColumn = when (oldColumn) {
                                is ColumnType.ImagePreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.AudioPreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.VideoPreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.TextEditor -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.PdfPreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.EpubPreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                                is ColumnType.SqlitePreview -> oldColumn.copy(path = mappedPath, fileName = getFileName(mappedPath))
                            }
                            previewColumn to -1
                        } else {
                            null
                        }
                    }
                    is ColumnType.Terminal -> oldColumn.copy(path = mappedPath) to -1
                }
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
            val remapColumnIndex: (Int) -> Int = { oldIndex ->
                oldToNewColumnIndices.getOrNull(oldIndex)?.takeIf { it >= 0 } ?: -1
            }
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

    val executeTransfer: (FileOperationPlan, ConflictPolicy) -> FileOperationResult = { plan, policy ->
        val result = fileOperationService.execute(plan.copy(conflictPolicy = policy))
        reportOperationResult(result)
        syncStateAfterChange(result)
        if (showSelectedFilesDialog && result.successful > 0 && plan.operation == FileOperation.MOVE) {
            selectionPanelItemPaths = selectionPanelItemPaths - result.pathMappings.keys
        }
        selectedFiles = emptySet()
        selectionAnchor = null
        isActionBarVisible = false
        selectedTargetColumnIdentity = null
        result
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
            val targetDirectory = when (targetColumn) {
                is ColumnType.Directory -> targetColumn.data.path
                is ColumnType.ImagePreview -> getParentPath(targetColumn.path)
                is ColumnType.AudioPreview -> getParentPath(targetColumn.path)
                is ColumnType.VideoPreview -> getParentPath(targetColumn.path)
                is ColumnType.TextEditor -> getParentPath(targetColumn.path)
                is ColumnType.EpubPreview -> getParentPath(targetColumn.path)
                is ColumnType.PdfPreview -> getParentPath(targetColumn.path)
                is ColumnType.SqlitePreview -> getParentPath(targetColumn.path)
                is ColumnType.StructuredPreview -> getParentPath(structuredPreviewSourcePath(targetColumn.path) ?: fileSystemProvider.getUserHome())
                is ColumnType.Terminal -> targetColumn.path
                null -> null
            }
            if (targetDirectory == null) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Choose a destination column first")
                }
            } else {
                val plan = fileOperationService.plan(
                    operation = operation,
                    sources = selectedFiles.toList(),
                    destinationDirectory = targetDirectory,
                    conflictPolicy = ConflictPolicy.ASK
                )
                if (plan.conflicts.isNotEmpty()) {
                    pendingClipboardPastePlan = null
                    pendingConflictPlan = plan
                }
                else executeTransfer(plan, ConflictPolicy.ASK)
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
    val openDirectoryPaths = state.columns
        .filterIsInstance<ColumnType.Directory>()
        .mapTo(linkedSetOf()) { it.data.path }

    LaunchedEffect(openDirectoryPaths) {
        if (openDirectoryPaths.isEmpty()) return@LaunchedEffect
        val changes = Channel<String>(Channel.UNLIMITED)
        val stopWatching = fileSystemProvider.watchDirectories(openDirectoryPaths) { changedPath ->
            changes.trySend(changedPath)
        }
        try {
            for (firstPath in changes) {
                delay(80)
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

    LaunchedEffect(keyboardFolderPreviewTarget, settings.directorySortPreferences) {
        val target = keyboardFolderPreviewTarget ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.Default) {
            loadColumnWithSavedSort(
                target.folderPath,
                directoryListingCache,
                settings.directorySortPreferences
            )
        }
        keyboardFolderPreviewData = applyKeyboardFolderPreviewLoad(
            previous = keyboardFolderPreviewData,
            activeTarget = keyboardFolderPreviewTarget,
            completedTarget = target,
            loadedData = loaded
        )
    }

    val executeClipboardTransfer: (FileOperationPlan, ConflictPolicy) -> Unit = { plan, policy ->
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
                coroutineScope.launch {
                    val plan = fileOperationService.plan(
                        operation = FileOperation.DELETE,
                        sources = sources
                    )
                    val result = fileOperationService.execute(plan)
                    reportOperationResult(result)
                    syncStateAfterChange(result)
                    if (showSelectedFilesDialog && result.successful > 0) {
                        selectionPanelItemPaths = selectionPanelItemPaths - sources.toSet()
                    }
                    selectedFiles = emptySet()
                    selectionAnchor = null
                    isActionBarVisible = false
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
        val sources = extractableSelectedArchives
        if (sources.isNotEmpty()) {
            coroutineScope.launch {
                val result = withContext(Dispatchers.Default) {
                    fileOperationService.extractArchives(sources)
                }
                reportOperationResult(result)
                if (result.successful > 0) syncStateAfterChange(result)
                selectedFiles = emptySet()
                selectionAnchor = null
                isActionBarVisible = false
                selectedTargetColumnIdentity = null
            }
        }
    }

    // temporary artifacts from the selection panel are moved to trash when released
    val trashSelectionPanelPending: (Collection<String>) -> Unit = { paths ->
        val targets = paths.filter { it.isNotBlank() }.distinct()
        if (targets.isNotEmpty()) {
            coroutineScope.launch {
                val plan = fileOperationService.plan(FileOperation.DELETE, sources = targets)
                val result = fileOperationService.execute(plan)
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
            coroutineScope.launch {
                val destinationDirectory = if (showSelectedFilesDialog) {
                    selectionPanelBasePath
                } else {
                    activePath
                }
                val result = withContext(Dispatchers.Default) {
                    fileOperationService.createArchive(sources, destinationDirectory)
                }
                reportOperationResult(result)
                if (result.successful > 0) syncStateAfterChange(result)
                val createdArchivePath = result.pathMappings[""]
                if (showSelectedFilesDialog && createdArchivePath != null) {
                    // keep only the new archive selected and mark it temporary
                    selectedFiles = setOf(createdArchivePath)
                    selectionAnchor = SelectionAnchor(VIRTUAL_SELECTION_PATH, createdArchivePath)
                    selectionPanelPendingPaths = selectionPanelPendingPaths + createdArchivePath
                    selectionPanelItemPaths = selectionPanelItemPaths + createdArchivePath
                    isActionBarVisible = true
                } else {
                    selectedFiles = emptySet()
                    selectionAnchor = null
                    isActionBarVisible = false
                    selectedTargetColumnIdentity = null
                }
            }
        }
    }

    val toggleSelectedFavorites: () -> Unit = {
        val folders = selectedFiles.filter { fileSystemProvider.isDirectory(it) }
        if (folders.size == selectedFiles.size && folders.isNotEmpty()) {
            persistSettings(settings.copy(favoritePaths = com.github.gavr123456789.katana.data.toggleFavoritePaths(settings.favoritePaths, folders)))
        }
    }

    val handleFileShortcut: (FileKeyboardCommand) -> Unit = { command ->
        when (command) {
            FileKeyboardCommand.COPY, FileKeyboardCommand.CUT -> {
                if (selectedFiles.isNotEmpty()) {
                    clipboardFiles = topLevelFilePaths(selectedFiles.toList())
                    clipboardMode = if (command == FileKeyboardCommand.COPY) ClipboardMode.COPY else ClipboardMode.MOVE
                    val verb = if (command == FileKeyboardCommand.COPY) "Copied" else "Cut"
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("$verb ${clipboardFiles.size} item(s); paste into a destination")
                    }
                }
            }
            FileKeyboardCommand.PASTE -> {
                val mode = clipboardMode
                if (clipboardFiles.isNotEmpty() && mode != null) {
                    val plan = fileOperationService.plan(
                        operation = if (mode == ClipboardMode.COPY) FileOperation.COPY else FileOperation.MOVE,
                        sources = clipboardFiles,
                        destinationDirectory = activePath,
                        conflictPolicy = ConflictPolicy.ASK
                    )
                    if (plan.conflicts.isNotEmpty()) {
                        pendingClipboardPastePlan = plan
                        pendingConflictPlan = plan
                    } else {
                        executeClipboardTransfer(plan, ConflictPolicy.ASK)
                    }
                }
            }
            FileKeyboardCommand.RENAME -> requestRenameSelected()
            FileKeyboardCommand.NEW_FILE -> { createDialogFolder = false; createItemName = "" }
            FileKeyboardCommand.NEW_FOLDER -> { createDialogFolder = true; createItemName = "" }
            FileKeyboardCommand.DELETE -> requestDeleteSelected()
            FileKeyboardCommand.TOGGLE_FAVORITES -> if (selectedFiles.size <= 1) toggleSelectedFavorites()
            FileKeyboardCommand.ARCHIVE -> if (fileOperationService.supportsArchiveCreation) archiveSelectedFiles()
            FileKeyboardCommand.EXTRACT -> if (fileOperationService.supportsArchiveExtraction) extractSelectedArchives()
        }
    }

    val fileShortcutsEnabled = !showRenameDialog &&
        createDialogFolder == null &&
        !showTrashDialog &&
        pendingDirtyEditorAction == null &&
        pendingConflictPlan == null &&
        pendingRestoreItem == null

    @Suppress("DEPRECATION") // Shared text clipboard bridge; the replacement needs platform-specific ClipEntry creation.
    val clipboardManager = LocalClipboardManager.current

    MaterialTheme(colorScheme = currentTheme.scheme) {
        Box(modifier = Modifier.fillMaxSize()) {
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
            ActionBar(
                selectedCount = selectedFiles.size,
                visible = isActionBarVisible,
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
                canToggleFavorites = selectedFiles.isNotEmpty() && selectedFiles.all { fileSystemProvider.isDirectory(it) },
                allSelectedAreFavorites = selectedFiles.isNotEmpty() &&
                    selectedFiles.all { fileSystemProvider.isDirectory(it) && it in settings.favoritePaths },
                onToggleFavorites = toggleSelectedFavorites,
                onDismiss = {
                    selectedFiles = setOf()
                    selectionAnchor = null
                    selectedTargetColumnIdentity = null
                    isActionBarVisible = false
                }
            )

            // Rename Dialog
            if (showRenameDialog) {
                RenameDialog(
                    currentPattern = renamePattern,
                    onPatternChange = { newPattern -> renamePattern = newPattern },
                    onConfirm = {
                        coroutineScope.launch {
                            // Perform rename operation
                            val filesToRename = selectedFiles.toList()
                            val patternText = renamePattern.text

                            val renameTargets = filesToRename.mapIndexed { index, filePath ->
                                // Extract file name and directory from path
                                val directory = getParentPath(filePath)
                                val fileName = getFileName(filePath)

                                val newName = if (filesToRename.size == 1) {
                                    // Single file: use pattern as is (already contains full filename with extension)
                                    patternText
                                } else {
                                    // Multiple files: extract name and extension, apply template
                                    val lastDot = fileName.lastIndexOf('.')
                                    val originalName = if (lastDot > 0) fileName.substring(0, lastDot) else fileName
                                    val extension = if (lastDot > 0) fileName.substring(lastDot) else ""

                                    // Replace [name] with original name and add counter
                                    val counter = index + 1
                                    patternText.replace("[name]", originalName) + " $counter" + extension
                                }

                                val newPath = if (directory.isNotEmpty()) {
                                    "$directory/$newName"
                                } else {
                                    newName
                                }

                                filePath to newPath
                            }.toMap()

                            val result = fileOperationService.rename(renameTargets)
                            reportOperationResult(result)

                            syncStateAfterChange(result)

                            // Clear selection and hide dialogs
                            selectedFiles = setOf()
                            selectionAnchor = null
                            isActionBarVisible = false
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
                        val targetDirectory = when (val target = targetColumn) {
                            is ColumnType.Directory -> target.data.path
                            is ColumnType.ImagePreview -> getParentPath(target.path)
                            is ColumnType.AudioPreview -> getParentPath(target.path)
                            is ColumnType.VideoPreview -> getParentPath(target.path)
                            is ColumnType.TextEditor -> getParentPath(target.path)
                            is ColumnType.EpubPreview -> getParentPath(target.path)
                            is ColumnType.PdfPreview -> getParentPath(target.path)
                            is ColumnType.SqlitePreview -> getParentPath(target.path)
                            is ColumnType.StructuredPreview -> getParentPath(structuredPreviewSourcePath(target.path) ?: fileSystemProvider.getUserHome())
                            is ColumnType.Terminal -> target.path
                            null -> state.navigationTrees.asReversed()
                                .firstNotNullOfOrNull { tree -> tree.columns.lastOrNull { it is ColumnType.Directory }?.path }
                                ?: fileSystemProvider.getUserHome()
                        }
                        val groupingSources = createFolderFromSelectionPaths
                        val createParentDirectory = if (folder && groupingSources != null) {
                            createFolderParentPath ?: targetDirectory
                        } else {
                            targetDirectory
                        }
                        val result = if (folder) {
                            fileOperationService.createDirectory(createParentDirectory, createItemName)
                        } else {
                            fileOperationService.createFile(createParentDirectory, createItemName)
                        }
                        reportOperationResult(result)
                        if (result.successful > 0) {
                            syncStateAfterChange(result)
                            if (folder && groupingSources != null) {
                                val createdFolderPath = result.pathMappings[""]
                                if (createdFolderPath == null) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Could not locate the new folder")
                                    }
                                } else {
                                    val initialPlan = fileOperationService.plan(
                                        operation = FileOperation.MOVE,
                                        sources = groupingSources,
                                        destinationDirectory = createdFolderPath,
                                        conflictPolicy = ConflictPolicy.ASK
                                    )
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
                                            reportOperationResult(fileOperationService.execute(plan))
                                        }
                                        plan.conflicts.isNotEmpty() -> pendingConflictPlan = plan
                                        else -> executeTransfer(plan, ConflictPolicy.ASK)
                                    }
                                    if (showSelectedFilesDialog && createdFolderPath != null) {
                                        // keep grouping result selected inside the panel
                                        selectedFiles = setOf(createdFolderPath)
                                        selectionAnchor = SelectionAnchor(VIRTUAL_SELECTION_PATH, createdFolderPath)
                                        selectionPanelItemPaths = selectionPanelItemPaths + createdFolderPath
                                        isActionBarVisible = true
                                    }
                                }
                            }
                        }
                        createDialogFolder = null
                        createItemName = ""
                        createFolderFromSelectionPaths = null
                        createFolderParentPath = null
                    }
                )
            }

            if (showTrashDialog) {
                TrashDialog(
                    listing = trashListing,
                    onRestore = { item ->
                        val result = fileOperationService.restore(item.trashedPath, item.originalPath)
                        val needsConflictChoice = result.failures.any {
                            it.message.contains("Destination already exists")
                        }
                        if (needsConflictChoice) {
                            pendingRestoreItem = item
                        } else {
                            reportOperationResult(result)
                            if (result.successful > 0) syncStateAfterChange(result)
                            trashListing = fileOperationService.listTrash()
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
                                var saveFailed = false
                                pendingAction.paths.forEach { path ->
                                    val draft = textEditorDrafts[path]
                                    if (draft?.isDirty == true && !saveTextEditorDraft(path, draft.text)) {
                                        saveFailed = true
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
                            if (pendingClipboardPastePlan == plan) {
                                executeClipboardTransfer(plan, policy)
                            } else {
                                executeTransfer(plan, policy)
                            }
                            pendingClipboardPastePlan = null
                        } else if (restoreItem != null) {
                            val result = fileOperationService.restore(
                                restoreItem.trashedPath,
                                restoreItem.originalPath,
                                policy
                            )
                            reportOperationResult(result)
                            if (result.successful > 0) syncStateAfterChange(result)
                            trashListing = fileOperationService.listTrash()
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
                    isAvailable = fileSystemProvider::isDirectory,
                    onOpen = openDirectoryRoot,
                    onRemove = { path ->
                        persistSettings(settings.copy(
                            favoritePaths = com.github.gavr123456789.katana.data.toggleFavoritePaths(settings.favoritePaths, listOf(path))
                        ))
                    },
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
                        column is ColumnType.SqlitePreview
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
                    val startPx = with(density) { columnStartOffset(columnIndex).toFloat() }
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

                val basePreviewWidth = if (expandedColumnIndex in columns.indices) {
                    savedColumnWidth(expandedColumnIndex)
                } else {
                    normalColumnWidth
                }
                val expansionScrollAllowance =
                    (expandedWidth - basePreviewWidth).coerceAtLeast(48.dp)

                LaunchedEffect(columns.size, expandedColumnIndex, requestedPreviewCloseScrollIdentity) {
                    val focusColumn = requestedPreviewCloseScrollColumnIndex
                    when {
                        focusColumn in columns.indices -> {
                            scrollState.animateScrollTo(columnScrollOffset(focusColumn))
                            requestedPreviewCloseScrollIdentity = null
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
                                fun remapColumnIndex(index: Int): Int =
                                    if (index < 0) -1 else reordered.oldToNewColumnIndices.getOrElse(index) { -1 }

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
                            delay(16)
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
                            delay(16)
                            continue
                        }

                        val strength = maxOf(leftStrength, rightStrength)
                        val distance = direction * (300f + 1500f * strength) * 0.016f
                        val target = (scrollState.value + distance)
                            .toInt()
                            .coerceIn(0, scrollState.maxValue)
                        if (target == scrollState.value) {
                            delay(16)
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
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(scrollState)
                            .padding(containerPadding)
                    ) {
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
                            column is ColumnType.SqlitePreview || column is ColumnType.StructuredPreview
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
                            isFilePreview -> "file_peek_" + columnIndex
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
                            val identity = stableColumnIdentity
                            val transition = identity?.let { closeColumnAndFollowingDependents(state, it) }
                            if (transition != null && identity != null) {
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
                                val directoryIdentity = previewDirectoryColumnIdentity(state, identity)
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
                                    applyFinderState(nextState)
                                }
                            }
                        }
                        val navigateMedia: (String?) -> Unit = { targetPath ->
                            if (targetPath != null) {
                                val identity = stableColumnIdentity
                                val nextState = identity?.let { navigateMediaPreview(state, it, targetPath) }
                                if (identity != null && nextState != null) {
                                    val nextTree = nextState.navigationTrees.firstOrNull { it.id == identity.treeId }
                                    val nextPreview = nextTree?.columns?.firstOrNull { column ->
                                        column.path == targetPath &&
                                            (column is ColumnType.ImagePreview || column is ColumnType.AudioPreview || column is ColumnType.VideoPreview)
                                    }
                                    val nextPreviewIdentity = nextPreview?.let { column ->
                                        navigationColumnIdentityForKey(
                                            nextState,
                                            identity.treeId,
                                            columnStableKey(column)
                                        )
                                    }
                                    if (expandedPreviewIdentity == identity) {
                                        if (nextPreview is ColumnType.ImagePreview && nextPreviewIdentity != null) {
                                            expandedPreviewIdentity = nextPreviewIdentity
                                        } else {
                                            expandedPreviewIdentity = null
                                            restoreFavoritesAfterPreview()
                                        }
                                    }
                                    requestFinderState(nextState) {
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
                        // key by directory path so stable and preview columns never collide
                        val scrollIndicatorPath = (column as? ColumnType.Directory)?.data?.path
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
                                                    settings.directorySortPreferences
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
                                                    items = sortItems(
                                                        loadedData.items,
                                                        inheritedPreference.sortType,
                                                        inheritedPreference.sortOrder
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
                                            isSelectionSuppressed = suppressedDirectorySelectionPath == column.data.path,
                                            isSortBarVisible = if (isFolderPreview) {
                                                keyboardFolderPreviewSortBarVisible
                                            } else {
                                                sortBarVisibleColumnIdentity == stableColumnIdentity
                                            },
                                            isTargetSelected = !isFolderPreview &&
                                                selectedTargetColumnIdentity == stableColumnIdentity,
                                            canCloseTree = startsTree && state.navigationTrees.size > 1,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            onOpenNativeTerminal = {
                                                openNativeTerminal(column.data.path)
                                            },
                                            onItemDoubleClick = { fileItem ->
                                                if (!fileItem.isDirectory) {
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
                                                val isReaderFile = isPdfFile(fileItem) || isEpubFile(fileItem)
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
                                                    keyboardFolderPreviewTarget = item
                                                        ?.takeIf { it.isDirectory }
                                                        ?.let { folder ->
                                                            sourceIdentity?.let { identity ->
                                                                KeyboardFolderPreviewTarget(
                                                                    folderPath = folder.path,
                                                                    sourceColumnIdentity = identity
                                                                )
                                                            }
                                                        }
                                                    keyboardFilePreviewTarget = item
                                                        ?.takeIf { !it.isDirectory }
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
                                                        if (isPdfFile(transition.item) || isEpubFile(transition.item)) {
                                                            requestedKeyboardFocusReaderStage = ReaderFocusStage.OUTLINE
                                                        }
                                                    }
                                                }
                                            },
                                            onItemSelectionClick = { fileItem, additive, rangeSelect ->
                                                if (isFolderPreviewLoading) return@DirectoryColumn
                                                val currentData = if (isFolderPreview) column.data else stableColumnLocation?.let { location ->
                                                    state.navigationTrees[location.treeIndex].columns
                                                        .getOrNull(location.columnIndex) as? ColumnType.Directory
                                                }?.data
                                                if (currentData != null) {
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
                                            },
                                            onItemRightClick = { fileItem ->
                                                if (isFolderPreviewLoading) return@DirectoryColumn
                                                val currentData = if (isFolderPreview) column.data else stableColumnLocation?.let { location ->
                                                    state.navigationTrees[location.treeIndex].columns
                                                        .getOrNull(location.columnIndex) as? ColumnType.Directory
                                                }?.data
                                                if (currentData != null) {
                                                    val update = applySelectionGesture(
                                                        currentPaths = selectedFiles,
                                                        anchor = selectionAnchor,
                                                        directoryPath = currentData.path,
                                                        targetPath = fileItem.path,
                                                        orderedPaths = currentData.items.map { it.path },
                                                        additive = true,
                                                        rangeSelect = false
                                                    )
                                                    selectedFiles = update.selectedPaths
                                                    selectionAnchor = update.anchor
                                                    isActionBarVisible = selectedFiles.isNotEmpty()
                                                }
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
                                                    val identity = stableColumnIdentity
                                                    selectedTargetColumnIdentity = if (selectedTargetColumnIdentity == identity) {
                                                        null
                                                    } else {
                                                        identity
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
                                            onCopyColumn = {
                                                if (isFolderPreview) {
                                                    val (target, opened) = openFolderPreview()
                                                        ?: return@DirectoryColumn
                                                    val identity = opened.openedColumnIdentity
                                                        ?: return@DirectoryColumn
                                                    val location = navigationTreeColumnLocation(opened.state, identity)
                                                        ?: return@DirectoryColumn
                                                    val sourceTree = opened.state.navigationTrees[location.treeIndex]
                                                    val nextState = duplicateNavigationTreeFromColumn(opened.state, identity)
                                                        ?: return@DirectoryColumn
                                                    val duplicateTreeId =
                                                        (opened.state.navigationTrees.maxOfOrNull { it.id } ?: 0L) + 1L
                                                    val copiedWidths = sourceTree.columns.drop(location.columnIndex).mapNotNull { copiedColumn ->
                                                        val width = columnWidthOverrides[
                                                            navigationColumnWidthKey(sourceTree.id, columnStableKey(copiedColumn))
                                                        ] ?: return@mapNotNull null
                                                        navigationColumnWidthKey(duplicateTreeId, columnStableKey(copiedColumn)) to width
                                                    }.toMap()
                                                    if (copiedWidths.isNotEmpty()) {
                                                        columnWidthOverrides = columnWidthOverrides + copiedWidths
                                                    }
                                                    requestFinderState(nextState) {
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
                                                    val nextState = duplicateNavigationTreeFromColumn(state, identity)
                                                        ?: return@DirectoryColumn
                                                    val duplicateTreeId =
                                                        (state.navigationTrees.maxOfOrNull { it.id } ?: 0L) + 1L
                                                    val copiedWidths = sourceTree.columns.drop(location.columnIndex).mapNotNull { copiedColumn ->
                                                        val width = columnWidthOverrides[
                                                            navigationColumnWidthKey(sourceTree.id, columnStableKey(copiedColumn))
                                                        ] ?: return@mapNotNull null
                                                        navigationColumnWidthKey(duplicateTreeId, columnStableKey(copiedColumn)) to width
                                                    }.toMap()
                                                    if (copiedWidths.isNotEmpty()) {
                                                        columnWidthOverrides = columnWidthOverrides + copiedWidths
                                                    }
                                                    requestFinderState(nextState)
                                                }
                                            },
                                            collapsedGroupTitles = settings.collapsedDirectoryGroups[column.data.path]
                                                .orEmpty()[column.data.sortType.name].orEmpty().toSet(),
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
                                                        items = sortItems(column.data.items, sortType, sortOrder)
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
                                            onScrollProgressChange = { progress ->
                                                scrollIndicatorPath?.let { path ->
                                                    directoryScrollProgress = if (progress == null) {
                                                        directoryScrollProgress - path
                                                    } else {
                                                        directoryScrollProgress + (path to progress)
                                                    }
                                                }
                                            },
                                            onScrollControllerChange = { controller ->
                                                scrollIndicatorPath?.let { path ->
                                                    directoryScrollControllers = if (controller == null) {
                                                        directoryScrollControllers - path
                                                    } else {
                                                        directoryScrollControllers + (path to controller)
                                                    }
                                                }
                                            },
                                            onRequestDirectoryAccess = onRequestDirectoryAccess?.let { requestAccess ->
                                                { requestAccess(openDirectoryRoot) }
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
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity = if (selectedTargetColumnIdentity == stableColumnIdentity) {
                                                    null
                                                } else {
                                                    stableColumnIdentity
                                                }
                                            },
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
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.AudioPreview -> {
                                        KiteMediaPreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            isVideo = false,
                                            isExpanded = isExpandedColumn,
                                            fileSystemProvider = fileSystemProvider,
                                            initialPlaybackPositionMs = audioPlaybackPositions[column.path] ?: 0L,
                                            savedMediaProgress = mediaProgress,
                                            onMediaProgressChanged = recordMediaProgress,
                                            onPlaybackPositionChanged = { positionMs ->
                                                updateMediaPlaybackPosition(column.path, positionMs)
                                            },
                                            onPlaybackPositionFinalized = { positionMs ->
                                                finalizeMediaPlaybackPosition(column.path, positionMs, SavedColumnType.AUDIO)
                                            },
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            canNavigatePrevious = mediaNavigation?.previousPath != null,
                                            canNavigateNext = mediaNavigation?.nextPath != null,
                                            onNavigatePrevious = { navigateMedia(mediaNavigation?.previousPath) },
                                            onNavigateNext = { navigateMedia(mediaNavigation?.nextPath) },
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                }
                                            },
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity = if (selectedTargetColumnIdentity == stableColumnIdentity) {
                                                    null
                                                } else {
                                                    stableColumnIdentity
                                                }
                                            },
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    activateColumn(identity, getParentPath(column.path))
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
                                            keyboardShortcutsEnabled = fileShortcutsEnabled
                                        )
                                    }
                                    is ColumnType.VideoPreview -> {
                                        KiteMediaPreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            isVideo = true,
                                            isExpanded = isExpandedColumn,
                                            fileSystemProvider = fileSystemProvider,
                                            initialPlaybackPositionMs = audioPlaybackPositions[column.path] ?: 0L,
                                            savedMediaProgress = mediaProgress,
                                            onMediaProgressChanged = recordMediaProgress,
                                            onPlaybackPositionChanged = { positionMs ->
                                                updateMediaPlaybackPosition(column.path, positionMs)
                                            },
                                            onPlaybackPositionFinalized = { positionMs ->
                                                finalizeMediaPlaybackPosition(column.path, positionMs, SavedColumnType.VIDEO)
                                            },
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            canNavigatePrevious = mediaNavigation?.previousPath != null,
                                            canNavigateNext = mediaNavigation?.nextPath != null,
                                            onNavigatePrevious = { navigateMedia(mediaNavigation?.previousPath) },
                                            onNavigateNext = { navigateMedia(mediaNavigation?.nextPath) },
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                }
                                            },
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity = if (selectedTargetColumnIdentity == stableColumnIdentity) {
                                                    null
                                                } else {
                                                    stableColumnIdentity
                                                }
                                            },
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    activateColumn(identity, getParentPath(column.path))
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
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
                                    is ColumnType.EpubPreview -> {
                                        PdfPreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            fileSystemProvider = fileSystemProvider,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity =
                                                    if (selectedTargetColumnIdentity == stableColumnIdentity) null
                                                    else stableColumnIdentity
                                            },
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    activateColumn(identity, getParentPath(column.path))
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                    requestedKeyboardFocusReaderStage = null
                                                }
                                            },
                                            onKeyboardOutlineLeft = {
                                                requestKeyboardFocusBeforeReader(columnIndex)
                                            },
                                            keyboardShortcutsEnabled = fileShortcutsEnabled,
                                            keyboardFocusStage = requestedKeyboardFocusReaderStage,
                                            savedMediaProgress = mediaProgress,
                                            onMediaProgressChanged = recordMediaProgress
                                        )
                                    }
                                    is ColumnType.PdfPreview -> {
                                        PdfPreviewColumn(
                                            path = column.path,
                                            fileName = column.fileName,
                                            fileSystemProvider = fileSystemProvider,
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity =
                                                    if (selectedTargetColumnIdentity == stableColumnIdentity) null
                                                    else stableColumnIdentity
                                            },
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    activateColumn(identity, getParentPath(column.path))
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                    requestedKeyboardFocusReaderStage = null
                                                }
                                            },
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
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = onTreeDragChanged,
                                            onHeaderClick = {
                                                selectedTargetColumnIdentity =
                                                    if (selectedTargetColumnIdentity == stableColumnIdentity) null
                                                    else stableColumnIdentity
                                            },
                                            onHeaderRightClick = {
                                                stableColumnIdentity?.let { identity ->
                                                    activateColumn(identity, getParentPath(column.path))
                                                }
                                            },
                                            onExpandClick = togglePreviewExpansion,
                                            onCloseRequest = closePreviewColumn,
                                            onDeleteRequest = { requestDeletePaths(listOf(column.path)) },
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                }
                                            },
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
                                            isExpanded = isExpandedColumn,
                                            isTargetSelected = selectedTargetColumnIdentity == stableColumnIdentity,
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            treeIndex = treeIndex,
                                            onTreeDragChanged = if (isStructuredPreview) ({ _, _, _ -> }) else onTreeDragChanged,
                                            onHeaderClick = if (isStructuredPreview) ({}) else {
                                                {
                                                    selectedTargetColumnIdentity =
                                                        if (selectedTargetColumnIdentity == stableColumnIdentity) null
                                                        else stableColumnIdentity
                                                }
                                            },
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
                                            shouldRequestKeyboardFocus = requestedKeyboardFocusPreviewIdentity ==
                                                navigationColumnIdentityForColumn(state, columnIndex),
                                            onKeyboardFocusRequestConsumed = {
                                                if (requestedKeyboardFocusPreviewIdentity ==
                                                    navigationColumnIdentityForColumn(state, columnIndex)
                                                ) {
                                                    requestedKeyboardFocusPreviewIdentity = null
                                                }
                                            },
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
                                        LocalTerminalColumn(
                                            path = column.path,
                                            outputHistory = state.terminalStates[column.path]?.outputHistory ?: emptyList(),
                                            dimensions = dimensions,
                                            shape = columnShape,
                                            onStateChange = { newHistory ->
                                                val identity = stableColumnIdentity ?: return@LocalTerminalColumn
                                                updateTerminalNavigationTransition(
                                                    state = state,
                                                    terminalIdentity = identity,
                                                    outputHistory = newHistory
                                                )?.let { nextState ->
                                                    requestFinderState(nextState)
                                                }

                                                coroutineScope.launch {
                                                    database.updateTerminalState(column.path, newHistory)
                                                }
                                            },
                                            onClose = {
                                                stableColumnIdentity?.let { identity ->
                                                    closeColumnAndFollowingDependents(state, identity)
                                                }
                                                    ?.state
                                                    ?.let(::requestFinderState)
                                            }
                                        )
                                    }
                                    }
                                    }
                                    if (canShowColumnResizeStrip) {
                                        resizeHandleIdentity?.let { identity ->
                                            ColumnResizeHandle(
                                                identity = identity,
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .fillMaxHeight()
                                                    .width(columnResizeHandleWidth)
                                                    .clip(columnShape),
                                                scrollIndicator = scrollIndicatorPath?.let(directoryScrollProgress::get),
                                                onScrollToFraction = scrollIndicatorPath?.let(directoryScrollControllers::get) ?: {},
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
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column {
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
                    Text(
                        text = displayedActivePath,
                        modifier = Modifier.weight(1f).clickable(onClickLabel = "Copy path") {
                            clipboardManager.setText(AnnotatedString(displayedActivePath))
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Path copied to clipboard")
                            }
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.headerTextSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onRequestDirectoryAccess != null) {
                        IconButton(
                            onClick = { onRequestDirectoryAccess(openDirectoryRoot) },
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                Icons.Filled.FolderOpen,
                                contentDescription = "Choose folder from Files",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    IconButton(
                        onClick = { createDialogFolder = false; createItemName = "" },
                        modifier = Modifier.size(dimensions.headerButtonSize)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.NoteAdd,
                            contentDescription = "Create file",
                            modifier = Modifier.size(dimensions.headerIconSize)
                        )
                    }
                    IconButton(
                        onClick = { createDialogFolder = true; createItemName = "" },
                        modifier = Modifier.size(dimensions.headerButtonSize)
                    ) {
                        Icon(
                            Icons.Filled.CreateNewFolder,
                            contentDescription = "Create folder",
                            modifier = Modifier.size(dimensions.headerIconSize)
                        )
                    }
                    IconButton(
                        onClick = {
                            trashListing = fileOperationService.listTrash()
                            showTrashDialog = true
                        },
                        modifier = Modifier.size(dimensions.headerButtonSize)
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Open trash",
                            modifier = Modifier.size(dimensions.headerIconSize)
                        )
                    }
                    IconButton(
                        onClick = { showThemeDialog = true },
                        modifier = Modifier.size(dimensions.headerButtonSize)
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Choose theme",
                            modifier = Modifier.size(dimensions.headerIconSize)
                        )
                    }
                }

                SqliteDatabaseBar(
                    state = activeSqliteEditorState,
                    dimensions = dimensions,
                    onAction = requestSqliteEditorAction
                )
                }
            }
            }
            if (showThemeDialog) {
                AlertDialog(
                    onDismissRequest = { showThemeDialog = false },
                    title = { Text("Theme") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppTheme.entries.forEach { themeOption ->
                                TextButton(
                                    onClick = {
                                        if (settings.theme != themeOption.id) {
                                            persistSettings(settings.copy(theme = themeOption.id))
                                        }
                                        showThemeDialog = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (themeOption == currentTheme) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(themeOption.label)
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { showThemeDialog = false }) {
                            Text("Close")
                        }
                    }
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
