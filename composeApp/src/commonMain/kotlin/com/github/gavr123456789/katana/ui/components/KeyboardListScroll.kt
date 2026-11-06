package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// keep keyboard rows visible like folder lists do
internal fun CoroutineScope.keepKeyboardItemVisible(
    listState: LazyListState,
    targetIndex: Int,
    sourceIndex: Int?,
    direction: Int,
    canCountItem: (Int) -> Boolean
) {
    val layoutInfo = listState.layoutInfo
    val visibleItems = layoutInfo.visibleItemsInfo
    val targetIsVisible = visibleItems.any { it.index == targetIndex && it.size > 0 }
    val remainingVisibleItems = visibleItems.count { itemInfo ->
        itemInfo.size > 0 &&
            canCountItem(itemInfo.index) &&
            (if (direction > 0) itemInfo.index > targetIndex else itemInfo.index < targetIndex)
    }

    if (targetIsVisible && remainingVisibleItems >= 3) return

    // keep the new row at the old row position so the list does not jump to the top
    val sourceInfo = sourceIndex?.let { index ->
        visibleItems.firstOrNull { it.index == index && it.size > 0 }
    }
    val scrollOffset = sourceInfo?.let { layoutInfo.viewportStartOffset - it.offset } ?: 0
    launch {
        listState.animateScrollToItem(targetIndex, scrollOffset)
    }
}
