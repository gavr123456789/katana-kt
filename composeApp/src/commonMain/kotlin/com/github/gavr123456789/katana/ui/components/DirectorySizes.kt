package com.github.gavr123456789.katana.ui.components

import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.FileSystemItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val BYTES_PER_MEGABYTE = 1_000_000L
private const val BYTES_PER_GIGABYTE = 1_000_000_000L
internal const val SIZE_LABEL_MIN_BYTES = 20 * BYTES_PER_MEGABYTE

internal fun formatDirectoryItemSize(sizeBytes: Long): String {
    val safeSize = sizeBytes.coerceAtLeast(0L)
    if (safeSize < BYTES_PER_GIGABYTE) {
        return "${safeSize / BYTES_PER_MEGABYTE} MB"
    }

    val wholeGigabytes = safeSize / BYTES_PER_GIGABYTE
    val remainder = safeSize % BYTES_PER_GIGABYTE
    val roundedTenths = (remainder * 10 + BYTES_PER_GIGABYTE / 2) / BYTES_PER_GIGABYTE
    return if (roundedTenths == 10L) {
        "${wholeGigabytes + 1}.0 GB"
    } else {
        "$wholeGigabytes.$roundedTenths GB"
    }
}

internal suspend fun recursiveDirectoryItemSizes(
    items: List<FileSystemItem>,
    rootPath: String,
    fileSystemProvider: FileSystemProvider?
): Map<String, Long> = withContext(Dispatchers.Default) {
    val sizes = mutableMapOf<String, Long>()
    val directoryContents = mutableMapOf(rootPath to items)
    val directoryScanOrder = mutableListOf(rootPath)
    val pendingDirectories = mutableListOf<Pair<String, Int>>()
    val visitedDirectories = mutableSetOf(normalizeSizePath(rootPath))
    items.forEach { item ->
        if (item.isDirectory) {
            pendingDirectories += item.path to 1
        } else {
            sizes[item.path] = item.size.coerceAtLeast(0L)
        }
    }
    val context = currentCoroutineContext()

    while (pendingDirectories.isNotEmpty()) {
        context.ensureActive()
        val (directoryPath, depth) = pendingDirectories.removeAt(pendingDirectories.lastIndex)
        if (!visitedDirectories.add(normalizeSizePath(directoryPath))) continue
        val children = fileSystemProvider?.listFiles(directoryPath).orEmpty()
        directoryContents[directoryPath] = children
        directoryScanOrder += directoryPath
        children.forEach { child ->
            context.ensureActive()
            if (child.isDirectory) {
                if (depth < 256) pendingDirectories += child.path to depth + 1
            } else {
                sizes[child.path] = child.size.coerceAtLeast(0L)
            }
        }
    }

    directoryScanOrder.asReversed().forEach { directoryPath ->
        context.ensureActive()
        val totalSize = directoryContents[directoryPath].orEmpty().fold(0L) { total, child ->
            val childSize = sizes[child.path] ?: child.size.coerceAtLeast(0L)
            addDirectorySize(total, childSize)
        }
        sizes[directoryPath] = totalSize
    }

    sizes.toMap()
}

private fun addDirectorySize(total: Long, size: Long): Long {
    val safeSize = size.coerceAtLeast(0L)
    return if (Long.MAX_VALUE - total < safeSize) Long.MAX_VALUE else total + safeSize
}

private fun normalizeSizePath(path: String): String {
    val normalized = path.replace('\\', '/')
    val isRoot = normalized == "/" ||
        (normalized.length == 3 && normalized[1] == ':' && normalized[2] == '/')
    return if (isRoot) normalized else normalized.trimEnd('/')
}
