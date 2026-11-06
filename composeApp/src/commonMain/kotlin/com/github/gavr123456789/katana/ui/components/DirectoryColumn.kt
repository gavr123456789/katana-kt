package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.isMacOS
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import com.github.gavr123456789.katana.utils.getFileIcon
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.isLetterCodePoint
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private data class DirectoryDisplayItem(
    val sourceIndex: Int,
    val item: FileSystemItem
)

private const val BYTES_PER_MEGABYTE = 1_000_000L
private const val BYTES_PER_GIGABYTE = 1_000_000_000L
private const val SIZE_LABEL_MIN_BYTES = 20 * BYTES_PER_MEGABYTE

private fun formatDirectoryItemSize(sizeBytes: Long): String {
    val safeSize = sizeBytes.coerceAtLeast(0L)
    if (safeSize < BYTES_PER_GIGABYTE) {
        return "${safeSize / BYTES_PER_MEGABYTE} MB"
    }

    val wholeGigabytes = safeSize / BYTES_PER_GIGABYTE
    val remainder = safeSize % BYTES_PER_GIGABYTE
    val roundedTenths = (remainder * 10 + BYTES_PER_GIGABYTE / 2) / BYTES_PER_GIGABYTE
    return if (roundedTenths == 10L) {
        "${wholeGigabytes + 1}.0 GB"
    } else {
        "$wholeGigabytes.$roundedTenths GB"
    }
}

private suspend fun recursiveDirectoryItemSizes(
    items: List<FileSystemItem>,
    rootPath: String,
    fileSystemProvider: FileSystemProvider?
): Map<String, Long> = withContext(Dispatchers.Default) {
    val sizes = mutableMapOf<String, Long>()
    val directoryContents = mutableMapOf(rootPath to items)
    val directoryScanOrder = mutableListOf(rootPath)
    val pendingDirectories = mutableListOf<Pair<String, Int>>()
    val visitedDirectories = mutableSetOf(normalizeSizePath(rootPath))
    items.forEach { item ->
        if (item.isDirectory) {
            pendingDirectories += item.path to 1
        } else {
            sizes[item.path] = item.size.coerceAtLeast(0L)
        }
    }
    val context = currentCoroutineContext()

    while (pendingDirectories.isNotEmpty()) {
        context.ensureActive()
        val (directoryPath, depth) = pendingDirectories.removeAt(pendingDirectories.lastIndex)
        if (!visitedDirectories.add(normalizeSizePath(directoryPath))) continue
        val children = fileSystemProvider?.listFiles(directoryPath).orEmpty()
        directoryContents[directoryPath] = children
        directoryScanOrder += directoryPath
        children.forEach { child ->
            context.ensureActive()
            if (child.isDirectory) {
                if (depth < 256) pendingDirectories += child.path to depth + 1
            } else {
                sizes[child.path] = child.size.coerceAtLeast(0L)
            }
        }
    }

    directoryScanOrder.asReversed().forEach { directoryPath ->
        context.ensureActive()
        val totalSize = directoryContents[directoryPath].orEmpty().fold(0L) { total, child ->
            val childSize = sizes[child.path] ?: child.size.coerceAtLeast(0L)
            addDirectorySize(total, childSize)
        }
        sizes[directoryPath] = totalSize
    }

    sizes.toMap()
}

private fun addDirectorySize(total: Long, size: Long): Long {
    val safeSize = size.coerceAtLeast(0L)
    return if (Long.MAX_VALUE - total < safeSize) Long.MAX_VALUE else total + safeSize
}

private fun normalizeSizePath(path: String): String {
    val normalized = path.replace('\\', '/')
    val isRoot = normalized == "/" ||
        (normalized.length == 3 && normalized[1] == ':' && normalized[2] == '/')
    return if (isRoot) normalized else normalized.trimEnd('/')
}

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

private data class DirectoryScrollMetrics(
    val progress: Float,
    val thumbFraction: Float,
    val maxScrollPx: Float
)

@Composable
fun DirectoryColumn(
    columnData: ColumnData,
    fileSystemProvider: FileSystemProvider?,
    cachedRecursiveDirectorySizes: Map<String, Long>,
    onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit,
    columnTitle: String = getFileName(columnData.path),
    columnSubtitle: String? = null,
    selectedIndex: Int,
    selectedFiles: Set<String>,
    pendingItemPaths: Set<String> = emptySet(),
    isSelectionSuppressed: Boolean,
    isSortBarVisible: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    shouldRequestKeyboardFocus: Boolean,
    requestFirstItemKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    onKeyboardFocusGained: () -> Unit,
    onKeyboardFocusLeft: () -> Unit,
    onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit,
    onKeyboardNavigateRight: (FileSystemItem) -> Boolean = { false },
    fileShortcutsEnabled: Boolean,
    onFileShortcut: (FileKeyboardCommand) -> Unit,
    onTreeShortcut: (Int) -> Boolean,
    onItemClick: (Int, FileSystemItem, Boolean) -> Unit,
    onItemSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit,
    onItemRightClick: (FileSystemItem) -> Unit,
    onItemDoubleClick: (FileSystemItem) -> Unit,
    onActivateDirectory: () -> Unit,
    onSelectAllItems: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    treeIndex: Int,
    isTreeRoot: Boolean,
    onTreeColumnCenter: (Int, Float) -> Unit,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onCopyColumn: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenNativeTerminal: () -> Unit,
    onCloseColumn: () -> Unit,
    canCloseTree: Boolean,
    onSortChange: (SortType) -> Unit,
    collapsedGroupTitles: Set<String>,
    onCollapsedGroupTitlesChange: (Set<String>) -> Unit,
    onScrollHorizontally: (Float) -> Unit,
    onScrollProgressChange: (ColumnScrollIndicator?) -> Unit = {},
    onScrollControllerChange: (((Float) -> Unit)?) -> Unit = {},
    onRequestDirectoryAccess: (() -> Unit)? = null,
    isLoading: Boolean = false
) {
    val listState = rememberLazyListState()
    var isMouseInsideColumn by remember(columnData.path) { mutableStateOf(false) }
    var isWheelScrolling by remember(columnData.path) { mutableStateOf(false) }
    var lastWheelScrollAtMs by remember(columnData.path) { mutableLongStateOf(0L) }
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
    val itemSizeSnapshot = remember(columnData.items) {
        columnData.items.map { it.path to it.size }.sortedBy { it.first }
    }
    val cachedVisibleItemSizes = remember(columnData.items, cachedRecursiveDirectorySizes) {
        columnData.items.map { it.path to cachedRecursiveDirectorySizes[it.path] }
    }
    var recursiveItemSizes by remember(columnData.path) { mutableStateOf<Map<String, Long>?>(null) }
    var isCalculatingItemSizes by remember(columnData.path) { mutableStateOf(false) }
    LaunchedEffect(columnData.path, itemSizeSnapshot, cachedVisibleItemSizes, isSizeSortActive) {
        recursiveItemSizes = null
        if (!isSizeSortActive) {
            isCalculatingItemSizes = false
            return@LaunchedEffect
        }
        if (isStructuredTreePath(columnData.path)) {
            recursiveItemSizes = columnData.items.associate { it.path to it.size }
            isCalculatingItemSizes = false
            return@LaunchedEffect
        }
        if (cachedVisibleItemSizes.all { it.second != null }) {
            recursiveItemSizes = cachedVisibleItemSizes.associate { (path, _) ->
                path to cachedRecursiveDirectorySizes.getValue(path)
            }
            isCalculatingItemSizes = false
            return@LaunchedEffect
        }
        isCalculatingItemSizes = true
        try {
            val calculatedSizes = recursiveDirectoryItemSizes(
                items = columnData.items,
                rootPath = columnData.path,
                fileSystemProvider = fileSystemProvider
            )
            recursiveItemSizes = columnData.items.associate { item ->
                item.path to (calculatedSizes[item.path] ?: 0L)
            }
            onRecursiveDirectorySizesCalculated(calculatedSizes)
        } finally {
            isCalculatingItemSizes = false
        }
    }
    val itemSizeTotal = remember(recursiveItemSizes) {
        recursiveItemSizes?.values?.fold(0L) { total, size ->
            if (Long.MAX_VALUE - total < size) Long.MAX_VALUE else total + size
        }
    }
    val itemSizeShares = remember(recursiveItemSizes, itemSizeTotal) {
        if (itemSizeTotal == null || itemSizeTotal == 0L) {
            emptyMap()
        } else {
            recursiveItemSizes.orEmpty().mapValues { (_, size) ->
                (size.toDouble() / itemSizeTotal.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }
    }
    val orderedEntries = remember(
        columnData.items,
        recursiveItemSizes,
        columnData.sortType,
        columnData.sortOrder
    ) {
        val entries = columnData.items.mapIndexed { index, item -> DirectoryDisplayItem(index, item) }
        if (columnData.sortType != SortType.SIZE || columnData.sortOrder == SortOrder.NONE) {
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
    }
    val displayedEntries = remember(orderedEntries, filterQuery) {
        orderedEntries.filter { entry ->
            filterQuery.isEmpty() || entry.item.name.contains(filterQuery, ignoreCase = true)
        }
    }
    val displayedItems = remember(displayedEntries) { displayedEntries.map { it.item } }
    var emptyDirectories by remember(columnData.path) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(columnData.path, columnData.items, isLoading) {
        if (isLoading || isStructuredTreePath(columnData.path)) {
            emptyDirectories = emptySet()
            return@LaunchedEffect
        }
        val directoryPaths = columnData.items.filter { it.isDirectory }.mapTo(mutableSetOf()) { it.path }
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet() }
            .map { visibleKeys -> visibleKeys.intersect(directoryPaths) }
            .distinctUntilChanged()
            .collectLatest { visiblePaths ->
                emptyDirectories = emptyDirectories.intersect(visiblePaths)
                if (visiblePaths.isEmpty()) return@collectLatest
                withContext(Dispatchers.Default) {
                    val changes = Channel<String>(Channel.UNLIMITED)
                    val stopWatching = fileSystemProvider?.watchDirectories(visiblePaths) { changes.trySend(it) }
                    try {
                        suspend fun update(paths: Set<String>) {
                            paths.filterTo(mutableSetOf()) { path ->
                                fileSystemProvider?.isDirectoryEmpty(path) == true
                            }.let { empty ->
                                withContext(Dispatchers.Main) {
                                    emptyDirectories = (emptyDirectories - paths) + empty
                                }
                            }
                        }
                        update(visiblePaths)
                        for (changedPath in changes) {
                            delay(80)
                            val changedPaths = mutableSetOf(changedPath)
                            while (true) changedPaths += changes.tryReceive().getOrNull() ?: break
                            update(changedPaths.intersect(visiblePaths))
                        }
                    } finally {
                        stopWatching?.invoke()
                        changes.close()
                    }
                }
            }
    }
    LaunchedEffect(isMouseInsideColumn, lastWheelScrollAtMs) {
        if (!isMouseInsideColumn) {
            isWheelScrolling = false
            lastWheelScrollAtMs = 0L
            return@LaunchedEffect
        }
        if (lastWheelScrollAtMs == 0L) return@LaunchedEffect
        isWheelScrolling = true
        while (isMouseInsideColumn && getCurrentTimeMillis() - lastWheelScrollAtMs < 500) {
            delay(32)
        }
        isWheelScrolling = false
    }

    val shouldGroup = columnData.sortType == SortType.DATE || columnData.sortType == SortType.TYPE
    val groupingLayout = remember(displayedItems, columnData.sortType, collapsedGroupTitles) {
        directoryGroupingLayout(displayedItems, columnData.sortType, collapsedGroupTitles)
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
    fun estimatedItemHeightPx(key: String, heights: Map<String, Int>): Int {
        if (key in collapsedItemKeys) return 0
        heights[key]?.takeIf { it > 0 }?.let { return it }
        return when {
            key == "directory_empty_state" || key == "directory_filter_empty_state" -> 0
            key.startsWith("group_header:") -> kotlin.math.ceil(defaultGroupHeaderHeightPx).toInt()
            else -> kotlin.math.ceil(defaultFileRowHeightPx).toInt()
        }
    }
    fun itemHeightAt(index: Int, heights: Map<String, Int>): Int =
        lazyItemKeys.getOrNull(index)?.let { estimatedItemHeightPx(it, heights) } ?: 0
    fun prefixHeightPx(index: Int, heights: Map<String, Int>, itemSpacingPx: Float): Float {
        var prefix = 0f
        for (itemIndex in 0 until index) {
            prefix += itemHeightAt(itemIndex, heights) + itemSpacingPx
        }
        return prefix
    }
    fun scrollMetrics(
        layoutInfo: LazyListLayoutInfo,
        heights: Map<String, Int>
    ): DirectoryScrollMetrics? {
        val totalItems = layoutInfo.totalItemsCount
        if (totalItems <= 1) return null
        val itemSpacingPx = layoutInfo.mainAxisItemSpacing.toFloat()
        var contentHeightPx = 0f
        for (itemIndex in 0 until totalItems) {
            contentHeightPx += itemHeightAt(itemIndex, heights)
            if (itemIndex < totalItems - 1) contentHeightPx += itemSpacingPx
        }
        val viewportHeightPx = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        val maxScrollPx = contentHeightPx - viewportHeightPx
        val firstItem = layoutInfo.visibleItemsInfo.firstOrNull() ?: return null
        if (maxScrollPx <= 0f) return null
        val scrolledInsideItemPx = (-firstItem.offset.toFloat()).coerceAtLeast(0f)
        val scrolledPx = prefixHeightPx(firstItem.index, heights, itemSpacingPx) + scrolledInsideItemPx
        return DirectoryScrollMetrics(
            progress = (scrolledPx / maxScrollPx).coerceIn(0f, 1f),
            thumbFraction = (viewportHeightPx / contentHeightPx).coerceIn(0.05f, 1f),
            maxScrollPx = maxScrollPx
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

    fun estimatedAverageItemHeightPx(layoutInfo: LazyListLayoutInfo): Float {
        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return 0f
        if (visibleItems.size == 1) return visibleItems.first().size.toFloat()
        val first = visibleItems.first()
        val last = visibleItems.last()
        val visibleHeight = last.offset + last.size - first.offset
        return (visibleHeight.toFloat() / visibleItems.size).coerceAtLeast(1f)
    }

    fun scrollToFraction(fraction: Float) {
        keyboardScope.launch {
            val layoutInfo = listState.layoutInfo
            val heights = itemHeightsPx.toMap()
            val metrics = scrollMetrics(layoutInfo, heights) ?: return@launch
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
                val itemHeightPx = itemHeightAt(itemIndex, heights).toFloat()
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
        snapshotFlow { listState.layoutInfo to itemHeightsPx.toMap() }.collect { (layoutInfo, heights) ->
            currentOnScrollProgressChange(
                scrollMetrics(layoutInfo, heights)?.let { metrics ->
                    ColumnScrollIndicator(
                        progress = metrics.progress,
                        thumbFraction = metrics.thumbFraction,
                        isVisible = isMouseInsideColumn && isWheelScrolling
                    )
                }
            )
        }
    }

    LaunchedEffect(columnData.path) {
        listState.scrollToItem(0)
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

    Surface(
        modifier = Modifier
            .fillMaxSize()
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
            .onPreviewKeyEvent(handleKeyboardEvent)
            .focusable()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> isMouseInsideColumn = true
                            PointerEventType.Exit -> {
                                isMouseInsideColumn = false
                                lastWheelScrollAtMs = 0L
                            }
                            PointerEventType.Scroll -> {
                                val scrollDelta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (scrollDelta != 0f) lastWheelScrollAtMs = getCurrentTimeMillis()
                            }
                        }
                    }
                }
            },
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            // Column header with path
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        headerLeftInWindow = coordinates.boundsInWindow().left
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            var downPosition: Offset? = null
                            var isDraggingTree = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                when (event.type) {
                                    PointerEventType.Press -> {
                                        if (event.buttons.isSecondaryPressed) {
                                            focusRequester.requestFocus()
                                            isKeyboardNavigationActive = false
                                            onKeyboardFocusedItemChanged(null)
                                            onHeaderRightClick()
                                        } else if (event.buttons.isPrimaryPressed) {
                                            downPosition = change?.position
                                            isDraggingTree = false
                                            focusRequester.requestFocus()
                                            isKeyboardNavigationActive = false
                                            onKeyboardFocusedItemChanged(null)
                                            onHeaderClick()
                                        }
                                    }
                                    PointerEventType.Move -> {
                                        val down = downPosition
                                        val position = change?.position
                                        if (down != null && position != null && event.buttons.isPrimaryPressed) {
                                            if (kotlin.math.abs(position.x - down.x) > 6.dp.toPx()) {
                                                isDraggingTree = true
                                            }
                                            if (isDraggingTree) {
                                                onTreeDragChanged(treeIndex, headerLeftInWindow + position.x, false)
                                                change.consume()
                                            }
                                        }
                                    }
                                    PointerEventType.Release -> {
                                        val position = change?.position
                                        if (isDraggingTree && position != null) {
                                            onTreeDragChanged(treeIndex, headerLeftInWindow + position.x, true)
                                            change.consume()
                                        }
                                        downPosition = null
                                        isDraggingTree = false
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    },
                color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = columnTitle,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                    )

                    if (canCloseTree) {
                        WithTooltip("Close column") {
                            IconButton(
                                onClick = onCloseColumn,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Column",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    } else {
                        WithTooltip("Open terminal here") {
                            IconButton(
                                onClick = onOpenTerminal,
                                modifier = Modifier
                                    .size(dimensions.headerButtonSize)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.buttons.isSecondaryPressed) {
                                                    event.changes.forEach { it.consume() }
                                                    onOpenNativeTerminal()
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = "Open Terminal",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                        WithTooltip("Duplicate tree from this column") {
                            IconButton(
                                onClick = onCopyColumn,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy Column",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    }
                }
                if (columnSubtitle != null) {
                    Text(
                        text = columnSubtitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = dimensions.rowHorizontalPadding, end = dimensions.rowHorizontalPadding, bottom = dimensions.rowVerticalPadding),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = dimensions.labelTextSize),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }

            HorizontalDivider()

            // Sort Bar
            SortBar(
                visible = isSortBarVisible,
                currentSortType = columnData.sortType,
                currentSortOrder = columnData.sortOrder,
                dimensions = dimensions,
                onSortChange = onSortChange
            )

            AnimatedVisibility(
                visible = isFilterOpen,
                enter = expandVertically(
                    animationSpec = tween(180),
                    expandFrom = Alignment.Top
                ) + fadeIn(animationSpec = tween(140)),
                exit = shrinkVertically(
                    animationSpec = tween(180),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(animationSpec = tween(140))
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { value ->
                        filterQuery = value.filter { !it.isSurrogate() && it.isLetter() }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensions.rowHorizontalPadding, vertical = 6.dp)
                        .focusRequester(filterFocusRequester)
                        .onFocusChanged { isFilterInputFocused = it.isFocused },
                    placeholder = { Text("Filter this folder") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear filter")
                            }
                        }
                    } else null,
                    singleLine = true
                )
            }

            // Items list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Scroll) {
                                    val scrollDelta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (scrollDelta != 0f) {
                                        lastWheelScrollAtMs = getCurrentTimeMillis()
                                    }

                                    // Определяем, можно ли скроллить LazyColumn в текущем направлении
                                    val canScrollUp = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
                                    val canScrollDown = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.let { lastItem ->
                                        lastItem.index < listState.layoutInfo.totalItemsCount - 1 ||
                                        lastItem.offset + lastItem.size > listState.layoutInfo.viewportEndOffset
                                    } ?: false
                                    val scrollingUp = scrollDelta > 0
                                    val scrollingDown = scrollDelta < 0

                                    // Если LazyColumn не может скроллиться в нужном направлении,
                                    // передаём событие скролла для горизонтальной прокрутки колонок
                                    if ((scrollingUp && !canScrollUp) || (scrollingDown && !canScrollDown)) {
                                        onScrollHorizontally(scrollDelta)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
            ) {
                val selectedItem = columnData.items.getOrNull(selectedIndex)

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
                                        "If the drive contains files, macOS may be blocking access. Check System Settings → Privacy & Security → Files & Folders → Removable Volumes, or choose the drive folder below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (onRequestDirectoryAccess != null) {
                                    OutlinedButton(onClick = onRequestDirectoryAccess) {
                                        Text("Choose folder…")
                                    }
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isKeyboardFocused) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .pointerInput(group.title) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.type == PointerEventType.Press &&
                                                    (event.buttons.isPrimaryPressed || event.buttons.isSecondaryPressed)
                                                ) {
                                                    isKeyboardNavigationActive = false
                                                    onKeyboardFocusedItemChanged(null)
                                                }
                                            }
                                        }
                                    }
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
                                            focusedGroupHeaderTitle = group.title
                                            keyboardFocusedIndex = -1
                                            onKeyboardFocusedItemChanged(null)
                                        } else if (focusedGroupHeaderTitle == group.title) {
                                            focusedGroupHeaderTitle = null
                                        }
                                    }
                                    .focusRequester(groupHeaderFocusRequesters.getValue(group.title))
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isCollapsed) {
                                            "Expand ${group.title} group"
                                        } else {
                                            "Collapse ${group.title} group"
                                        }
                                    ) { toggleGroup(group.title) }
                                    .semantics {
                                        stateDescription = if (isCollapsed) "Collapsed" else "Expanded"
                                    }
                                    .onSizeChanged { size ->
                                        rememberItemHeight("group_header:${columnData.sortType.name}:${group.title}", size.height)
                                    }
                                    .padding(horizontal = dimensions.rowHorizontalPadding, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCollapsed) {
                                        Icons.Filled.ChevronRight
                                    } else {
                                        Icons.Filled.ExpandMore
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isKeyboardFocused) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = dimensions.labelTextSize),
                                    color = if (isKeyboardFocused) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        items(group.itemIndices, key = { displayIndex ->
                            displayedEntries[displayIndex].item.path
                        }) { itemIndex ->
                            val entry = displayedEntries[itemIndex]
                            val item = entry.item
                            val isSelected = !isSelectionSuppressed && item.path == selectedItem?.path
                            val isMultiSelected = item.path in selectedFiles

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
                                Box(
                                    modifier = Modifier.onSizeChanged { size ->
                                        rememberItemHeight(item.path, size.height)
                                    }
                                ) {
                                FileItemRow(
                                    fileItem = item,
                                    isEmptyDirectory = item.path in emptyDirectories,
                                    isSelected = isSelected,
                                    isMultiSelected = isMultiSelected,
                                    isPending = item.path in pendingItemPaths,
                                    isKeyboardFocused = hasKeyboardFocus && isKeyboardNavigationActive &&
                                        !isFilterInputFocused && itemIndex == keyboardFocusedIndex,
                                    dimensions = dimensions,
                                    sizeShare = itemSizeShares[item.path],
                                    sizeBytes = recursiveItemSizes?.get(item.path),
                                    isSizeLoading = isCalculatingItemSizes && isSizeSortActive,
                                    onFocus = {
                                        focusRequester.requestFocus()
                                        isKeyboardNavigationActive = false
                                        keyboardFocusedIndex = itemIndex
                                        onKeyboardFocusedItemChanged(null)
                                    },
                                    onClick = { additive, rangeSelect ->
                                        if (additive || rangeSelect) onItemSelectionClick(item, additive, rangeSelect)
                                        else onItemClick(entry.sourceIndex, item, false)
                                    },
                                    onDoubleClick = { onItemDoubleClick(item) },
                                    onRightClick = { onItemRightClick(item); onActivateDirectory() }
                                )
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(displayedEntries, key = { _, entry -> entry.item.path }) { displayIndex, entry ->
                        val item = entry.item
                        val isSelected = !isSelectionSuppressed && item.path == selectedItem?.path
                        val isMultiSelected = item.path in selectedFiles

                        Box(
                            modifier = Modifier.onSizeChanged { size ->
                                rememberItemHeight(item.path, size.height)
                            }
                        ) {
                        FileItemRow(
                            fileItem = item,
                            isEmptyDirectory = item.path in emptyDirectories,
                            isSelected = isSelected,
                            isMultiSelected = isMultiSelected,
                            isPending = item.path in pendingItemPaths,
                            isKeyboardFocused = hasKeyboardFocus && isKeyboardNavigationActive &&
                                !isFilterInputFocused && displayIndex == keyboardFocusedIndex,
                            dimensions = dimensions,
                            sizeShare = itemSizeShares[item.path],
                            sizeBytes = recursiveItemSizes?.get(item.path),
                            isSizeLoading = isCalculatingItemSizes && isSizeSortActive,
                            onFocus = {
                                focusRequester.requestFocus()
                                isKeyboardNavigationActive = false
                                keyboardFocusedIndex = displayIndex
                                onKeyboardFocusedItemChanged(null)
                            },
                            onClick = { additive, rangeSelect ->
                                if (additive || rangeSelect) onItemSelectionClick(item, additive, rangeSelect)
                                else onItemClick(entry.sourceIndex, item, false)
                            },
                            onDoubleClick = { onItemDoubleClick(item) },
                            onRightClick = { onItemRightClick(item); onActivateDirectory() }
                        )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FileItemRow(
    fileItem: FileSystemItem,
    isEmptyDirectory: Boolean = false,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    isPending: Boolean = false,
    isKeyboardFocused: Boolean,
    dimensions: UiDimensions,
    sizeShare: Float? = null,
    sizeBytes: Long? = null,
    isSizeLoading: Boolean = false,
    onFocus: () -> Unit,
    onClick: (Boolean, Boolean) -> Unit,
    onDoubleClick: () -> Unit,
    onRightClick: () -> Unit
) {
    val animatedSizeShare by animateFloatAsState(
        targetValue = sizeShare?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = tween(420)
    )
    // keyboard focus wins over selection colors so arrow navigation stays visible
    val backgroundColor = when {
        isSelected && isKeyboardFocused -> Color(0xFF5A3038)
        isKeyboardFocused -> MaterialTheme.colorScheme.tertiaryContainer
        isMultiSelected -> MaterialTheme.colorScheme.secondaryContainer
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val sizeBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val rowTextColor = when {
        isSelected && isKeyboardFocused -> MaterialTheme.colorScheme.onPrimaryContainer
        isKeyboardFocused -> MaterialTheme.colorScheme.onTertiaryContainer
        isMultiSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        fileItem.isDirectory -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val sizeLabel = if (sizeBytes != null && sizeBytes > SIZE_LABEL_MIN_BYTES) {
        formatDirectoryItemSize(sizeBytes)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .drawBehind {
                if (animatedSizeShare > 0f) {
                    drawRect(
                        color = sizeBarColor,
                        size = androidx.compose.ui.geometry.Size(size.width * animatedSizeShare, size.height)
                    )
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var lastTapTime = 0L
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press) {
                            val pressed = event.buttons
                            if (pressed.isSecondaryPressed) {
                                onFocus()
                                onRightClick()
                            } else if (pressed.isPrimaryPressed) {
                                val now = getCurrentTimeMillis()
                                val isDoubleClick = now - lastTapTime < 300L
                                lastTapTime = if (isDoubleClick) 0L else now
                                onFocus()
                                if (isDoubleClick) {
                                    onDoubleClick()
                                } else {
                                    val modifiers = event.keyboardModifiers
                                    onClick(
                                        modifiers.isCtrlPressed || modifiers.isMetaPressed,
                                        modifiers.isShiftPressed
                                    )
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // icon indicator
            Icon(
                imageVector = getFileIcon(fileItem, isEmptyDirectory),
                contentDescription = if (isEmptyDirectory) "Empty folder" else if (fileItem.isDirectory) "Folder" else "File",
                modifier = Modifier.padding(end = 8.dp).size(dimensions.iconSize),
                tint = when {
                    isSelected && isKeyboardFocused -> MaterialTheme.colorScheme.onPrimaryContainer
                    isKeyboardFocused -> MaterialTheme.colorScheme.onTertiaryContainer
                    isMultiSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    fileItem.isDirectory -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )

            // file name
            Text(
                text = fileItem.name,
                modifier = if (sizeLabel == null && !isPending) Modifier else Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
                color = rowTextColor
            )
            if (isPending) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Temporary item",
                    modifier = Modifier.padding(start = 6.dp).size(14.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            if (sizeLabel != null) {
                Text(
                    text = sizeLabel,
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = dimensions.contentTextSize * 0.85f
                    ),
                    color = rowTextColor.copy(alpha = 0.8f)
                )
            }
        }
        if (isSizeLoading) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                trackColor = Color.Transparent
            )
        }
    }
}
