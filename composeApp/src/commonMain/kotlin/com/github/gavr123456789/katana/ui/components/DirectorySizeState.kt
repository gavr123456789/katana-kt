package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.FileSystemItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import com.github.gavr123456789.katana.models.isStructuredTreePath
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

internal data class DirectorySizeState(
    val sizes: Map<String, Long>?,
    val isCalculating: Boolean,
    val total: Long?,
    val shares: Map<String, Float>
)

@Composable
internal fun rememberDirectorySizeState(
    path: String,
    items: List<FileSystemItem>,
    cachedSizes: Map<String, Long>,
    isSizeSortActive: Boolean,
    fileSystemProvider: FileSystemProvider?,
    onSizesCalculated: (Map<String, Long>) -> Unit
): DirectorySizeState {
    val itemSizeSnapshot = remember(items) {
        items.map { it.path to it.size }.sortedBy { it.first }
    }
    val cachedVisibleItemSizes = remember(items, cachedSizes) {
        items.map { it.path to cachedSizes[it.path] }
    }
    var sizes by remember(path) { mutableStateOf<Map<String, Long>?>(null) }
    var isCalculating by remember(path) { mutableStateOf(false) }

    LaunchedEffect(path, itemSizeSnapshot, cachedVisibleItemSizes, isSizeSortActive) {
        sizes = null
        if (!isSizeSortActive) {
            isCalculating = false
            return@LaunchedEffect
        }
        if (isStructuredTreePath(path)) {
            sizes = items.associate { it.path to it.size }
            isCalculating = false
            return@LaunchedEffect
        }
        if (cachedVisibleItemSizes.all { it.second != null }) {
            sizes = items.associate { it.path to cachedSizes.getValue(it.path) }
            isCalculating = false
            return@LaunchedEffect
        }
        isCalculating = true
        try {
            val calculatedSizes = recursiveDirectoryItemSizes(
                items = items,
                rootPath = path,
                fileSystemProvider = fileSystemProvider
            )
            sizes = items.associate { it.path to (calculatedSizes[it.path] ?: 0L) }
            onSizesCalculated(calculatedSizes)
        } finally {
            isCalculating = false
        }
    }

    val total = remember(sizes) {
        sizes?.values?.fold(0L) { running, size ->
            if (Long.MAX_VALUE - running < size) Long.MAX_VALUE else running + size
        }
    }
    val shares = remember(sizes, total) {
        if (total == null || total == 0L) {
            emptyMap()
        } else {
            sizes.orEmpty().mapValues { (_, size) ->
                (size.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }
    }
    return DirectorySizeState(sizes = sizes, isCalculating = isCalculating, total = total, shares = shares)
}

@Composable
internal fun rememberEmptyDirectories(
    path: String,
    items: List<FileSystemItem>,
    isLoading: Boolean,
    listState: LazyListState,
    fileSystemProvider: FileSystemProvider?
): Set<String> {
    var emptyDirectories by remember(path) { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(path, items, isLoading) {
        if (isLoading || isStructuredTreePath(path)) {
            emptyDirectories = emptySet()
            return@LaunchedEffect
        }
        val directoryPaths = items.filter { it.isDirectory }.mapTo(mutableSetOf()) { it.path }
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet() }
            .map { visibleKeys -> visibleKeys.intersect(directoryPaths) }
            .distinctUntilChanged()
            .collectLatest { visiblePaths ->
                emptyDirectories = emptyDirectories.intersect(visiblePaths)
                if (visiblePaths.isEmpty()) return@collectLatest
                withContext(Dispatchers.Default) {
                    val changes = Channel<String>(Channel.UNLIMITED)
                    val stopWatching = fileSystemProvider?.watchDirectories(visiblePaths) { changes.trySend(it) }
                    try {
                        suspend fun update(paths: Set<String>) {
                            paths.filterTo(mutableSetOf()) { candidate ->
                                fileSystemProvider?.isDirectoryEmpty(candidate) == true
                            }.let { empty ->
                                withContext(Dispatchers.Main) {
                                    emptyDirectories = (emptyDirectories - paths) + empty
                                }
                            }
                        }
                        update(visiblePaths)
                        for (changedPath in changes) {
                            delay(80)
                            val changedPaths = mutableSetOf(changedPath)
                            while (true) changedPaths += changes.tryReceive().getOrNull() ?: break
                            update(changedPaths.intersect(visiblePaths))
                        }
                    } finally {
                        stopWatching?.invoke()
                        changes.close()
                    }
                }
            }
    }
    return emptyDirectories
}
