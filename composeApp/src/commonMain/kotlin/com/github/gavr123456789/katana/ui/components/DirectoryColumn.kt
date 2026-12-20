package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.data.withPinnedEntriesFirst
import com.github.gavr123456789.katana.isMacOS
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import com.github.gavr123456789.katana.models.navigationTreeIndexForKey
import com.github.gavr123456789.katana.models.FileKeyboardCommand
import com.github.gavr123456789.katana.models.fileKeyboardCommand
import com.github.gavr123456789.katana.models.selectAllPaths
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.isStructuredTreePath
import com.github.gavr123456789.katana.models.DirectoryKeyboardTarget
import com.github.gavr123456789.katana.models.directoryGroupingLayout
import com.github.gavr123456789.katana.models.nextDirectoryKeyboardTarget
import com.github.gavr123456789.katana.models.firstFocusableDirectoryItemIndex
import com.github.gavr123456789.katana.models.toggleCollapsedDirectoryGroup
import com.github.gavr123456789.katana.models.isToggleAllDirectoryGroupsShortcut
import com.github.gavr123456789.katana.models.toggleAllCollapsedDirectoryGroups
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.isLetterCodePoint
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private data class DirectoryDisplayItem(
    val sourceIndex: Int,
    val item: FileSystemItem
)

private fun printableCharacter(event: KeyEvent): String? {
    if (event.type != KeyEventType.KeyDown || event.isAltPressed || event.isCtrlPressed || event.isMetaPressed) return null
    if (event.key == Key.Spacebar ||
        event.key == Key.DirectionLeft ||
        event.key == Key.DirectionRight ||
        event.key == Key.DirectionUp ||
        event.key == Key.DirectionDown
    ) return null
    val codePoint = event.utf16CodePoint
    if (codePoint < 0x20 || codePoint > 0x10FFFF || codePoint in 0x7F..0x9F) return null
    if (!isLetterCodePoint(codePoint)) return null

    return if (codePoint <= 0xFFFF) {
        codePoint.toChar().toString()
    } else {
        val adjustedCodePoint = codePoint - 0x10000
        val highSurrogate = ((adjustedCodePoint shr 10) + 0xD800).toChar()
        val lowSurrogate = ((adjustedCodePoint and 0x3FF) + 0xDC00).toChar()
        "$highSurrogate$lowSurrogate"
    }
}

data class DirectoryColumnState(
    val columnData: ColumnData,
    val fileSystemProvider: FileSystemProvider?,
    val cachedRecursiveDirectorySizes: Map<String, Long>,
    val columnTitle: String,
    val columnSubtitle: String? = null,
    val selectedIndex: Int,
    val selectedFiles: Set<String>,
    val pendingItemPaths: Set<String> = emptySet(),
    val isSelectionSuppressed: Boolean,
    val isSortBarVisible: Boolean,
    val isTargetSelected: Boolean,
    val dimensions: UiDimensions,
    val shape: Shape,
    val isNotesPreviewAvailable: Boolean = false,
    val shouldRequestKeyboardFocus: Boolean,
    val requestFirstItemKeyboardFocus: Boolean,
    val fileShortcutsEnabled: Boolean,
    val treeIndex: Int,
    val isTreeRoot: Boolean,
    val canCloseTree: Boolean,
    val collapsedGroupTitles: Set<String>,
    val pinnedItemPaths: Set<String> = emptySet(),
    val horizontalScrollOffset: () -> Int = { 0 },
    val isLoading: Boolean = false,
    val isHeaderVisible: Boolean = true,
    val revealItemPath: String? = null,
    val graphChildPaths: Set<String> = emptySet(),
    val graphChildColors: Map<String, Color> = emptyMap(),
    val rowAnchorScopeKey: String? = null,
    val isTreeDragEnabled: Boolean = true
)

interface DirectoryColumnActions {
    val onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit
    val onShowNotesPreview: () -> Unit get() = {}
    val onKeyboardFocusRequestConsumed: () -> Unit
    val onKeyboardFocusGained: () -> Unit
    val onKeyboardFocusLeft: () -> Unit
    val onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit
    val onKeyboardNavigateRight: (FileSystemItem) -> Boolean get() = { false }
    val onFileShortcut: (FileKeyboardCommand) -> Unit
    val onTreeShortcut: (Int) -> Boolean
    val onItemClick: (Int, FileSystemItem, Boolean) -> Unit
    val onItemSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit
    val onItemRightClick: (FileSystemItem) -> Unit
    val onItemMiddleClick: (FileSystemItem) -> Unit get() = {}
    val onItemDoubleClick: (FileSystemItem) -> Unit
    val onActivateDirectory: () -> Unit
    val onSelectAllItems: (List<String>) -> Unit
    val onClearSelection: () -> Unit
    val onHeaderClick: () -> Unit
    val onHeaderRightClick: () -> Unit
    val onTreeColumnCenter: (Int, Float) -> Unit
    val onTreeDragChanged: (Int, Float, Boolean) -> Unit
    val onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit
    val onOpenTerminal: () -> Unit
    val onOpenNativeTerminal: () -> Unit
    val onCloseColumn: () -> Unit
    val onSortChange: (SortType) -> Unit
    val onCollapsedGroupTitlesChange: (Set<String>) -> Unit
    val onScrollHorizontally: (Float) -> Unit
    val onDragHorizontally: (Float) -> Unit get() = {}
    val onDragReleased: (Float) -> Unit get() = {}
    val onScrollProgressChange: (ColumnScrollIndicator?) -> Unit get() = {}
    val onScrollControllerChange: (((Float) -> Unit)?) -> Unit get() = {}
    val onRevealItemConsumed: () -> Unit get() = {}
    val onOpenGraphChild: ((FileSystemItem) -> Unit)? get() = null
    val onGraphRowAnchorChange: ((String, String, Offset) -> Unit)? get() = null
    val onColumnHoverChange: ((Boolean) -> Unit)? get() = null
}

@Composable
fun DirectoryColumn(
    state: DirectoryColumnState,
    actions: DirectoryColumnActions
) {
    val cachedRecursiveDirectorySizes = state.cachedRecursiveDirectorySizes
    val canCloseTree = state.canCloseTree
    val collapsedGroupTitles = state.collapsedGroupTitles
    val columnData = state.columnData
    val columnSubtitle = state.columnSubtitle
    val columnTitle = state.columnTitle
    val dimensions = state.dimensions
    val fileShortcutsEnabled = state.fileShortcutsEnabled
    val fileSystemProvider = state.fileSystemProvider
    val graphChildColors = state.graphChildColors
    val graphChildPaths = state.graphChildPaths
    val horizontalScrollOffset = state.horizontalScrollOffset
    val isHeaderVisible = state.isHeaderVisible
    val isLoading = state.isLoading
    val isNotesPreviewAvailable = state.isNotesPreviewAvailable
    val isSelectionSuppressed = state.isSelectionSuppressed
    val isSortBarVisible = state.isSortBarVisible
    val isTargetSelected = state.isTargetSelected
    val isTreeDragEnabled = state.isTreeDragEnabled
    val isTreeRoot = state.isTreeRoot
    val onActivateDirectory = actions.onActivateDirectory
    val onClearSelection = actions.onClearSelection
    val onCloseColumn = actions.onCloseColumn
    val onCollapsedGroupTitlesChange = actions.onCollapsedGroupTitlesChange
    val onColumnHoverChange = actions.onColumnHoverChange
    val onCopyColumn = actions.onCopyColumn
    val onDragHorizontally = actions.onDragHorizontally
    val onDragReleased = actions.onDragReleased
    val onFileShortcut = actions.onFileShortcut
    val onGraphRowAnchorChange = actions.onGraphRowAnchorChange
    val onHeaderClick = actions.onHeaderClick
    val onHeaderRightClick = actions.onHeaderRightClick
    val onItemClick = actions.onItemClick
    val onItemDoubleClick = actions.onItemDoubleClick
    val onItemMiddleClick = actions.onItemMiddleClick
    val onItemRightClick = actions.onItemRightClick
    val onItemSelectionClick = actions.onItemSelectionClick
    val onKeyboardFocusGained = actions.onKeyboardFocusGained
    val onKeyboardFocusLeft = actions.onKeyboardFocusLeft
    val onKeyboardFocusRequestConsumed = actions.onKeyboardFocusRequestConsumed
    val onKeyboardFocusedItemChanged = actions.onKeyboardFocusedItemChanged
    val onKeyboardNavigateRight = actions.onKeyboardNavigateRight
    val onOpenGraphChild = actions.onOpenGraphChild
    val onOpenNativeTerminal = actions.onOpenNativeTerminal
    val onOpenTerminal = actions.onOpenTerminal
    val onRecursiveDirectorySizesCalculated = actions.onRecursiveDirectorySizesCalculated
    val onRevealItemConsumed = actions.onRevealItemConsumed
    val onScrollControllerChange = actions.onScrollControllerChange
    val onScrollHorizontally = actions.onScrollHorizontally
    val onScrollProgressChange = actions.onScrollProgressChange
    val onSelectAllItems = actions.onSelectAllItems
    val onShowNotesPreview = actions.onShowNotesPreview
    val onSortChange = actions.onSortChange
    val onTreeColumnCenter = actions.onTreeColumnCenter
    val onTreeDragChanged = actions.onTreeDragChanged
    val onTreeShortcut = actions.onTreeShortcut
    val pendingItemPaths = state.pendingItemPaths
    val pinnedItemPaths = state.pinnedItemPaths
    val requestFirstItemKeyboardFocus = state.requestFirstItemKeyboardFocus
    val revealItemPath = state.revealItemPath
    val rowAnchorScopeKey = state.rowAnchorScopeKey
    val selectedFiles = state.selectedFiles
    val selectedIndex = state.selectedIndex
    val shape = state.shape
    val shouldRequestKeyboardFocus = state.shouldRequestKeyboardFocus
    val treeIndex = state.treeIndex

    val listState = rememberLazyListState()
    var isMouseInsideColumn by remember(columnData.path) { mutableStateOf(false) }
    val focusRequester = remember(columnData.path) { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val keyboardScope = rememberCoroutineScope()
    var keyboardFocusedIndex by remember(columnData.path) { mutableIntStateOf(selectedIndex) }
    var hasKeyboardFocus by remember(columnData.path) { mutableStateOf(false) }
    var isKeyboardNavigationActive by remember(columnData.path) { mutableStateOf(false) }
    var shortcutKeysDown by remember(columnData.path) { mutableStateOf(setOf<Key>()) }
    var headerLeftInWindow by remember(columnData.path) { mutableFloatStateOf(0f) }
    var focusedGroupHeaderTitle by remember(columnData.path) { mutableStateOf<String?>(null) }
    var filterQuery by remember(columnData.path) { mutableStateOf("") }
    var isFilterOpen by remember(columnData.path) { mutableStateOf(false) }
    var isFilterInputFocused by remember(columnData.path) { mutableStateOf(false) }
    val filterFocusRequester = remember(columnData.path) { FocusRequester() }
    val isSizeSortActive = columnData.sortType == SortType.SIZE && columnData.sortOrder != SortOrder.NONE
    val itemSizeState = rememberDirectorySizeState(
        path = columnData.path,
        items = columnData.items,
        cachedSizes = cachedRecursiveDirectorySizes,
        isSizeSortActive = isSizeSortActive,
        fileSystemProvider = fileSystemProvider,
        onSizesCalculated = onRecursiveDirectorySizesCalculated
    )
    val recursiveItemSizes = itemSizeState.sizes
    val orderedEntries = remember(
        columnData.items,
        recursiveItemSizes,
        columnData.sortType,
        columnData.sortOrder,
        pinnedItemPaths
    ) {
        val entries = columnData.items.mapIndexed { index, item -> DirectoryDisplayItem(index, item) }
        val ordered = if (columnData.sortType != SortType.SIZE || columnData.sortOrder == SortOrder.NONE) {
            entries
        } else {
            val comparator = compareBy<DirectoryDisplayItem> {
                recursiveItemSizes?.get(it.item.path) ?: it.item.size
            }.thenBy { it.item.name.lowercase() }
            val directories = entries.filter { it.item.isDirectory }.sortedWith(comparator)
            val files = entries.filterNot { it.item.isDirectory }.sortedWith(comparator)
            if (columnData.sortOrder == SortOrder.DESCENDING) {
                directories.reversed() + files.reversed()
            } else {
                directories + files
            }
        }
        withPinnedEntriesFirst(ordered, pinnedItemPaths) { it.item.path }
    }
    val displayedEntries = remember(orderedEntries, filterQuery) {
        orderedEntries.filter { entry ->
            filterQuery.isEmpty() || entry.item.name.contains(filterQuery, ignoreCase = true)
        }
    }
    val displayedItems = remember(displayedEntries) { displayedEntries.map { it.item } }
    val emptyDirectories = rememberEmptyDirectories(
        path = columnData.path,
        items = columnData.items,
        isLoading = isLoading,
        listState = listState,
        fileSystemProvider = fileSystemProvider
    )

    val shouldGroup = columnData.sortType == SortType.DATE || columnData.sortType == SortType.TYPE
    val groupingLayout = remember(
        displayedItems,
        columnData.sortType,
        collapsedGroupTitles,
        pinnedItemPaths
    ) {
        directoryGroupingLayout(
            displayedItems,
            columnData.sortType,
            collapsedGroupTitles,
            pinnedItemPaths
        )
    }
    val density = LocalDensity.current
    val itemHeightsPx = remember(columnData.path) { mutableStateMapOf<String, Int>() }
    val defaultFileRowHeightPx = with(density) {
        val textHeight = (dimensions.contentTextSize.value * 1.4f).dp
        (maxOf(dimensions.iconSize, textHeight) + dimensions.rowVerticalPadding * 2).toPx()
    }
    val defaultGroupHeaderHeightPx = with(density) { (18.dp + 8.dp).toPx() }
    val collapsedItemKeys = remember(groupingLayout, collapsedGroupTitles, displayedEntries) {
        if (!shouldGroup) {
            emptySet()
        } else {
            groupingLayout.groups
                .filter { it.title in collapsedGroupTitles }
                .flatMap { group -> group.itemIndices.map { index -> displayedEntries[index].item.path } }
                .toSet()
        }
    }
    val lazyItemKeys = remember(displayedEntries, shouldGroup, groupingLayout, columnData.sortType) {
        when {
            columnData.items.isEmpty() -> listOf("directory_empty_state")
            displayedEntries.isEmpty() -> listOf("directory_filter_empty_state")
            !shouldGroup -> displayedEntries.map { it.item.path }
            else -> groupingLayout.groups.flatMap { group ->
                listOf("group_header:${columnData.sortType.name}:${group.title}") +
                    group.itemIndices.map { index -> displayedEntries[index].item.path }
            }
        }
    }
    LaunchedEffect(lazyItemKeys) {
        itemHeightsPx.keys.retainAll(lazyItemKeys.toSet())
    }
    fun rememberItemHeight(key: String, heightPx: Int) {
        if (heightPx > 0 && itemHeightsPx[key] != heightPx) itemHeightsPx[key] = heightPx
    }

    fun directoryMetrics(heights: Map<String, Int>): DirectoryItemMetrics {
        return DirectoryItemMetrics(
            lazyItemKeys = lazyItemKeys,
            collapsedItemKeys = collapsedItemKeys,
            heights = heights,
            defaultFileRowHeightPx = defaultFileRowHeightPx,
            defaultGroupHeaderHeightPx = defaultGroupHeaderHeightPx
        )
    }

    val groupedItems = groupingLayout.groups
    val groupHeaderFocusRequesters = remember(columnData.path, groupedItems.map { it.title }) {
        groupedItems.associate { it.title to FocusRequester() }
    }
    val visibleFileLazyIndices = remember(groupingLayout) {
        groupingLayout.visibleItemIndices
            .mapNotNull(groupingLayout.lazyIndexByItemIndex::get)
            .toSet()
    }
    fun toggleGroup(title: String) {
        onCollapsedGroupTitlesChange(toggleCollapsedDirectoryGroup(collapsedGroupTitles, title))
    }

    fun scrollToFraction(fraction: Float) {
        keyboardScope.launch {
            val layoutInfo = listState.layoutInfo
            val heights = itemHeightsPx.toMap()
            val metrics = directoryMetrics(heights).let { layoutInfo.scrollMetrics(it) } ?: return@launch
            val clampedFraction = fraction.coerceIn(0f, 1f)
            if (clampedFraction <= 0f) {
                listState.scrollToItem(0, 0)
                return@launch
            }
            if (clampedFraction >= 1f) {
                listState.scrollToItem(layoutInfo.totalItemsCount - 1, Int.MAX_VALUE)
                return@launch
            }
            val targetScrollPx = clampedFraction * metrics.maxScrollPx
            val itemSpacingPx = layoutInfo.mainAxisItemSpacing.toFloat()
            var prefixPx = 0f
            for (itemIndex in 0 until layoutInfo.totalItemsCount) {
                val itemHeightPx = directoryMetrics(heights).itemHeightAt(itemIndex).toFloat()
                if (targetScrollPx < prefixPx + itemHeightPx) {
                    val targetOffsetPx = targetScrollPx - prefixPx
                    listState.scrollToItem(itemIndex, targetOffsetPx.roundToInt().coerceAtLeast(0))
                    return@launch
                }
                prefixPx += itemHeightPx + itemSpacingPx
            }
            listState.scrollToItem(layoutInfo.totalItemsCount - 1, Int.MAX_VALUE)
        }
    }

    // share scroll position and jump action with the combined resize strip
    DisposableEffect(columnData.path) {
        onScrollControllerChange(::scrollToFraction)
        onDispose {
            onScrollControllerChange(null)
        }
    }

    val currentOnScrollProgressChange by rememberUpdatedState(onScrollProgressChange)
    LaunchedEffect(listState) {
        snapshotFlow { Triple(listState.layoutInfo, itemHeightsPx.toMap(), isMouseInsideColumn) }.collect { (layoutInfo, heights, mouseInside) ->
            currentOnScrollProgressChange(
                layoutInfo.scrollMetrics(directoryMetrics(heights))?.let { metrics ->
                    ColumnScrollIndicator(
                        progress = metrics.progress,
                        thumbFraction = metrics.thumbFraction,
                        isVisible = mouseInside
                    )
                }
            )
        }
    }

    LaunchedEffect(columnData.path) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(revealItemPath, groupingLayout, filterQuery) {
        if (revealItemPath == null) return@LaunchedEffect
        val displayIndex = displayedItems.indexOfFirst { it.path == revealItemPath }
        if (displayIndex < 0 && filterQuery.isNotEmpty()) {
            filterQuery = ""
            isFilterOpen = false
            return@LaunchedEffect
        }
        val collapsedGroup = groupingLayout.groups.firstOrNull {
            it.title in collapsedGroupTitles && displayIndex in it.itemIndices
        }
        if (collapsedGroup != null) {
            onCollapsedGroupTitlesChange(collapsedGroupTitles - collapsedGroup.title)
            return@LaunchedEffect
        }
        groupingLayout.lazyIndexByItemIndex[displayIndex]?.let { listState.scrollToItem(it) }
        if (displayIndex >= 0) {
            focusedGroupHeaderTitle = null
            keyboardFocusedIndex = displayIndex
        }
        onRevealItemConsumed()
    }
    LaunchedEffect(isFilterOpen) {
        if (isFilterOpen) filterFocusRequester.requestFocus()
    }
    LaunchedEffect(shouldRequestKeyboardFocus, requestFirstItemKeyboardFocus, isWindowFocused) {
        if (shouldRequestKeyboardFocus && isWindowFocused) {
            if (requestFirstItemKeyboardFocus) {
                firstFocusableDirectoryItemIndex(groupingLayout)?.let { firstItemIndex ->
                    listState.scrollToItem(groupingLayout.lazyIndexByItemIndex[firstItemIndex] ?: 0)
                    focusedGroupHeaderTitle = null
                    keyboardFocusedIndex = firstItemIndex
                    isKeyboardNavigationActive = true
                    onKeyboardFocusedItemChanged(displayedItems.getOrNull(firstItemIndex))
                }
            } else {
                isKeyboardNavigationActive = true
            }
            while (!focusRequester.requestFocus()) {
                delay(16)
            }
            onKeyboardFocusRequestConsumed()
        }
    }

    LaunchedEffect(fileShortcutsEnabled) {
        if (!fileShortcutsEnabled) shortcutKeysDown = emptySet()
    }

    LaunchedEffect(displayedEntries, columnData.sortType, selectedIndex) {
        if (hasKeyboardFocus && isKeyboardNavigationActive &&
            keyboardFocusedIndex in groupingLayout.visibleItemIndices
        ) {
            return@LaunchedEffect
        }
        val focusedHeaderStillExists = groupedItems.any { it.title == focusedGroupHeaderTitle }
        val selectedDisplayIndex = displayedEntries.indexOfFirst { it.sourceIndex == selectedIndex }
        if (focusedHeaderStillExists) {
            keyboardFocusedIndex = -1
        } else if (selectedDisplayIndex in groupingLayout.visibleItemIndices) {
            focusedGroupHeaderTitle = null
            keyboardFocusedIndex = selectedDisplayIndex
        } else if (selectedDisplayIndex >= 0) {
            val selectedCollapsedGroup = groupedItems.firstOrNull { group ->
                group.title in collapsedGroupTitles && selectedDisplayIndex in group.itemIndices
            }
            focusedGroupHeaderTitle = selectedCollapsedGroup?.title
            keyboardFocusedIndex = if (selectedCollapsedGroup == null) selectedDisplayIndex else -1
        } else {
            focusedGroupHeaderTitle = null
            keyboardFocusedIndex = -1
        }
    }

    fun focusedItem(): FileSystemItem? =
        keyboardFocusedIndex.takeIf { it in groupingLayout.visibleItemIndices }
            ?.let(displayedItems::getOrNull)

    fun keepKeyboardFocusVisible(itemIndex: Int, sourceLazyIndex: Int?, direction: Int) {
        val targetLazyIndex = groupingLayout.lazyIndexByItemIndex[itemIndex] ?: return
        keyboardScope.keepKeyboardItemVisible(
            listState = listState,
            targetIndex = targetLazyIndex,
            sourceIndex = sourceLazyIndex,
            direction = direction,
            canCountItem = visibleFileLazyIndices::contains
        )
    }

    fun focusGroupHeader(title: String) {
        val headerLazyIndex = groupingLayout.headerLazyIndexByTitle[title] ?: return
        isKeyboardNavigationActive = true
        keyboardFocusedIndex = -1
        focusedGroupHeaderTitle = title
        onKeyboardFocusedItemChanged(null)
        keyboardScope.launch {
            listState.animateScrollToItem(headerLazyIndex)
            groupHeaderFocusRequesters[title]?.requestFocus()
        }
    }

    fun focusItemRow(itemIndex: Int, sourceLazyIndex: Int?, direction: Int): Boolean {
        if (itemIndex !in groupingLayout.visibleItemIndices) return false
        isKeyboardNavigationActive = true
        focusedGroupHeaderTitle = null
        keyboardFocusedIndex = itemIndex
        focusRequester.requestFocus()
        val item = displayedEntries[itemIndex].item
        onKeyboardFocusedItemChanged(item)
        keepKeyboardFocusVisible(itemIndex, sourceLazyIndex, direction)
        return true
    }

    fun moveKeyboardFocus(direction: Int, shift: Boolean, additive: Boolean): Boolean {
        val focusedHeaderTitle = focusedGroupHeaderTitle
        val sourceLazyIndex = if (focusedHeaderTitle != null) {
            groupingLayout.headerLazyIndexByTitle[focusedHeaderTitle]
        } else {
            groupingLayout.lazyIndexByItemIndex[keyboardFocusedIndex]
        }
        return when (val target = nextDirectoryKeyboardTarget(
            groupingLayout,
            focusedHeaderTitle,
            keyboardFocusedIndex,
            direction
        ) ?: return false) {
            is DirectoryKeyboardTarget.GroupHeader -> {
                focusGroupHeader(target.title)
                true
            }
            is DirectoryKeyboardTarget.Item -> {
                if (!focusItemRow(target.itemIndex, sourceLazyIndex, direction)) return false
                val item = displayedEntries[target.itemIndex].item
                if (shift) onItemSelectionClick(item, additive, true)
                true
            }
        }
    }

    LaunchedEffect(groupingLayout, collapsedGroupTitles) {
        val focusedHeaderStillExists = groupedItems.any { it.title == focusedGroupHeaderTitle }
        if (!focusedHeaderStillExists) {
            val collapsedGroupContainingFocus = groupedItems.firstOrNull { group ->
                group.title in collapsedGroupTitles && keyboardFocusedIndex in group.itemIndices
            }
            collapsedGroupContainingFocus?.let { focusGroupHeader(it.title) }
        }
    }

    fun closeFilter() {
        filterQuery = ""
        isFilterOpen = false
        isFilterInputFocused = false
        focusedGroupHeaderTitle = null
        focusRequester.requestFocus()
    }

    val handleKeyboardEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type == KeyEventType.KeyUp) {
            shortcutKeysDown = shortcutKeysDown - event.key
            false
        } else if (event.type != KeyEventType.KeyDown) false else if (
            isFilterInputFocused && event.key == Key.Escape
        ) {
            closeFilter()
            true
        } else if (isFilterInputFocused) {
            false
        } else if (isFilterOpen && event.key == Key.Escape) {
            closeFilter()
            true
        } else if (hasKeyboardFocus && printableCharacter(event) != null) {
            val filterWasAlreadyOpen = isFilterOpen
            filterQuery += printableCharacter(event).orEmpty()
            isFilterOpen = true
            if (filterWasAlreadyOpen) filterFocusRequester.requestFocus()
            true
        } else if (
            groupedItems.any { it.title == focusedGroupHeaderTitle } &&
                (event.key == Key.Enter || event.key == Key.Spacebar)
        ) {
            // Let the focused clickable group header handle Enter and Space.
            false
        } else {
            val toggleAllGroups = fileShortcutsEnabled && isToggleAllDirectoryGroupsShortcut(
                key = event.key,
                ctrlPressed = event.isCtrlPressed,
                metaPressed = event.isMetaPressed,
                sortType = columnData.sortType
            )
            if (toggleAllGroups) {
                val isFirstPress = event.key !in shortcutKeysDown
                shortcutKeysDown = shortcutKeysDown + event.key
                if (isFirstPress) {
                    onCollapsedGroupTitlesChange(
                        toggleAllCollapsedDirectoryGroups(groupedItems.map { it.title }, collapsedGroupTitles)
                    )
                }
                true
            } else {
                val fileCommand = if (fileShortcutsEnabled) {
                    fileKeyboardCommand(
                        key = event.key,
                        ctrlPressed = event.isCtrlPressed,
                        metaPressed = event.isMetaPressed,
                        shiftPressed = event.isShiftPressed,
                        macOS = isMacOS()
                    )
                } else null
                if (fileCommand != null) {
                    val isFirstPress = event.key !in shortcutKeysDown
                    shortcutKeysDown = shortcutKeysDown + event.key
                    if (isFirstPress) onFileShortcut(fileCommand)
                    true
                } else {
                    val treeIndex = if (fileShortcutsEnabled) navigationTreeIndexForKey(event.key) else null
                    if (treeIndex != null) {
                        val isFirstPress = event.key !in shortcutKeysDown
                        shortcutKeysDown = shortcutKeysDown + event.key
                        if (isFirstPress) onTreeShortcut(treeIndex) else true
                    } else {
                        val additive = event.isCtrlPressed || event.isMetaPressed
                        when (event.key) {
                            Key.DirectionUp -> {
                                isKeyboardNavigationActive = true
                                moveKeyboardFocus(-1, event.isShiftPressed, additive)
                            }
                            Key.DirectionDown -> {
                                isKeyboardNavigationActive = true
                                moveKeyboardFocus(1, event.isShiftPressed, additive)
                            }
                            Key.Spacebar -> focusedItem()?.let { onItemRightClick(it); true } ?: false
                            Key.A -> if (additive) {
                                onSelectAllItems(selectAllPaths(displayedEntries.map { it.item.path }).toList())
                                true
                            } else false
                            Key.Escape -> { onClearSelection(); true }
                            Key.Enter -> focusedItem()?.let { item ->
                                onItemClick(displayedEntries[keyboardFocusedIndex].sourceIndex, item, true)
                                true
                            } ?: false
                            Key.DirectionRight -> {
                                isKeyboardNavigationActive = true
                                val focusedGroup = groupedItems.firstOrNull { it.title == focusedGroupHeaderTitle }
                                if (focusedGroup == null && focusedItem()?.let(onKeyboardNavigateRight) == true) {
                                    true
                                } else if (focusedGroup != null) {
                                    if (focusedGroup.title in collapsedGroupTitles) {
                                        toggleGroup(focusedGroup.title)
                                    } else {
                                        val firstItemIndex = focusedGroup.itemIndices.firstOrNull {
                                            it in groupingLayout.visibleItemIndices
                                        }
                                        if (firstItemIndex != null) {
                                            focusItemRow(
                                                firstItemIndex,
                                                groupingLayout.headerLazyIndexByTitle[focusedGroup.title],
                                                1
                                            )
                                        }
                                    }
                                    true
                                } else {
                                    focusedItem()?.let { item ->
                                        onItemClick(displayedEntries[keyboardFocusedIndex].sourceIndex, item, true)
                                        true
                                    } ?: false
                                }
                            }
                            Key.DirectionLeft -> {
                                isKeyboardNavigationActive = true
                                val focusedGroup = groupedItems.firstOrNull { it.title == focusedGroupHeaderTitle }
                                if (focusedGroup != null) {
                                    if (focusedGroup.title !in collapsedGroupTitles) {
                                        toggleGroup(focusedGroup.title)
                                    }
                                    true
                                } else {
                                    val moved = focusManager.moveFocus(FocusDirection.Left)
                                    if (moved) onKeyboardFocusLeft()
                                    moved
                                }
                            }
                            else -> false
                        }
                    }
                }
            }
        }
    }

    val shellModifier = Modifier
        .onGloballyPositioned { coordinates ->
            if (isTreeRoot) onTreeColumnCenter(treeIndex, coordinates.boundsInWindow().center.x)
        }
        .onFocusChanged { focusState ->
            hasKeyboardFocus = focusState.isFocused || focusState.hasFocus
            if (focusState.isFocused) isKeyboardNavigationActive = true
            if (hasKeyboardFocus) {
                onKeyboardFocusGained()
                onKeyboardFocusedItemChanged(focusedItem().takeIf { isKeyboardNavigationActive })
            }
            if (!focusState.isFocused) shortcutKeysDown = emptySet()
        }
        .focusRequester(focusRequester)
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    when (event.type) {
                        PointerEventType.Enter -> isMouseInsideColumn = true
                        PointerEventType.Exit -> isMouseInsideColumn = false
                    }
                }
            }
        }

    PreviewColumnShell(
        shape = shape,
        modifier = shellModifier,
        onPreviewKeyEvent = handleKeyboardEvent
    ) {
        Column {
            // Column header with path
            if (isHeaderVisible) DirectoryColumnHeader(
                columnTitle = columnTitle,
                columnSubtitle = columnSubtitle,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                treeIndex = treeIndex,
                canCloseTree = canCloseTree,
                isNotesPreviewAvailable = isNotesPreviewAvailable,
                onShowNotesPreview = onShowNotesPreview,
                focusRequester = focusRequester,
                onPointerFocusedPress = {
                    isKeyboardNavigationActive = false
                    onKeyboardFocusedItemChanged(null)
                },
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                onTreeDragChanged = if (isTreeDragEnabled) onTreeDragChanged else { _, _, _ -> },
                onCloseColumn = onCloseColumn,
                onOpenTerminal = onOpenTerminal,
                onOpenNativeTerminal = onOpenNativeTerminal,
                onCopyColumn = onCopyColumn
            )

            HorizontalDivider()

            // Sort Bar
            SortBar(
                visible = isSortBarVisible,
                currentSortType = columnData.sortType,
                currentSortOrder = columnData.sortOrder,
                dimensions = dimensions,
                onSortChange = onSortChange
            )

            DirectoryFilterBar(
                visible = isFilterOpen,
                query = filterQuery,
                dimensions = dimensions,
                focusRequester = filterFocusRequester,
                onFocusChanged = { isFilterInputFocused = it },
                onQueryChange = { nextQuery ->
                    filterQuery = nextQuery
                    if (nextQuery.isEmpty()) {
                        isFilterOpen = false
                        isFilterInputFocused = false
                        focusedGroupHeaderTitle = null
                        focusRequester.requestFocus()
                    }
                },
                onClear = {
                    filterQuery = ""
                    isFilterOpen = false
                    isFilterInputFocused = false
                    focusedGroupHeaderTitle = null
                    focusRequester.requestFocus()
                }
            )


            // Items list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(onDragHorizontally) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val velocityTracker = VelocityTracker()
                            val downX = down.position.x - horizontalScrollOffset()
                            val downY = down.position.y
                            var lastX = downX
                            var isHorizontalDrag = false
                            velocityTracker.addPosition(down.uptimeMillis, Offset(downX, downY))

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break

                                val currentX = change.position.x - horizontalScrollOffset()
                                val currentY = change.position.y
                                val deltaX = currentX - lastX
                                lastX = currentX
                                val totalX = currentX - downX
                                val totalY = currentY - downY
                                if (!isHorizontalDrag &&
                                    kotlin.math.abs(totalX) > viewConfiguration.touchSlop &&
                                    kotlin.math.abs(totalX) > kotlin.math.abs(totalY)
                                ) {
                                    isHorizontalDrag = true
                                }

                                if (isHorizontalDrag) {
                                    event.changes.forEach { it.consume() }
                                    velocityTracker.addPosition(change.uptimeMillis, Offset(currentX, currentY))
                                    onDragHorizontally(deltaX)
                                }
                                if (!change.pressed) {
                                    if (isHorizontalDrag) {
                                        onDragReleased(velocityTracker.calculateVelocity().x)
                                    }
                                    break
                                }
                            }
                        }
                    }
            ) {
                val selectedItem = columnData.items.getOrNull(selectedIndex)

                @Composable
                fun itemRow(entry: DirectoryDisplayItem, focusedIndex: Int) {
                    val item = entry.item
                    val isSelected = !isSelectionSuppressed && item.path == selectedItem?.path
                    val isMultiSelected = item.path in selectedFiles
                    Box(
                        modifier = Modifier
                            .onSizeChanged { size ->
                                rememberItemHeight(item.path, size.height)
                            }
                            .onGloballyPositioned { coordinates ->
                                if (onGraphRowAnchorChange != null && rowAnchorScopeKey != null) {
                                    val anchor = coordinates.localToRoot(
                                        Offset(
                                            coordinates.size.width.toFloat(),
                                            coordinates.size.height.toFloat() / 2f
                                        )
                                    )
                                    onGraphRowAnchorChange(
                                        rowAnchorScopeKey,
                                        item.path,
                                        anchor
                                    )
                                }
                            }
                    ) {
                        FileItemRow(
                            fileItem = item,
                            isEmptyDirectory = item.path in emptyDirectories,
                            isSelected = isSelected,
                            isMultiSelected = isMultiSelected,
                            isPending = item.path in pendingItemPaths,
                            isPinned = item.path in pinnedItemPaths,
                            isKeyboardFocused = hasKeyboardFocus && isKeyboardNavigationActive &&
                                !isFilterInputFocused && focusedIndex == keyboardFocusedIndex,
                            dimensions = dimensions,
                            sizeShare = itemSizeState.shares[item.path],
                            sizeBytes = recursiveItemSizes?.get(item.path),
                            isSizeLoading = itemSizeState.isCalculating && isSizeSortActive,
                            directoryAccentColor = graphChildColors[item.path].takeIf { item.isDirectory },
                            onFocus = {
                                focusRequester.requestFocus()
                                isKeyboardNavigationActive = false
                                keyboardFocusedIndex = focusedIndex
                                onKeyboardFocusedItemChanged(null)
                            },
                            onClick = { additive, rangeSelect ->
                                if (additive || rangeSelect) onItemSelectionClick(item, additive, rangeSelect)
                                else onItemClick(entry.sourceIndex, item, false)
                            },
                            onDoubleClick = { onItemDoubleClick(item) },
                            onRightClick = { onItemRightClick(item); onActivateDirectory() },
                            onMiddleClick = { onItemMiddleClick(item) },
                            trailingContent = if (
                                onOpenGraphChild != null && item.isDirectory
                            ) {
                                {
                                    val isOpen = item.path in graphChildPaths
                                    IconButton(
                                        onClick = { onOpenGraphChild(item) },
                                        modifier = Modifier
                                            .padding(start = 4.dp)
                                            .size(dimensions.headerButtonSize)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = if (isOpen) {
                                                "Open branch again"
                                            } else {
                                                "Open branch"
                                            },
                                            modifier = Modifier.size(dimensions.headerIconSize),
                                            tint = if (isOpen) {
                                                graphChildColors[item.path]
                                                    ?: MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            } else {
                                {}
                            }
                        )
                    }
                }

                if (columnData.items.isEmpty()) {
                    item(key = "directory_empty_state") {
                        if (isLoading) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isMountedVolume = columnData.path.startsWith("/Volumes/")
                                Text(
                                    text = if (isMountedVolume) "No visible files on this drive" else "This folder is empty",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isMountedVolume) {
                                    Text(
                                        "If the drive contains files, macOS may be blocking access. Check System Settings → Privacy & Security → Files & Folders → Removable Volumes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else if (displayedEntries.isEmpty()) {
                    item(key = "directory_filter_empty_state") {
                        Text(
                            text = "No items match \"$filterQuery\"",
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (shouldGroup) {
                    groupedItems.forEach { group ->
                        item(key = "group_header:${columnData.sortType.name}:${group.title}") {
                            val isCollapsed = group.title in collapsedGroupTitles
                            val isKeyboardFocused = isKeyboardNavigationActive && !isFilterInputFocused &&
                                group.title == focusedGroupHeaderTitle
                            DirectoryGroupHeader(
                                title = group.title,
                                isCollapsed = isCollapsed,
                                isKeyboardFocused = isKeyboardFocused,
                                dimensions = dimensions,
                                focusRequester = groupHeaderFocusRequesters.getValue(group.title),
                                onPointerPress = {
                                    isKeyboardNavigationActive = false
                                    onKeyboardFocusedItemChanged(null)
                                },
                                onFocusChanged = { focused ->
                                    if (focused) {
                                        focusedGroupHeaderTitle = group.title
                                        keyboardFocusedIndex = -1
                                        onKeyboardFocusedItemChanged(null)
                                    } else if (focusedGroupHeaderTitle == group.title) {
                                        focusedGroupHeaderTitle = null
                                    }
                                },
                                onToggle = { toggleGroup(group.title) },
                                onHeightChanged = { height ->
                                    rememberItemHeight(
                                        "group_header:${columnData.sortType.name}:${group.title}",
                                        height
                                    )
                                }
                            )

                        }

                        items(group.itemIndices, key = { displayIndex ->
                            displayedEntries[displayIndex].item.path
                        }) { itemIndex ->
                            val entry = displayedEntries[itemIndex]

                            AnimatedVisibility(
                                visible = group.title !in collapsedGroupTitles,
                                enter = expandVertically(
                                    animationSpec = tween(180),
                                    expandFrom = Alignment.Top
                                ) + fadeIn(animationSpec = tween(140)),
                                exit = shrinkVertically(
                                    animationSpec = tween(180),
                                    shrinkTowards = Alignment.Top
                                ) + fadeOut(animationSpec = tween(140))
                            ) {
                                itemRow(entry, itemIndex)
                            }
                        }
                    }
                } else {
                    itemsIndexed(displayedEntries, key = { _, entry -> entry.item.path }) { displayIndex, entry ->
                        itemRow(entry, displayIndex)
                    }
                }
            }
        }
    }
}
