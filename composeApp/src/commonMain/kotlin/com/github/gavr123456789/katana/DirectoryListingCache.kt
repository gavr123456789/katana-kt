package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem

/**
 * Keeps recent directory listings in memory so column reconstruction does not repeatedly hit disk.
 * The cache is bounded by both directory count and total cached rows. Mutations invalidate only
 * affected directories and moved subtrees.
 */
class DirectoryListingCache(
    private val fileSystemProvider: FileSystemProvider,
    private val capacity: Int = 128,
    private val maxCachedItems: Int = 25_000
) {
    private val snapshots = LinkedHashMap<String, List<FileSystemItem>>()
    private var cachedItemCount = 0

    init {
        require(capacity > 0) { "Directory listing cache capacity must be positive" }
        require(maxCachedItems > 0) { "Directory listing cache item limit must be positive" }
    }

    fun listFiles(path: String): List<FileSystemItem> {
        val key = normalizeDirectoryListingPath(path)
        val cached = removeSnapshot(key)
        if (cached != null) {
            storeSnapshot(key, cached)
            return cached
        }

        val loaded = fileSystemProvider.listFiles(path).toList()
        // An empty result can mean that the directory was temporarily unreadable (for example,
        // while a removable volume is becoming available). Do not cache it as a real empty folder.
        if (loaded.isNotEmpty() && loaded.size <= maxCachedItems) storeSnapshot(key, loaded)
        return loaded
    }

    fun invalidate(path: String) {
        removeSnapshot(normalizeDirectoryListingPath(path))
    }

    fun invalidateMany(paths: Iterable<String>) {
        paths.forEach(::invalidate)
    }

    /** Invalidates the directory itself and snapshots cached below it. */
    fun invalidateSubtree(path: String) {
        val root = normalizeDirectoryListingPath(path)
        if (root.isEmpty()) return
        snapshots.keys
            .filter { candidate -> isSameOrBelow(candidate, root) }
            .forEach(::removeSnapshot)
    }

    private fun storeSnapshot(key: String, items: List<FileSystemItem>) {
        snapshots[key] = items
        cachedItemCount += items.size
        while (snapshots.size > capacity || cachedItemCount > maxCachedItems) {
            val oldest = snapshots.keys.firstOrNull() ?: break
            removeSnapshot(oldest)
        }
    }

    private fun removeSnapshot(key: String): List<FileSystemItem>? {
        val removed = snapshots.remove(key) ?: return null
        cachedItemCount -= removed.size
        return removed
    }

    private fun isSameOrBelow(candidate: String, root: String): Boolean {
        if (candidate == root) return true
        val prefix = if (root.endsWith('/')) root else "$root/"
        return candidate.startsWith(prefix)
    }
}

/** Normalizes separators and trailing slashes while preserving filesystem root paths. */
fun normalizeDirectoryListingPath(path: String): String {
    if (path.isEmpty()) return path
    val normalized = path.replace('\\', '/')
    val isRoot = normalized == "/" ||
        (normalized.length == 3 && normalized[1] == ':' && normalized[2] == '/')
    return if (isRoot) normalized else normalized.trimEnd('/')
}
