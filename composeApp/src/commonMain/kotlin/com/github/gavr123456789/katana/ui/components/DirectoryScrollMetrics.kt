package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import kotlin.math.ceil

internal data class DirectoryScrollMetrics(
    val progress: Float,
    val thumbFraction: Float,
    val maxScrollPx: Float
)

internal class DirectoryItemMetrics(
    val lazyItemKeys: List<String>,
    val collapsedItemKeys: Set<String>,
    val heights: Map<String, Int>,
    val defaultFileRowHeightPx: Float,
    val defaultGroupHeaderHeightPx: Float
) {
    fun estimatedItemHeightPx(key: String): Int {
        if (key in collapsedItemKeys) return 0
        heights[key]?.takeIf { it > 0 }?.let { return it }
        return when {
            key == "directory_empty_state" || key == "directory_filter_empty_state" -> 0
            key.startsWith("group_header:") -> ceil(defaultGroupHeaderHeightPx).toInt()
            else -> ceil(defaultFileRowHeightPx).toInt()
        }
    }

    fun itemHeightAt(index: Int): Int =
        lazyItemKeys.getOrNull(index)?.let(::estimatedItemHeightPx) ?: 0

    fun prefixHeightPx(index: Int, itemSpacingPx: Float): Float {
        var prefix = 0f
        for (itemIndex in 0 until index) {
            prefix += itemHeightAt(itemIndex) + itemSpacingPx
        }
        return prefix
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
}

internal fun LazyListLayoutInfo.scrollMetrics(
    metrics: DirectoryItemMetrics
): DirectoryScrollMetrics? {
    val totalItems = totalItemsCount
    if (totalItems <= 1) return null
    val itemSpacingPx = mainAxisItemSpacing.toFloat()
    var contentHeightPx = 0f
    for (itemIndex in 0 until totalItems) {
        contentHeightPx += metrics.itemHeightAt(itemIndex)
        if (itemIndex < totalItems - 1) contentHeightPx += itemSpacingPx
    }
    val viewportHeightPx = (viewportEndOffset - viewportStartOffset).toFloat()
    val maxScrollPx = contentHeightPx - viewportHeightPx
    val firstItem = visibleItemsInfo.firstOrNull() ?: return null
    if (maxScrollPx <= 0f) return null
    val scrolledInsideItemPx = (-firstItem.offset.toFloat()).coerceAtLeast(0f)
    val scrolledPx = metrics.prefixHeightPx(firstItem.index, itemSpacingPx) + scrolledInsideItemPx
    return DirectoryScrollMetrics(
        progress = (scrolledPx / maxScrollPx).coerceIn(0f, 1f),
        thumbFraction = (viewportHeightPx / contentHeightPx).coerceIn(0.05f, 1f),
        maxScrollPx = maxScrollPx
    )
}
