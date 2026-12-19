package com.github.gavr123456789.katana.models

import androidx.compose.ui.input.key.Key
import com.github.gavr123456789.katana.utils.getDateGroup
import com.github.gavr123456789.katana.utils.getTypeGroup

data class DirectoryItemGroup(
    val title: String,
    val itemIndices: List<Int>
)

data class DirectoryGroupingLayout(
    val groups: List<DirectoryItemGroup>,
    val itemIndicesInDisplayOrder: List<Int>,
    val visibleItemIndices: List<Int>,
    /** Physical LazyColumn indices, including collapsed rows retained for height animation. */
    val lazyIndexByItemIndex: Map<Int, Int>,
    val headerLazyIndexByTitle: Map<String, Int>
)

// title of the implicit group that keeps pinned items above the sorted groups
const val pinnedDirectoryGroupTitle = "Pinned"

sealed interface DirectoryKeyboardTarget {
    data class GroupHeader(val title: String) : DirectoryKeyboardTarget
    data class Item(val itemIndex: Int) : DirectoryKeyboardTarget
}

/**
 * Builds the visible row indices for a directory without changing its sorted item list.
 * Group headers always have a row. Collapsed rows stay in the physical list for visibility
 * animation, but are omitted from the visible item indices used by keyboard navigation.
 */
fun directoryGroupingLayout(
    items: List<FileSystemItem>,
    sortType: SortType,
    collapsedGroupTitles: Set<String> = emptySet(),
    pinnedPaths: Set<String> = emptySet()
): DirectoryGroupingLayout {
    if (sortType != SortType.TYPE && sortType != SortType.DATE) {
        val visibleIndices = items.indices.toList()
        return DirectoryGroupingLayout(
            groups = emptyList(),
            itemIndicesInDisplayOrder = visibleIndices,
            visibleItemIndices = visibleIndices,
            lazyIndexByItemIndex = visibleIndices.associateWith { it },
            headerLazyIndexByTitle = emptyMap()
        )
    }

    val groupedIndices = linkedMapOf<String, MutableList<Int>>()
    if (pinnedPaths.isNotEmpty()) {
        val pinnedIndices = mutableListOf<Int>()
        items.forEachIndexed { index, item ->
            if (item.path in pinnedPaths) pinnedIndices += index
        }
        if (pinnedIndices.isNotEmpty()) groupedIndices[pinnedDirectoryGroupTitle] = pinnedIndices
    }
    items.forEachIndexed { index, item ->
        if (item.path in pinnedPaths) return@forEachIndexed
        val title = when (sortType) {
            SortType.TYPE -> getTypeGroup(item)
            SortType.DATE -> getDateGroup(item.lastModified)
        }
        groupedIndices.getOrPut(title) { mutableListOf() }.add(index)
    }

    val groups = groupedIndices.map { (title, indices) ->
        DirectoryItemGroup(title, indices.toList())
    }
    val visibleItemIndices = mutableListOf<Int>()
    val lazyIndexByItemIndex = mutableMapOf<Int, Int>()
    val headerLazyIndexByTitle = mutableMapOf<String, Int>()
    var lazyIndex = 0

    groups.forEach { group ->
        headerLazyIndexByTitle[group.title] = lazyIndex++
        val isCollapsed = group.title in collapsedGroupTitles
        group.itemIndices.forEach { itemIndex ->
            lazyIndexByItemIndex[itemIndex] = lazyIndex++
            if (!isCollapsed) visibleItemIndices += itemIndex
        }
    }

    return DirectoryGroupingLayout(
        groups = groups,
        itemIndicesInDisplayOrder = groups.flatMap { it.itemIndices },
        visibleItemIndices = visibleItemIndices,
        lazyIndexByItemIndex = lazyIndexByItemIndex,
        headerLazyIndexByTitle = headerLazyIndexByTitle
    )
}

fun toggleCollapsedDirectoryGroup(collapsedGroupTitles: Set<String>, title: String): Set<String> =
    if (title in collapsedGroupTitles) collapsedGroupTitles - title else collapsedGroupTitles + title

fun isToggleAllDirectoryGroupsShortcut(
    key: Key,
    ctrlPressed: Boolean,
    metaPressed: Boolean,
    sortType: SortType
): Boolean = key == Key.G &&
    (ctrlPressed || metaPressed) &&
    (sortType == SortType.TYPE || sortType == SortType.DATE)

fun toggleAllCollapsedDirectoryGroups(
    groupTitles: Collection<String>,
    collapsedGroupTitles: Set<String>
): Set<String> {
    val allTitles = groupTitles.toSet()
    return if (allTitles.isNotEmpty() && allTitles.all { it in collapsedGroupTitles }) {
        emptySet()
    } else {
        allTitles
    }
}

/** Returns the first directory row that is actually displayed and can receive keyboard focus. */
fun firstFocusableDirectoryItemIndex(layout: DirectoryGroupingLayout): Int? =
    layout.visibleItemIndices.firstOrNull()

/**
 * Moves through displayed file rows only. If the current keyboard focus is in a collapsed group,
 * the next step continues from that hidden item's position in the full grouped display order.
 */
fun nextVisibleDirectoryItemIndex(
    currentItemIndex: Int,
    direction: Int,
    visibleItemIndices: List<Int>,
    itemIndicesInDisplayOrder: List<Int> = visibleItemIndices
): Int? {
    if (direction == 0 || visibleItemIndices.isEmpty()) return null

    val step = direction.compareTo(0)
    val currentVisiblePosition = visibleItemIndices.indexOf(currentItemIndex)
    if (currentVisiblePosition >= 0) {
        return visibleItemIndices.getOrNull(currentVisiblePosition + step)
    }

    val currentDisplayPosition = itemIndicesInDisplayOrder.indexOf(currentItemIndex)
    if (currentDisplayPosition >= 0) {
        val visibleItems = visibleItemIndices.toSet()
        if (step > 0) {
            for (position in currentDisplayPosition + 1 until itemIndicesInDisplayOrder.size) {
                itemIndicesInDisplayOrder[position].takeIf { it in visibleItems }?.let { return it }
            }
        } else {
            for (position in currentDisplayPosition - 1 downTo 0) {
                itemIndicesInDisplayOrder[position].takeIf { it in visibleItems }?.let { return it }
            }
        }
        return null
    }

    return if (step > 0) {
        visibleItemIndices.firstOrNull { it > currentItemIndex }
    } else {
        visibleItemIndices.lastOrNull { it < currentItemIndex }
    }
}

fun nextVisibleDirectoryItemIndexFromGroupHeader(
    layout: DirectoryGroupingLayout,
    groupTitle: String,
    direction: Int
): Int? {
    if (direction == 0) return null
    val headerIndex = layout.headerLazyIndexByTitle[groupTitle] ?: return null
    return if (direction > 0) {
        layout.visibleItemIndices.firstOrNull { itemIndex ->
            (layout.lazyIndexByItemIndex[itemIndex] ?: Int.MIN_VALUE) > headerIndex
        }
    } else {
        layout.visibleItemIndices.lastOrNull { itemIndex ->
            (layout.lazyIndexByItemIndex[itemIndex] ?: Int.MAX_VALUE) < headerIndex
        }
    }
}

/** Group headers and visible file rows in their on-screen order, for arrow-key navigation. */
fun directoryKeyboardTargets(layout: DirectoryGroupingLayout): List<DirectoryKeyboardTarget> {
    if (layout.groups.isEmpty()) {
        return layout.visibleItemIndices.map { DirectoryKeyboardTarget.Item(it) }
    }

    val visibleItems = layout.visibleItemIndices.toSet()
    return buildList {
        layout.groups.forEach { group ->
            add(DirectoryKeyboardTarget.GroupHeader(group.title))
            group.itemIndices
                .filter { it in visibleItems }
                .forEach { itemIndex -> add(DirectoryKeyboardTarget.Item(itemIndex)) }
        }
    }
}

/** Returns the adjacent visible row or category header in display order. */
fun nextDirectoryKeyboardTarget(
    layout: DirectoryGroupingLayout,
    focusedGroupTitle: String?,
    focusedItemIndex: Int,
    direction: Int
): DirectoryKeyboardTarget? {
    if (direction == 0) return null
    val targets = directoryKeyboardTargets(layout)
    if (targets.isEmpty()) return null

    val currentTarget = when {
        focusedGroupTitle != null -> DirectoryKeyboardTarget.GroupHeader(focusedGroupTitle)
        focusedItemIndex in layout.visibleItemIndices -> DirectoryKeyboardTarget.Item(focusedItemIndex)
        else -> layout.groups.firstOrNull { focusedItemIndex in it.itemIndices }
            ?.takeIf { focusedItemIndex >= 0 }
            ?.let { DirectoryKeyboardTarget.GroupHeader(it.title) }
    }
    val currentPosition = currentTarget?.let(targets::indexOf) ?: -1
    if (currentPosition < 0) return if (direction > 0) targets.first() else targets.last()

    return targets.getOrNull(currentPosition + direction.compareTo(0))
}
