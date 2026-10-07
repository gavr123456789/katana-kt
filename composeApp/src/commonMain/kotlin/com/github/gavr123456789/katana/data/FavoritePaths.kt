package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.remapFilePath

/** Normalizes absolute paths while retaining the caller's order and dropping duplicates. */
fun normalizeFavoritePaths(paths: List<String>): List<String> = paths
    .mapNotNull(::normalizeFavoritePath)
    .distinct()

private fun normalizeFavoritePath(rawPath: String): String? {
    val path = rawPath.trim().replace('\\', '/')
    val driveRoot = path.length >= 3 && path[0].isLetter() && path[1] == ':' && path[2] == '/'
    if (!path.startsWith('/') && !driveRoot) return null

    val prefix = when {
        driveRoot -> path.substring(0, 3)
        path.startsWith("//") -> "//"
        else -> "/"
    }
    val tail = when {
        driveRoot -> path.substring(3)
        prefix == "//" -> path.dropWhile { it == '/' }
        else -> path.dropWhile { it == '/' }
    }
    val segments = mutableListOf<String>()
    tail.split('/').forEach { segment ->
        when (segment) {
            "", "." -> Unit
            ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
            else -> segments += segment
        }
    }
    return if (segments.isEmpty()) prefix else prefix + segments.joinToString("/")
}

/** Mirrors the folder-only toggle in the Godot UI: remove all when all are saved, otherwise add missing folders. */
fun toggleFavoritePaths(currentPaths: List<String>, selectedFolders: List<String>): List<String> {
    val current = normalizeFavoritePaths(currentPaths)
    val selected = normalizeFavoritePaths(selectedFolders)
    if (selected.isEmpty()) return current

    return if (selected.all { it in current }) {
        current.filterNot { it in selected }
    } else {
        current + selected.filterNot { it in current }
    }
}

/** Moves a favorite to its final zero-based position while preserving every other entry's relative order. */
fun reorderFavoritePaths(paths: List<String>, path: String, targetIndex: Int): List<String> {
    val ordered = normalizeFavoritePaths(paths).toMutableList()
    val sourceIndex = ordered.indexOf(normalizeFavoritePaths(listOf(path)).singleOrNull())
    if (sourceIndex < 0 || ordered.isEmpty()) return ordered
    val moved = ordered.removeAt(sourceIndex)
    ordered.add(targetIndex.coerceIn(0, ordered.size), moved)
    return ordered
}

/** Applies successful move/rename mappings to favorite folders, retaining order and removing duplicates. */
fun remapFavoritePaths(paths: List<String>, mappings: Map<String, String>): List<String> =
    normalizeFavoritePaths(paths.map { remapFilePath(it, mappings) })
