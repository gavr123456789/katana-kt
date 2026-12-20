package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.normalizeDirectoryListingPath
import com.github.gavr123456789.katana.remapFilePath
import com.github.gavr123456789.katana.utils.getParentPath
import com.github.gavr123456789.katana.utils.sortItems

typealias DirectoryPinnedItems = Map<String, List<String>>

// keeps one ordered pin list per directory and drops empty or invalid entries
fun normalizeDirectoryPinnedItems(
    pinnedItems: DirectoryPinnedItems
): DirectoryPinnedItems {
    val normalized = linkedMapOf<String, List<String>>()
    pinnedItems.forEach { (rawPath, rawPins) ->
        val path = rawPath.trim()
        if (path.isEmpty()) return@forEach
        val pins = normalizeFavoritePaths(rawPins)
        if (pins.isNotEmpty()) normalized[path] = pins
    }
    return normalized
}

// pins missing items and unpins all of them when every item is already pinned
fun toggleDirectoryPinnedItems(
    pinnedItems: DirectoryPinnedItems,
    directoryPath: String,
    itemPaths: List<String>
): DirectoryPinnedItems {
    val path = directoryPath.trim()
    val items = normalizeFavoritePaths(itemPaths)
    val current = normalizeDirectoryPinnedItems(pinnedItems)
    if (path.isEmpty() || items.isEmpty()) return current

    val existing = current[path].orEmpty()
    val nextPins = if (items.all { it in existing }) {
        existing.filterNot { it in items }
    } else {
        existing + items.filterNot { it in existing }
    }
    return if (nextPins.isEmpty()) current - path else current + (path to nextPins)
}

// moves pin entries after file operations and drops items that left their directory
fun remapDirectoryPinnedItems(
    pinnedItems: DirectoryPinnedItems,
    mappings: Map<String, String>
): DirectoryPinnedItems {
    if (mappings.isEmpty()) return normalizeDirectoryPinnedItems(pinnedItems)

    val merged = linkedMapOf<String, MutableList<String>>()
    normalizeDirectoryPinnedItems(pinnedItems).forEach { (directoryPath, pins) ->
        val mappedDirectory = remapFilePath(directoryPath, mappings)
        val destination = merged.getOrPut(mappedDirectory) { mutableListOf() }
        pins.forEach { pin ->
            val mappedPin = remapFilePath(pin, mappings)
            if (isItemInDirectory(mappedPin, mappedDirectory) && mappedPin !in destination) {
                destination += mappedPin
            }
        }
    }
    return normalizeDirectoryPinnedItems(merged.mapValues { (_, pins) -> pins })
}

private fun isItemInDirectory(itemPath: String, directoryPath: String): Boolean =
    normalizeDirectoryListingPath(getParentPath(itemPath)) == normalizeDirectoryListingPath(directoryPath)

// moves pinned items to the top while keeping the sorted order inside both parts
fun applyDirectoryPinnedItems(
    columnData: ColumnData,
    pinnedItems: List<String>
): ColumnData {
    if (pinnedItems.isEmpty()) return columnData
    val items = withPinnedItemsFirst(columnData.items, pinnedItems)
    if (items == columnData.items) return columnData
    return columnData.copy(items = items)
}

// moves entries with pinned paths to the top and keeps the order of the rest
fun <T> withPinnedEntriesFirst(
    entries: List<T>,
    pinnedPaths: Set<String>,
    pathOf: (T) -> String
): List<T> {
    if (pinnedPaths.isEmpty()) return entries
    if (entries.none { pathOf(it) in pinnedPaths }) return entries
    return entries.filter { pathOf(it) in pinnedPaths } +
        entries.filterNot { pathOf(it) in pinnedPaths }
}

fun withPinnedItemsFirst(
    items: List<FileSystemItem>,
    pinnedItems: List<String>
): List<FileSystemItem> = withPinnedEntriesFirst(items, pinnedItems.toSet()) { it.path }

// sorts items and keeps pinned ones on top
fun sortDirectoryItems(
    items: List<FileSystemItem>,
    sortType: SortType,
    sortOrder: SortOrder,
    pinnedItems: List<String>
): List<FileSystemItem> = withPinnedItemsFirst(
    sortItems(items, sortType, sortOrder),
    pinnedItems
)
