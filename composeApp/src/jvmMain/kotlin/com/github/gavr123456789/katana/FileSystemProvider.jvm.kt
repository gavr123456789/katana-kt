package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume
import com.github.gavr123456789.katana.utils.getFileName
import io.methvin.watcher.DirectoryChangeEvent
import io.methvin.watcher.DirectoryWatcher
import io.methvin.watcher.visitor.FileTreeVisitor
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchKey
import java.util.UUID
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.filechooser.FileSystemView

data class JvmFileSystemItem(
    override val name: String,
    override val path: String,
    override val isDirectory: Boolean,
    override val size: Long,
    override val lastModified: Long
) : FileSystemItem

actual class FileSystemProvider {
    actual fun getUserHome(): String {
        return System.getProperty("user.home")
    }

    actual fun displayName(path: String): String = getFileName(path)

    actual fun displayPath(path: String): String = path

    actual fun isDirectoryEmpty(path: String): Boolean? = runCatching {
        Files.newDirectoryStream(Path.of(path)).use { entries ->
            entries.none { !it.toFile().isHidden }
        }
    }.getOrNull()
    
    actual fun listFiles(path: String): List<FileSystemItem> {
        val entries = try {
            File(path).listFiles()
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        // A single unreadable entry should not hide every other file in a mounted volume.
        return entries.mapNotNull { file ->
            try {
                if (file.isHidden) {
                    null
                } else {
                    val isDirectory = file.isDirectory
                    JvmFileSystemItem(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = isDirectory,
                        size = if (isDirectory) 0L else file.length(),
                        lastModified = file.lastModified()
                    )
                }
            } catch (_: Exception) {
                null
            }
        }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }
    
    actual fun deleteFile(path: String): Boolean {
        val service = FileOperationService()
        val plan = service.plan(FileOperation.DELETE, listOf(path))
        return service.execute(plan).successful == 1
    }
    
    actual fun renameFile(oldPath: String, newPath: String): Boolean {
        return FileOperationService().rename(mapOf(oldPath to newPath)).successful == 1
    }

    actual fun copyFile(sourcePath: String, targetPath: String): Boolean {
        val target = File(targetPath).toPath().toAbsolutePath().normalize()
        val targetParent = target.parent ?: return false
        val service = FileOperationService()
        val plan = service.plan(
            FileOperation.COPY,
            listOf(sourcePath),
            targetParent.toString(),
            ConflictPolicy.ASK
        )
        if (plan.steps.singleOrNull()?.destination != target.toString()) return false
        return service.execute(plan).successful == 1
    }

    actual fun readText(path: String): String {
        return try {
            File(path).readText()
        } catch (_: Exception) {
            ""
        }
    }

    actual fun readBytes(path: String): ByteArray = File(path).readBytes()

    actual fun contentIdentity(path: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        File(path).inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return contentIdentityFromDigest(digest.digest())
    }

    actual fun writeText(path: String, text: String): Boolean {
        val target = File(path).toPath().toAbsolutePath().normalize()
        val parent = target.parent ?: return false
        var temporary: Path? = null
        return try {
            Files.createDirectories(parent)
            temporary = parent.resolve(".katana-write-${UUID.randomUUID()}")
            val backup = parent.resolve(".katana-write-backup-${UUID.randomUUID()}")
            Files.writeString(requireNotNull(temporary), text)
            var hasBackup = false
            try {
                if (Files.exists(target)) {
                    moveAtomically(target, backup)
                    hasBackup = true
                }
                moveAtomically(requireNotNull(temporary), target)
                if (hasBackup) Files.deleteIfExists(backup)
                true
            } catch (_: Exception) {
                runCatching { temporary?.let(Files::deleteIfExists) }
                if (hasBackup && Files.exists(backup)) {
                    Files.deleteIfExists(target)
                    moveAtomically(backup, target)
                }
                false
            }
        } catch (_: Exception) {
            runCatching { temporary?.let(Files::deleteIfExists) }
            false
        }
    }

    actual fun ensureDirectoryExists(path: String): Boolean {
        return try {
            val file = File(path)
            if (file.exists()) {
                file.isDirectory
            } else {
                file.mkdirs()
            }
        } catch (_: Exception) {
            false
        }
    }

    actual fun isDirectory(path: String): Boolean {
        return try {
            File(path).isDirectory
        } catch (_: Exception) {
            false
        }
    }

    actual fun mountedVolumes(): List<MountedVolume> = runCatching {
        val volumes = when {
            isWindows() -> windowsVolumes()
            isMacOS() -> macOSVolumes()
            else -> linuxVolumes()
        }
        val home = runCatching {
            File(getUserHome()).takeIf { it.isDirectory }?.let {
                MountedVolume(name = "Home", path = it.absolutePath)
            }
        }.getOrNull()
        listOfNotNull(home) + volumes.filterNot { volume ->
            home?.path?.equals(volume.path, ignoreCase = isWindows()) == true
        }
    }.getOrDefault(emptyList())

    actual fun watchDirectories(paths: Set<String>, onChanged: (String) -> Unit): () -> Unit {
        val directories = paths.mapNotNull { rawPath ->
            runCatching { Path.of(rawPath).toAbsolutePath().normalize() }
                .getOrNull()
                ?.takeIf { Files.isDirectory(it) }
        }.distinct()
        if (directories.isEmpty()) return {}
        if (!isMacOS()) return watchWithJdkWatchService(directories, onChanged)

        val openDirectoryPaths = directories
            .mapTo(linkedSetOf()) { normalizeDirectoryListingPath(it.toString()) }
        val watchRoots = directories.filter { directory ->
            directories.none { parent -> parent != directory && directory.startsWith(parent) }
        }
        val watcher = try {
            DirectoryWatcher.builder()
                .paths(watchRoots)
                .fileHashing(false)
                .fileTreeVisitor(OpenDirectoryTreeVisitor)
                .listener { event ->
                    if (event.eventType() == DirectoryChangeEvent.EventType.OVERFLOW) {
                        openDirectoryPaths.forEach(onChanged)
                    } else {
                        event.path()?.toAbsolutePath()?.normalize()?.let { changedPath ->
                            val changed = normalizeDirectoryListingPath(changedPath.toString())
                            val parent = changedPath.parent
                                ?.let { normalizeDirectoryListingPath(it.toString()) }
                            when {
                                parent != null && parent in openDirectoryPaths -> onChanged(parent)
                                changed in openDirectoryPaths -> onChanged(changed)
                            }
                        }
                    }
                }
                .build()
        } catch (_: Exception) {
            return watchWithJdkWatchService(directories, onChanged)
        } catch (_: LinkageError) {
            return watchWithJdkWatchService(directories, onChanged)
        }

        val watchTask = try {
            watcher.watchAsync()
        } catch (_: Exception) {
            runCatching { watcher.close() }
            return watchWithJdkWatchService(directories, onChanged)
        } catch (_: LinkageError) {
            runCatching { watcher.close() }
            return watchWithJdkWatchService(directories, onChanged)
        }
        if (watchTask.isCompletedExceptionally) {
            runCatching { watcher.close() }
            return watchWithJdkWatchService(directories, onChanged)
        }

        return { runCatching { watcher.close() } }
    }

    private fun moveAtomically(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
    }

    private fun windowsVolumes(): List<MountedVolume> =
        File.listRoots().orEmpty()
            .filter { it.isDirectory && it.canRead() }
            .map { root ->
                val displayName = runCatching {
                    FileSystemView.getFileSystemView().getSystemDisplayName(root)
                }.getOrNull().orEmpty().ifBlank { root.path }
                MountedVolume(displayName, root.absolutePath)
            }
            .sortedBy { it.name.lowercase() }

    private fun linuxVolumes(): List<MountedVolume> {
        return runCatching { File("/proc/self/mounts").readLines() }
            .getOrDefault(emptyList())
            .mapNotNull { line ->
                val mountPoint = line.split(Regex("\\s+")).getOrNull(1)
                    ?.let(::decodeMountField)
                    ?: return@mapNotNull null
                val isUserVolume = mountPoint.startsWith("/media/") ||
                    mountPoint.startsWith("/run/media/") ||
                    mountPoint == "/mnt" || mountPoint.startsWith("/mnt/")
                if (isUserVolume) File(mountPoint) else null
            }
            .filter { it.isDirectory && it.canRead() && !it.name.startsWith('.') }
            .distinctBy { it.absolutePath }
            .map { volume -> MountedVolume(volume.name, volume.absolutePath) }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.path }))
    }

    private fun macOSVolumes(): List<MountedVolume> =
        File("/Volumes").listFiles().orEmpty()
            .filter { !it.name.startsWith('.') }
            .map { volume -> MountedVolume(volume.name, volume.absolutePath) }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.path }))

    private fun decodeMountField(field: String): String =
        Regex("\\\\([0-7]{3})").replace(field) { match ->
            match.groupValues[1].toInt(8).toChar().toString()
        }

    private fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    private fun isMacOS(): Boolean = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)
}

private fun watchWithJdkWatchService(
    paths: List<Path>,
    onChanged: (String) -> Unit
): () -> Unit {
    val watchService = runCatching { FileSystems.getDefault().newWatchService() }.getOrNull() ?: return {}
    val directories = mutableMapOf<WatchKey, String>()
    paths.forEach { directory ->
        runCatching {
            val key = directory.register(watchService, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY)
            directories[key] = normalizeDirectoryListingPath(directory.toString())
        }
    }
    if (directories.isEmpty()) {
        runCatching { watchService.close() }
        return {}
    }

    val stopped = AtomicBoolean(false)
    val thread = Thread({
        try {
            while (!stopped.get()) {
                val key = watchService.take()
                val directory = directories[key]
                val changed = key.pollEvents().any { event ->
                    event.kind() == OVERFLOW ||
                        event.kind() == ENTRY_CREATE ||
                        event.kind() == ENTRY_DELETE ||
                        event.kind() == ENTRY_MODIFY
                }
                if (changed && directory != null) runCatching { onChanged(directory) }
                if (!key.reset()) directories.remove(key)
                if (directories.isEmpty()) break
            }
        } catch (_: ClosedWatchServiceException) {
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }, "Katana-directory-watch")
    thread.isDaemon = true
    thread.start()

    return {
        if (stopped.compareAndSet(false, true)) {
            runCatching { watchService.close() }
            thread.interrupt()
        }
    }
}

private object OpenDirectoryTreeVisitor : FileTreeVisitor {
    override fun recursiveVisitFiles(
        file: Path,
        onDirectory: FileTreeVisitor.Callback,
        onFile: FileTreeVisitor.Callback
    ) {
        if (Files.isDirectory(file)) {
            onDirectory.call(file)
        } else if (Files.exists(file)) {
            onFile.call(file)
        }
    }
}
