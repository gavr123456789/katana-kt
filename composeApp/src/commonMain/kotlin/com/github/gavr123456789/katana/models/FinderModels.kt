package com.github.gavr123456789.katana.models

import kotlinx.serialization.Serializable

@Serializable
enum class SortType {
    NAME, TYPE, DATE, SIZE
}

@Serializable
enum class SortOrder {
    NONE, ASCENDING, DESCENDING
}

fun initialDirectorySortOrder(sortType: SortType): SortOrder = when (sortType) {
    SortType.SIZE, SortType.DATE -> SortOrder.DESCENDING
    SortType.NAME, SortType.TYPE -> SortOrder.ASCENDING
}

data class ColumnData(
    val path: String,
    val items: List<FileSystemItem>,
    val sortType: SortType = SortType.NAME,
    val sortOrder: SortOrder = SortOrder.ASCENDING
)

sealed class ColumnType {
    abstract val isPinned: Boolean
    abstract val path: String

    data class Directory(val data: ColumnData, override val isPinned: Boolean = false) : ColumnType() {
        override val path: String get() = data.path
    }
    data class ImagePreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class AudioPreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class VideoPreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class TextEditor(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class NotesPreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class PdfPreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class EpubPreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class SqlitePreview(override val path: String, val fileName: String, override val isPinned: Boolean = false) : ColumnType()
    data class StructuredPreview(
        val format: String,
        override val path: String,
        val fileName: String,
        override val isPinned: Boolean = false
    ) : ColumnType()
    data class Terminal(
        override val path: String,
        override val isPinned: Boolean = false
    ) : ColumnType()
}

@Serializable
data class TerminalData(
    val outputHistory: List<String> = emptyList()
)

enum class ClipboardMode {
    COPY, MOVE
}

data class NavigationTreeState(
    val id: Long,
    val columns: List<ColumnType>,
    val selectedIndices: List<Int>,
    val graph: NavigationGraphState = navigationGraphFromColumns(columns, selectedIndices)
)

private data class NavigationTreeSlice(
    val startIndex: Int,
    val columns: List<ColumnType>,
    val selectedIndices: List<Int>
)

/**
 * Stores navigation columns as separate trees and exposes flattened adapters for the current UI.
 * Callers can migrate one operation at a time while existing column-indexed controls keep working.
 */
class FinderState private constructor(
    val navigationTrees: List<NavigationTreeState>,
    val terminalStates: Map<String, TerminalData>
) {
    constructor(
        columns: List<ColumnType>,
        selectedIndices: List<Int>,
        terminalStates: Map<String, TerminalData> = emptyMap(),
        treeIds: List<Long?>? = null
    ) : this(
        createNavigationTrees(columns, selectedIndices, treeIds),
        terminalStates
    )

    val columns: List<ColumnType> = navigationTrees.flatMap { it.columns }
    val selectedIndices: List<Int> = navigationTrees.flatMap { it.selectedIndices }

    fun copy(
        columns: List<ColumnType> = this.columns,
        selectedIndices: List<Int> = this.selectedIndices,
        terminalStates: Map<String, TerminalData> = this.terminalStates
    ): FinderState {
        val slices = splitNavigationTrees(columns, selectedIndices)
        return FinderState(reconcileNavigationTrees(navigationTrees, slices), terminalStates)
    }

    fun copyWithNavigationTrees(
        navigationTrees: List<NavigationTreeState>,
        terminalStates: Map<String, TerminalData> = this.terminalStates
    ): FinderState {
        val normalizedTrees = navigationTrees.mapIndexed { treeIndex, tree ->
            val root = tree.columns.firstOrNull()
            val nextColumns = if (root == null || root.isPinned == (treeIndex > 0)) {
                tree.columns
            } else {
                listOf(copyColumnPinned(root, treeIndex > 0)) + tree.columns.drop(1)
            }
            val nextGraph = mergeNavigationGraphState(tree.graph, nextColumns, tree.selectedIndices)
            tree.copy(columns = nextColumns, graph = nextGraph)
        }
        return FinderState(normalizedTrees, terminalStates)
    }

    fun navigationTreeIdForColumn(columnIndex: Int): Long? {
        if (columnIndex !in columns.indices) return null
        var start = 0
        navigationTrees.forEach { tree ->
            val end = start + tree.columns.size
            if (columnIndex in start until end) return tree.id
            start = end
        }
        return null
    }

    fun navigationTreeIndexOfColumn(columnIndex: Int): Int? {
        if (columnIndex !in columns.indices) return null
        var start = 0
        navigationTrees.forEachIndexed { index, tree ->
            if (columnIndex in start until start + tree.columns.size) return index
            start += tree.columns.size
        }
        return null
    }

    fun navigationTreeRootColumnIndex(treeIndex: Int): Int? {
        if (treeIndex !in navigationTrees.indices) return null
        return navigationTrees.take(treeIndex).sumOf { it.columns.size }
    }

    fun navigationTreeDirectoryColumnIndex(treeIndex: Int, path: String): Int? {
        val treeStart = navigationTreeRootColumnIndex(treeIndex) ?: return null
        val localIndex = navigationTrees[treeIndex].columns.indexOfFirst { column ->
            (column as? ColumnType.Directory)?.data?.path == path
        }
        return localIndex.takeIf { it >= 0 }?.let { treeStart + it }
    }

    fun isNavigationTreeRootColumn(columnIndex: Int): Boolean =
        navigationTrees.indices.any { treeIndex -> navigationTreeRootColumnIndex(treeIndex) == columnIndex }

    override fun equals(other: Any?): Boolean =
        other is FinderState && navigationTrees == other.navigationTrees && terminalStates == other.terminalStates

    override fun hashCode(): Int = 31 * navigationTrees.hashCode() + terminalStates.hashCode()

    override fun toString(): String =
        "FinderState(columns=$columns, selectedIndices=$selectedIndices, terminalStates=$terminalStates)"
}

private fun createNavigationTrees(
    columns: List<ColumnType>,
    selectedIndices: List<Int>,
    treeIds: List<Long?>?
): List<NavigationTreeState> {
    val slices = splitNavigationTrees(columns, selectedIndices)
    var nextId = (treeIds.orEmpty().filterNotNull().filter { it > 0L }.maxOrNull() ?: 0L) + 1L
    val usedIds = mutableSetOf<Long>()
    return slices.map { slice ->
        val savedId = treeIds?.getOrNull(slice.startIndex)?.takeIf { it > 0L && it !in usedIds }
        val id = savedId ?: generateTreeId(usedIds, nextId).also { nextId = it + 1L }
        usedIds += id
        NavigationTreeState(id, slice.columns, slice.selectedIndices)
    }
}

private fun generateTreeId(usedIds: Set<Long>, firstCandidate: Long): Long {
    var candidate = firstCandidate.coerceAtLeast(1L)
    while (candidate in usedIds) candidate++
    return candidate
}

private fun splitNavigationTrees(
    columns: List<ColumnType>,
    selectedIndices: List<Int>
): List<NavigationTreeSlice> {
    if (columns.isEmpty()) return emptyList()
    val starts = columns.indices.filter { index -> index == 0 || columns[index].isPinned }
    return starts.mapIndexed { treeIndex, start ->
        val end = starts.getOrNull(treeIndex + 1) ?: columns.size
        NavigationTreeSlice(
            startIndex = start,
            columns = columns.subList(start, end).toList(),
            selectedIndices = (start until end).map { selectedIndices.getOrElse(it) { -1 } }
        )
    }
}

private fun reconcileNavigationTrees(
    previousTrees: List<NavigationTreeState>,
    nextSlices: List<NavigationTreeSlice>
): List<NavigationTreeState> {
    if (nextSlices.isEmpty()) return emptyList()
    val assignedIds = MutableList<Long?>(nextSlices.size) { null }
    val usedPrevious = mutableSetOf<Int>()
    val candidates = buildList {
        previousTrees.forEachIndexed { previousIndex, previous ->
            val previousColumns = previous.columns.mapTo(mutableSetOf(), ::treeColumnIdentity)
            nextSlices.forEachIndexed { nextIndex, next ->
                val nextColumns = next.columns.mapTo(mutableSetOf(), ::treeColumnIdentity)
                val overlap = previousColumns.count { it in nextColumns }
                if (overlap > 0) add(Triple(overlap, previousIndex, nextIndex))
            }
        }
    }.sortedWith(compareByDescending<Triple<Int, Int, Int>> { it.first }.thenBy { it.second }.thenBy { it.third })

    val usedNext = mutableSetOf<Int>()
    candidates.forEach { (_, previousIndex, nextIndex) ->
        if (previousIndex !in usedPrevious && nextIndex !in usedNext) {
            assignedIds[nextIndex] = previousTrees[previousIndex].id
            usedPrevious += previousIndex
            usedNext += nextIndex
        }
    }

    if (previousTrees.size == nextSlices.size) {
        previousTrees.indices.forEach { index ->
            if (index !in usedPrevious && index !in usedNext) {
                assignedIds[index] = previousTrees[index].id
                usedPrevious += index
                usedNext += index
            }
        }
    }

    var nextId = (previousTrees.maxOfOrNull { it.id } ?: 0L) + 1L
    val usedIds = assignedIds.filterNotNull().toMutableSet()
    return nextSlices.mapIndexed { index, slice ->
        val id = assignedIds[index] ?: generateTreeId(usedIds, nextId).also {
            nextId = it + 1L
            usedIds += it
        }
        NavigationTreeState(id, slice.columns, slice.selectedIndices)
    }
}

private fun treeColumnIdentity(column: ColumnType): String = when (column) {
    is ColumnType.Directory -> "directory:${column.path}"
    is ColumnType.ImagePreview -> "image:${column.path}"
    is ColumnType.AudioPreview -> "audio:${column.path}"
    is ColumnType.VideoPreview -> "video:${column.path}"
    is ColumnType.TextEditor -> "text:${column.path}"
    is ColumnType.NotesPreview -> "notes:${column.path}"
    is ColumnType.PdfPreview -> "pdf:${column.path}"
    is ColumnType.EpubPreview -> "epub:${column.path}"
    is ColumnType.SqlitePreview -> "sqlite:${column.path}"
    is ColumnType.StructuredPreview -> "structured:${column.format}:${column.path}"
    is ColumnType.Terminal -> "terminal:${column.path}"
}

fun restoredDirectorySelectedIndex(
    items: List<FileSystemItem>,
    savedSelectedPath: String?,
    nextColumnPath: String?
): Int {
    val savedIndex = savedSelectedPath?.let { path -> items.indexOfFirst { it.path == path } } ?: -1
    if (savedIndex >= 0) return savedIndex
    return nextColumnPath?.let { path -> items.indexOfFirst { it.path == path } } ?: -1
}

/** Restores active focus by stable tree ID, with ordinal and path fallbacks for older sessions. */
fun restoredActiveNavigationTreeId(
    state: FinderState,
    savedTreeId: Long?,
    savedTreeIndex: Int?,
    savedDirectoryPath: String?
): Long? {
    fun NavigationTreeState.containsDirectory(path: String?): Boolean =
        path == null || columns.any { column -> column is ColumnType.Directory && column.path == path }

    val treeById = savedTreeId?.let { id -> state.navigationTrees.firstOrNull { it.id == id } }
    treeById?.takeIf { it.containsDirectory(savedDirectoryPath) }?.let { return it.id }

    val treeByIndex = savedTreeIndex?.let { index -> state.navigationTrees.getOrNull(index) }
    treeByIndex?.takeIf { it.containsDirectory(savedDirectoryPath) }?.let { return it.id }

    return savedDirectoryPath?.let { path ->
        state.navigationTrees.firstOrNull { tree -> tree.containsDirectory(path) }?.id
    }
}

data class ReorderedNavigationTrees(
    val state: FinderState,
    /** Maps each column's old index to its index after reordering. */
    val oldToNewColumnIndices: List<Int>
)

/** Moves one navigation tree as a unit while preserving its identity and per-column selection. */
fun reorderNavigationTree(
    state: FinderState,
    sourceTreeIndex: Int,
    targetTreeIndex: Int
): ReorderedNavigationTrees? {
    val trees = state.navigationTrees
    if (sourceTreeIndex !in trees.indices || targetTreeIndex !in trees.indices) return null
    val columns = state.columns
    if (sourceTreeIndex == targetTreeIndex) {
        return ReorderedNavigationTrees(state, columns.indices.toList())
    }

    val oldStarts = trees.indices.map { treeIndex ->
        trees.take(treeIndex).sumOf { it.columns.size }
    }
    val reordered = trees.mapIndexed { index, tree -> index to tree }.toMutableList()
    val moved = reordered.removeAt(sourceTreeIndex)
    reordered.add(targetTreeIndex, moved)

    val oldToNew = MutableList(columns.size) { -1 }
    var nextIndex = 0
    val reorderedTrees = reordered.mapIndexed { newTreeIndex, (oldTreeIndex, tree) ->
        val normalizedColumns = tree.columns.mapIndexed { columnIndex, column ->
            if (columnIndex == 0) copyColumnPinned(column, newTreeIndex > 0) else column
        }
        val oldStart = oldStarts[oldTreeIndex]
        normalizedColumns.indices.forEach { columnIndex ->
            oldToNew[oldStart + columnIndex] = nextIndex + columnIndex
        }
        nextIndex += normalizedColumns.size
        tree.copy(columns = normalizedColumns)
    }

    return ReorderedNavigationTrees(
        state = state.copyWithNavigationTrees(reorderedTrees),
        oldToNewColumnIndices = oldToNew
    )
}

private fun copyColumnPinned(column: ColumnType, isPinned: Boolean): ColumnType = when (column) {
    is ColumnType.Directory -> column.copy(isPinned = isPinned)
    is ColumnType.ImagePreview -> column.copy(isPinned = isPinned)
    is ColumnType.AudioPreview -> column.copy(isPinned = isPinned)
    is ColumnType.VideoPreview -> column.copy(isPinned = isPinned)
    is ColumnType.TextEditor -> column.copy(isPinned = isPinned)
    is ColumnType.NotesPreview -> column.copy(isPinned = isPinned)
    is ColumnType.PdfPreview -> column.copy(isPinned = isPinned)
    is ColumnType.EpubPreview -> column.copy(isPinned = isPinned)
    is ColumnType.SqlitePreview -> column.copy(isPinned = isPinned)
    is ColumnType.StructuredPreview -> column.copy(isPinned = isPinned)
    is ColumnType.Terminal -> column.copy(isPinned = isPinned)
}

/** Splits a tree after a stable column identity and keeps its id on the copy */
enum class NavigationTreeDuplicatePlacement {
    AfterSourceTree,
    AtListEnd
}

data class NavigationTreeDuplicateTransition(
    val state: FinderState,
    val sourceTreeId: Long,
    val duplicateTreeId: Long
)

fun duplicateNavigationTreeFromColumn(
    state: FinderState,
    identity: NavigationColumnIdentity,
    placement: NavigationTreeDuplicatePlacement = NavigationTreeDuplicatePlacement.AfterSourceTree
): NavigationTreeDuplicateTransition? {
    val location = navigationTreeColumnLocation(state, identity) ?: return null
    val treeIndex = location.treeIndex
    val localIndex = location.columnIndex
    val tree = state.navigationTrees[treeIndex]
    val nextTreeId = (state.navigationTrees.maxOfOrNull { it.id } ?: 0L) + 1L
    val originalTree = tree.copy(
        id = nextTreeId,
        columns = tree.columns.take(localIndex + 1),
        selectedIndices = tree.selectedIndices.take(localIndex + 1)
    )
    // the copy keeps the old id so moved previews retain their composition keys
    val duplicateTree = NavigationTreeState(
        id = tree.id,
        columns = listOf(copyColumnPinned(tree.columns[localIndex], true)) + tree.columns.drop(localIndex + 1),
        selectedIndices = listOf(-1) + tree.selectedIndices.drop(localIndex + 1)
    )
    val nextTrees = state.navigationTrees.toMutableList().apply {
        this[treeIndex] = originalTree
        if (placement == NavigationTreeDuplicatePlacement.AtListEnd) {
            add(duplicateTree)
        } else {
            add(treeIndex + 1, duplicateTree)
        }
    }
    return NavigationTreeDuplicateTransition(
        state = state.copyWithNavigationTrees(nextTrees),
        sourceTreeId = nextTreeId,
        duplicateTreeId = tree.id
    )
}

/** Compatibility adapter for callers that still address a column by its flattened UI index. */
fun duplicateNavigationTreeFromColumn(
    state: FinderState,
    columnIndex: Int,
    placement: NavigationTreeDuplicatePlacement = NavigationTreeDuplicatePlacement.AfterSourceTree
): NavigationTreeDuplicateTransition? =
    navigationColumnIdentityForColumn(state, columnIndex)?.let { identity ->
        duplicateNavigationTreeFromColumn(state, identity, placement)
    }

data class ClosedColumnTransition(
    val state: FinderState,
    /** Maps surviving old column indices to their new indices; removed columns map to -1. */
    val oldToNewColumnIndices: List<Int>
)

/** Closes one column and its following dependents inside its owning navigation tree. */
fun closeColumnAndFollowingDependents(
    state: FinderState,
    identity: NavigationColumnIdentity
): ClosedColumnTransition? {
    val location = navigationTreeColumnLocation(state, identity) ?: return null
    val ownerTreeIndex = location.treeIndex
    val localIndex = location.columnIndex
    val removedTree = localIndex == 0
    val nextTrees = mutableListOf<NavigationTreeState>()
    val oldToNew = MutableList(state.navigationTrees.sumOf { it.columns.size }) { -1 }
    var oldStart = 0
    var newStart = 0

    state.navigationTrees.forEachIndexed { treeIndex, tree ->
        val retained = when {
            treeIndex != ownerTreeIndex -> tree
            removedTree -> null
            else -> {
                val closingColumn = tree.columns.getOrNull(localIndex)
                val nextColumns = tree.columns.take(localIndex)
                val nextIndices = tree.selectedIndices.take(localIndex)
                if (closingColumn is ColumnType.Directory) {
                    val key = navigationGraphKey(closingColumn.path)
                    val nextGraph = removeNavigationGraphSubtree(tree.graph, key)
                    tree.copy(
                        columns = nextColumns,
                        selectedIndices = nextIndices,
                        graph = nextGraph
                    )
                } else {
                    tree.copy(columns = nextColumns, selectedIndices = nextIndices)
                }
            }
        }
        if (retained != null) {
            retained.columns.indices.forEach { localColumnIndex ->
                oldToNew[oldStart + localColumnIndex] = newStart + localColumnIndex
            }
            nextTrees += retained
            newStart += retained.columns.size
        }
        oldStart += tree.columns.size
    }

    val nextState = state.copyWithNavigationTrees(nextTrees)
    return ClosedColumnTransition(nextState, oldToNew)
}

/** Compatibility adapter for callers that still address a column by its flattened UI index. */
fun closeColumnAndFollowingDependents(state: FinderState, columnIndex: Int): ClosedColumnTransition? =
    navigationColumnIdentityForColumn(state, columnIndex)?.let { identity ->
        closeColumnAndFollowingDependents(state, identity)
    }

/** Replaces a column and its dependent tail inside the owning tree, leaving other trees untouched. */
fun replaceNavigationTreeFromColumn(
    state: FinderState,
    identity: NavigationColumnIdentity,
    replacementColumns: List<ColumnType>,
    replacementSelectedIndices: List<Int>,
    terminalStates: Map<String, TerminalData> = state.terminalStates
): FinderState? {
    if (replacementColumns.size != replacementSelectedIndices.size) {
        return null
    }

    val location = navigationTreeColumnLocation(state, identity) ?: return null
    val treeIndex = location.treeIndex
    val localIndex = location.columnIndex
    val tree = state.navigationTrees[treeIndex]
    val nextColumns = tree.columns.take(localIndex) + replacementColumns
    val nextIndices = tree.selectedIndices.take(localIndex) + replacementSelectedIndices
    val nextTrees = state.navigationTrees.toMutableList()

    if (nextColumns.isEmpty()) {
        nextTrees.removeAt(treeIndex)
    } else {
        val normalizedColumns = nextColumns.toMutableList().apply {
            this[0] = copyColumnPinned(this[0], treeIndex > 0)
        }
        nextTrees[treeIndex] = tree.copy(columns = normalizedColumns, selectedIndices = nextIndices)
    }

    return state.copyWithNavigationTrees(nextTrees, terminalStates)
}

/** Compatibility adapter for callers that still address a column by its flattened UI index. */
fun replaceNavigationTreeFromColumn(
    state: FinderState,
    columnIndex: Int,
    replacementColumns: List<ColumnType>,
    replacementSelectedIndices: List<Int>,
    terminalStates: Map<String, TerminalData> = state.terminalStates
): FinderState? = navigationColumnIdentityForColumn(state, columnIndex)?.let { identity ->
    replaceNavigationTreeFromColumn(
        state = state,
        identity = identity,
        replacementColumns = replacementColumns,
        replacementSelectedIndices = replacementSelectedIndices,
        terminalStates = terminalStates
    )
}

fun dirtyEditorPathsRemoved(
    currentEditorPaths: List<String>,
    nextEditorPaths: List<String>,
    dirtyEditorPaths: Set<String>
): List<String> = currentEditorPaths
    .distinct()
    .filter { it in dirtyEditorPaths && it !in nextEditorPaths }

/** Appends a new navigation tree root while keeping all existing trees untouched. */
fun appendNavigationTreeRoot(state: FinderState, root: ColumnType.Directory): FinderState {
    val nextTree = NavigationTreeState(
        id = (state.navigationTrees.maxOfOrNull { it.id } ?: 0L) + 1L,
        columns = listOf(root.copy(isPinned = state.navigationTrees.isNotEmpty())),
        selectedIndices = listOf(-1)
    )
    return state.copyWithNavigationTrees(state.navigationTrees + nextTree)
}

/** Replaces the last navigation tree root while retaining preceding trees and their selections. */
fun replaceLastNavigationTreeRoot(state: FinderState, root: ColumnType.Directory): FinderState {
    if (state.navigationTrees.isEmpty()) {
        return FinderState(
            columns = listOf(root.copy(isPinned = false)),
            selectedIndices = listOf(-1),
            terminalStates = state.terminalStates
        )
    }

    val lastTreeIndex = state.navigationTrees.lastIndex
    val oldTree = state.navigationTrees[lastTreeIndex]
    val replacement = root.copy(isPinned = lastTreeIndex > 0)
    val nextTrees = state.navigationTrees.toMutableList().apply {
        this[lastTreeIndex] = oldTree.copy(
            columns = listOf(replacement),
            selectedIndices = listOf(-1)
        )
    }
    return state.copyWithNavigationTrees(nextTrees)
}
