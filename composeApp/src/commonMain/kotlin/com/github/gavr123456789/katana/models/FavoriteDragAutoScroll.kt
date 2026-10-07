package com.github.gavr123456789.katana.models

/** Returns a per-frame scroll delta when a dragged favorite approaches a list edge. */
fun favoriteDragAutoScrollDelta(
    pointerY: Float,
    viewportStart: Float,
    viewportEnd: Float,
    edgeSize: Float,
    maxStep: Float
): Float {
    val viewportHeight = viewportEnd - viewportStart
    if (
        !pointerY.isFinite() ||
        !viewportStart.isFinite() ||
        !viewportEnd.isFinite() ||
        !edgeSize.isFinite() ||
        !maxStep.isFinite() ||
        viewportHeight <= 0f ||
        edgeSize <= 0f ||
        maxStep <= 0f
    ) return 0f

    val effectiveEdge = edgeSize.coerceAtMost(viewportHeight / 2f)
    val topDistance = viewportStart + effectiveEdge - pointerY
    if (topDistance > 0f) {
        return -maxStep * (topDistance / effectiveEdge).coerceIn(0f, 1f)
    }

    val bottomDistance = pointerY - (viewportEnd - effectiveEdge)
    if (bottomDistance > 0f) {
        return maxStep * (bottomDistance / effectiveEdge).coerceIn(0f, 1f)
    }
    return 0f
}
