package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.remapFilePath

typealias CollapsedDirectoryGroups = Map<String, Map<String, List<String>>>

/** Keeps only persisted collapse entries for the supported grouped sort modes. */
fun normalizeCollapsedDirectoryGroups(groups: CollapsedDirectoryGroups): CollapsedDirectoryGroups {
    val normalized = linkedMapOf<String, Map<String, List<String>>>()
    groups.forEach { (rawPath, bySortType) ->
        val path = rawPath.trim()
        if (path.isEmpty()) return@forEach

        val normalizedSortTypes = bySortType.mapNotNull { (rawSortType, titles) ->
            val sortType = rawSortType.trim().uppercase()
            if (sortType != "TYPE" && sortType != "DATE") return@mapNotNull null
            val uniqueTitles = titles.map(String::trim).filter(String::isNotEmpty).distinct().sorted()
            if (uniqueTitles.isEmpty()) null else sortType to uniqueTitles
        }.toMap()
        if (normalizedSortTypes.isNotEmpty()) normalized[path] = normalizedSortTypes
    }
    return normalized
}

/** Replaces one directory's collapse state for one grouped sort mode. */
fun updateCollapsedDirectoryGroups(
    groups: CollapsedDirectoryGroups,
    directoryPath: String,
    sortType: String,
    collapsedTitles: Set<String>
): CollapsedDirectoryGroups {
    val path = directoryPath.trim()
    val mode = sortType.trim().uppercase()
    if (path.isEmpty() || (mode != "TYPE" && mode != "DATE")) return normalizeCollapsedDirectoryGroups(groups)

    val current = normalizeCollapsedDirectoryGroups(groups)
    val bySortType = current[path].orEmpty()
    val titles = collapsedTitles.map(String::trim).filter(String::isNotEmpty).distinct().sorted()
    val nextBySortType = if (titles.isEmpty()) bySortType - mode else bySortType + (mode to titles)
    val next = if (nextBySortType.isEmpty()) current - path else current + (path to nextBySortType)
    return normalizeCollapsedDirectoryGroups(next)
}

/** Carries collapse state through successful folder moves and merges colliding remapped keys. */
fun remapCollapsedDirectoryGroups(
    groups: CollapsedDirectoryGroups,
    mappings: Map<String, String>
): CollapsedDirectoryGroups {
    if (mappings.isEmpty()) return normalizeCollapsedDirectoryGroups(groups)

    val merged = linkedMapOf<String, MutableMap<String, MutableSet<String>>>()
    normalizeCollapsedDirectoryGroups(groups).forEach { (path, bySortType) ->
        val mappedPath = remapFilePath(path, mappings)
        val destination = merged.getOrPut(mappedPath) { linkedMapOf() }
        bySortType.forEach { (sortType, titles) ->
            destination.getOrPut(sortType) { linkedSetOf() }.addAll(titles)
        }
    }
    return normalizeCollapsedDirectoryGroups(
        merged.mapValues { (_, bySortType) -> bySortType.mapValues { (_, titles) -> titles.toList() } }
    )
}
