package com.github.gavr123456789.katana.models

import kotlinx.serialization.Serializable

@Serializable
data class SelectionAnchor(
    val directoryPath: String,
    val itemPath: String
)

data class SelectionGestureResult(
    val selectedPaths: Set<String>,
    val anchor: SelectionAnchor
)

/** Applies the Godot-style Ctrl/Cmd toggle and inclusive Shift range for one directory column. */
fun applySelectionGesture(
    currentPaths: Set<String>,
    anchor: SelectionAnchor?,
    directoryPath: String,
    targetPath: String,
    orderedPaths: List<String>,
    additive: Boolean,
    rangeSelect: Boolean
): SelectionGestureResult {
    if (rangeSelect && anchor?.directoryPath == directoryPath) {
        val ranged = selectPathRange(currentPaths, orderedPaths, anchor.itemPath, targetPath, additive)
        if (ranged != null) return SelectionGestureResult(ranged, anchor)
    }

    val toggled = if (targetPath in currentPaths) currentPaths - targetPath else currentPaths + targetPath
    return SelectionGestureResult(toggled, SelectionAnchor(directoryPath, targetPath))
}

/** Returns null when either endpoint is absent, allowing callers to fall back to a single-item toggle. */
fun selectPathRange(
    currentPaths: Set<String>,
    orderedPaths: List<String>,
    anchorPath: String,
    targetPath: String,
    additive: Boolean
): Set<String>? {
    val anchorIndex = orderedPaths.indexOf(anchorPath)
    val targetIndex = orderedPaths.indexOf(targetPath)
    if (anchorIndex < 0 || targetIndex < 0) return null
    val range = orderedPaths
        .subList(minOf(anchorIndex, targetIndex), maxOf(anchorIndex, targetIndex) + 1)
        .toSet()
    return if (additive) currentPaths + range else range
}

fun selectAllPaths(orderedPaths: List<String>): Set<String> = orderedPaths.toSet()

/** Starts keyboard movement at the first item, then clamps at both list boundaries. */
fun nextKeyboardFocusIndex(currentIndex: Int, itemCount: Int, direction: Int): Int? {
    if (itemCount <= 0 || direction == 0) return null
    if (currentIndex !in 0 until itemCount) return 0
    return (currentIndex + direction).coerceIn(0, itemCount - 1)
}
