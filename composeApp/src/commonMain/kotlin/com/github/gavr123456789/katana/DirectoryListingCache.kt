package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * keeps recent directory listings in memory so column reconstruction does not repeatedly hit disk
 * the cache is bounded by both directory count and total cached rows
 * mutations invalidate only affected directories and moved subtrees
 */
@OptIn(ExperimentalAtomicApi::class)
class DirectoryListingCache(
    private val fileSystemProvider: FileSystemProvider,
    private val capacity: Int = 128,
    private val maxCachedItems: Int = 25_000
) {
    private val store = AtomicReference(CacheData(emptyMap(), 0, 0))

    init {
        require(capacity > 0) { "Directory listing cache capacity must be positive" }
        require(maxCachedItems > 0) { "Directory listing cache item limit must be positive" }
    }

    fun listFiles(path: String): List<FileSystemItem> {
        val key = normalizeDirectoryListingPath(path)
        val current = store.load()
        val cached = current.snapshots[key]
        if (cached != null) {
            touchSnapshot(key, cached)
            return cached
        }

        val loaded = fileSystemProvider.listFiles(path).toList()
        // an empty result can mean that the directory was temporarily unreadable
        // do not cache it as a real empty folder
        if (loaded.isNotEmpty() && loaded.size <= maxCachedItems) {
            storeSnapshot(key, loaded, current.generation)
        }
        return loaded
    }

    fun invalidate(path: String) {
        removeSnapshots(listOf(normalizeDirectoryListingPath(path)))
    }

    fun invalidateMany(paths: Iterable<String>) {
        removeSnapshots(paths.map(::normalizeDirectoryListingPath))
    }

    /** invalidates the directory itself and snapshots cached below it */
    fun invalidateSubtree(path: String) {
        val root = normalizeDirectoryListingPath(path)
        if (root.isEmpty()) return
        val current = store.load()
        val affected = current.snapshots.keys
            .filter { candidate -> isSameOrBelow(candidate, root) }
        removeSnapshots(affected)
    }

    private fun updateStore(transform: (CacheData) -> CacheData) {
        while (true) {
            val current = store.load()
            val next = transform(current)
            if (next === current || store.compareAndSet(current, next)) return
        }
    }

    private fun touchSnapshot(key: String, items: List<FileSystemItem>) {
        updateStore { current ->
            val next = LinkedHashMap(current.snapshots)
            next.remove(key)
            next[key] = items
            current.copy(snapshots = next)
        }
    }

    private fun storeSnapshot(
        key: String,
        items: List<FileSystemItem>,
        loadedGeneration: Long
    ) {
        updateStore { current ->
            if (current.generation != loadedGeneration || current.snapshots.containsKey(key)) {
                return@updateStore current
            }
            val next = LinkedHashMap(current.snapshots)
            next[key] = items
            var nextItemCount = current.cachedItemCount + items.size
            while (next.isNotEmpty() && (next.size > capacity || nextItemCount > maxCachedItems)) {
                val oldest = next.keys.first()
                val removed = next.remove(oldest) ?: break
                nextItemCount -= removed.size
            }
            current.copy(snapshots = next, cachedItemCount = nextItemCount)
        }
    }

    private fun removeSnapshots(paths: Iterable<String>) {
        updateStore { current ->
            val next = LinkedHashMap(current.snapshots)
            var nextItemCount = current.cachedItemCount
            var changed = false
            for (path in paths) {
                val removed = next.remove(path)
                if (removed != null) {
                    nextItemCount -= removed.size
                    changed = true
                }
            }
            if (!changed) {
                current
            } else {
                current.copy(
                    snapshots = next,
                    cachedItemCount = nextItemCount,
                    generation = current.generation + 1L
                )
            }
        }
    }

    private fun isSameOrBelow(candidate: String, root: String): Boolean {
        if (candidate == root) return true
        val prefix = if (root.endsWith('/')) root else "$root/"
        return candidate.startsWith(prefix)
    }

    private data class CacheData(
        val snapshots: Map<String, List<FileSystemItem>>,
        val cachedItemCount: Int,
        val generation: Long
    )
}

/** normalizes separators and trailing slashes while preserving filesystem root paths */
fun normalizeDirectoryListingPath(path: String): String {
    if (path.isEmpty()) return path
    val normalized = path.replace('\\', '/')
    val isRoot = normalized == "/" ||
        (normalized.length == 3 && normalized[1] == ':' && normalized[2] == '/')
    return if (isRoot) normalized else normalized.trimEnd('/')
}
