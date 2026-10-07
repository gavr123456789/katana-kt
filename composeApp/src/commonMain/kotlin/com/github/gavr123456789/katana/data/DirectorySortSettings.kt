package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.remapFilePath
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.sortItems
import kotlinx.serialization.Serializable

@Serializable
data class DirectorySortPreference(
    val sortType: SortType = SortType.NAME,
    val sortOrder: SortOrder = SortOrder.ASCENDING
)

fun normalizeDirectorySortPreferences(
    preferences: Map<String, DirectorySortPreference>
): Map<String, DirectorySortPreference> =
    preferences.filterKeys { it.isNotBlank() }

/** Applies successful folder move/rename/restore mappings, letting moved folders keep their view. */
fun remapDirectorySortPreferences(
    preferences: Map<String, DirectorySortPreference>,
    mappings: Map<String, String>
): Map<String, DirectorySortPreference> {
    if (mappings.isEmpty()) return normalizeDirectorySortPreferences(preferences)

    val normalized = normalizeDirectorySortPreferences(preferences)
    val movedEntries = normalized.entries.mapNotNull { (path, preference) ->
        val destination = remapFilePath(path, mappings)
        if (destination == path) null else (path to destination) to preference
    }
    val movedSources = movedEntries.mapTo(mutableSetOf()) { it.first.first }
    val movedDestinations = movedEntries.mapTo(mutableSetOf()) { it.first.second }
    val remapped = normalized
        .filterKeys { it !in movedSources && it !in movedDestinations }
        .toMutableMap()
    movedEntries.forEach { (paths, preference) -> remapped[paths.second] = preference }
    return remapped
}

fun applyDirectorySortPreference(
    columnData: ColumnData,
    preference: DirectorySortPreference?
): ColumnData {
    if (preference == null) return columnData
    return columnData.copy(
        items = sortItems(columnData.items, preference.sortType, preference.sortOrder),
        sortType = preference.sortType,
        sortOrder = preference.sortOrder
    )
}
