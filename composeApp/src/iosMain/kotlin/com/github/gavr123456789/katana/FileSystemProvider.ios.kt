@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume
import com.github.gavr123456789.katana.utils.getFileName
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSURL
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.posix.fclose
import platform.posix.ferror
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fwrite
import platform.posix.rename
import platform.posix.stat
import platform.posix.unlink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class IOSFileSystemItem(
    override val name: String,
    override val path: String,
    override val isDirectory: Boolean,
    override val size: Long,
    override val lastModified: Long
) : FileSystemItem

private data class IOSDirectoryEntryFingerprint(
    val name: String,
    val inode: Long,
    val size: Long,
    val modifiedSeconds: Long,
    val modifiedNanoseconds: Long,
    val mode: Long
)

/** Holds the security-scoped folder granted by the Files picker for this app session. */
internal object IOSFolderAccess {
    private const val BOOKMARK_KEY = "katana.selected-folder-bookmark"
    private var folderUrl: NSURL? = null
    private var folderPath: String? = null

    fun grant(url: NSURL) {
        if (folderPath != url.path) {
            folderUrl?.stopAccessingSecurityScopedResource()
        }
        url.startAccessingSecurityScopedResource()
        folderUrl = url
        folderPath = url.path
        val bookmark = url.bookmarkDataWithOptions(
            options = 0uL,
            includingResourceValuesForKeys = null,
            relativeToURL = null,
            error = null
        )
        if (bookmark != null) {
            NSUserDefaults.standardUserDefaults.setObject(bookmark, forKey = BOOKMARK_KEY)
        }
    }

    fun canAccess(path: String): Boolean {
        restoreBookmarkIfNeeded()
        val candidate = path.trimEnd('/')
        val appDocuments = (NSHomeDirectory() + "/Documents").trimEnd('/')
        val selectedRoot = folderPath?.trimEnd('/')
        return candidate == appDocuments || candidate.startsWith("$appDocuments/") ||
            (selectedRoot != null && (candidate == selectedRoot || candidate.startsWith("$selectedRoot/")))
    }

    fun selectedFolderPath(): String? {
        restoreBookmarkIfNeeded()
        return folderPath
    }

    private fun restoreBookmarkIfNeeded() {
        if (folderUrl != null) return
        val bookmark = NSUserDefaults.standardUserDefaults.dataForKey(BOOKMARK_KEY) ?: return
        val resolved = NSURL.URLByResolvingBookmarkData(
            bookmarkData = bookmark,
            options = 0uL,
            relativeToURL = null,
            bookmarkDataIsStale = null,
            error = null
        ) ?: return
        if (resolved.startAccessingSecurityScopedResource()) {
            folderUrl = resolved
            folderPath = resolved.path
        }
    }
}

actual class FileSystemProvider {
    private val fileManager = NSFileManager.defaultManager

    actual fun getUserHome(): String = NSHomeDirectory() + "/Documents"

    actual fun displayName(path: String): String = getFileName(path)

    actual fun displayPath(path: String): String = path

    actual fun isDirectoryEmpty(path: String): Boolean? {
        if (!IOSFolderAccess.canAccess(path)) return null
        val names = fileManager.contentsOfDirectoryAtPath(path, error = null) as? List<*> ?: return null
        if (names.any { it !is String }) return null
        return names.none { !(it as String).startsWith('.') }
    }

    actual fun listFiles(path: String): List<FileSystemItem> {
        if (!IOSFolderAccess.canAccess(path)) return emptyList()
        val names = fileManager.contentsOfDirectoryAtPath(path, error = null) as? List<*> ?: return emptyList()
        return names.mapNotNull { rawName ->
            val name = rawName as? String ?: return@mapNotNull null
            if (name.startsWith('.')) return@mapNotNull null
            val itemPath = "${path.trimEnd('/')}/$name"
            val attributes = fileManager.attributesOfItemAtPath(itemPath, error = null)
            val isDirectory = attributes?.get("NSFileType") as? String == "NSFileTypeDirectory"
            val size = (attributes?.get("NSFileSize") as? NSNumber)?.longLongValue ?: 0L
            val modified = memScoped {
                val fileStat = alloc<stat>()
                if (stat(itemPath, fileStat.ptr) == 0) fileStat.st_mtimespec.tv_sec.toLong() * 1000L else 0L
            }
            IOSFileSystemItem(name, itemPath, isDirectory, if (isDirectory) 0L else size, modified)
        }.sortedWith(compareBy<IOSFileSystemItem>({ !it.isDirectory }, { it.name.lowercase() }))
    }

    actual fun deleteFile(path: String): Boolean =
        IOSFolderAccess.canAccess(path) && fileManager.removeItemAtPath(path, error = null)

    actual fun renameFile(oldPath: String, newPath: String): Boolean =
        IOSFolderAccess.canAccess(oldPath) && IOSFolderAccess.canAccess(newPath) &&
            fileManager.moveItemAtPath(oldPath, toPath = newPath, error = null)

    actual fun copyFile(sourcePath: String, targetPath: String): Boolean =
        IOSFolderAccess.canAccess(sourcePath) && IOSFolderAccess.canAccess(targetPath) &&
            fileManager.copyItemAtPath(sourcePath, toPath = targetPath, error = null)

    actual fun readText(path: String): String {
        return runCatching { readBytes(path).decodeToString() }.getOrDefault("")
    }

    actual fun readBytes(path: String): ByteArray {
        if (!IOSFolderAccess.canAccess(path)) error("The selected file is outside app-accessible storage.")
        val data = fileManager.contentsAtPath(path) ?: error("The selected file is unavailable.")
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) {
            bytes.usePinned { pinned ->
                platform.posix.memcpy(pinned.addressOf(0), data.bytes, data.length.convert())
            }
        }
        return bytes
    }

    actual fun contentIdentity(path: String): String {
        if (!IOSFolderAccess.canAccess(path)) error("The selected file is unavailable.")
        val file = fopen(path, "rb") ?: error("The selected file is unavailable.")
        val digest = ContentSha256()
        try {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = buffer.usePinned { pinned ->
                    fread(pinned.addressOf(0), 1uL, buffer.size.convert(), file)
                }
                if (count == 0uL) {
                    if (ferror(file) != 0) error("The selected file could not be read.")
                    break
                }
                digest.update(buffer, length = count.toInt())
            }
        } finally {
            fclose(file)
        }
        return contentIdentityFromDigest(digest.digest())
    }

    actual fun writeText(path: String, text: String): Boolean {
        if (!IOSFolderAccess.canAccess(path)) return false
        val bytes = text.encodeToByteArray()
        val temporaryPath = "$path.katana-write-${kotlin.random.Random.nextLong().toULong()}"
        val file = fopen(temporaryPath, "wb") ?: return false
        val written = try {
            if (bytes.isEmpty()) {
                0uL
            } else {
                bytes.usePinned { pinned ->
                    fwrite(pinned.addressOf(0), 1uL, bytes.size.convert(), file)
                }
            }
        } finally {
            fclose(file)
        }
        if (written != bytes.size.toULong() || rename(temporaryPath, path) != 0) {
            unlink(temporaryPath)
            return false
        }
        return true
    }

    actual fun ensureDirectoryExists(path: String): Boolean {
        if (!IOSFolderAccess.canAccess(path)) return false
        if (isDirectory(path)) return true
        return fileManager.createDirectoryAtPath(
            path,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
    }

    actual fun watchDirectories(paths: Set<String>, onChanged: (String) -> Unit): () -> Unit {
        val watchedPaths = paths.filterTo(linkedSetOf(), IOSFolderAccess::canAccess)
        if (watchedPaths.isEmpty()) return {}

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val watcher = scope.launch {
            val previousSnapshots = watchedPaths.associateWith(::directoryWatchFingerprint).toMutableMap()
            while (isActive) {
                delay(DIRECTORY_WATCH_INTERVAL_MS)
                watchedPaths.forEach { path ->
                    val nextSnapshot = directoryWatchFingerprint(path)
                    if (previousSnapshots[path] != nextSnapshot) {
                        previousSnapshots[path] = nextSnapshot
                        onChanged(path)
                    }
                }
            }
        }
        return {
            watcher.cancel()
            scope.cancel()
        }
    }

    private fun directoryWatchFingerprint(path: String): List<IOSDirectoryEntryFingerprint>? {
        if (!IOSFolderAccess.canAccess(path)) return null
        val names = fileManager.contentsOfDirectoryAtPath(path, error = null) as? List<*> ?: return null
        val entries = buildList {
            fingerprintEntry(".", path)?.let(::add)
            names.forEach { rawName ->
                val name = rawName as? String ?: return@forEach
                val childPath = "${path.trimEnd('/')}/$name"
                fingerprintEntry(name, childPath)?.let(::add)
            }
        }
        return entries.sortedBy { it.name }
    }

    private fun fingerprintEntry(name: String, path: String): IOSDirectoryEntryFingerprint? = memScoped {
        val fileStat = alloc<stat>()
        if (stat(path, fileStat.ptr) != 0) return@memScoped null
        IOSDirectoryEntryFingerprint(
            name = name,
            inode = fileStat.st_ino.toLong(),
            size = fileStat.st_size.toLong(),
            modifiedSeconds = fileStat.st_mtimespec.tv_sec.toLong(),
            modifiedNanoseconds = fileStat.st_mtimespec.tv_nsec.toLong(),
            mode = fileStat.st_mode.toLong()
        )
    }

    actual fun isDirectory(path: String): Boolean {
        if (!IOSFolderAccess.canAccess(path)) return false
        val attributes = fileManager.attributesOfItemAtPath(path, error = null) ?: return false
        return attributes["NSFileType"] as? String == "NSFileTypeDirectory"
    }

    actual fun mountedVolumes(): List<MountedVolume> = IOSFolderAccess.selectedFolderPath()
        ?.takeIf(::isDirectory)
        ?.let { path -> listOf(MountedVolume(displayName(path), path)) }
        .orEmpty()
}

private const val DIRECTORY_WATCH_INTERVAL_MS = 1_000L
