package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume
import com.github.gavr123456789.katana.utils.getFileName
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

private data class AndroidFileSystemItem(
    override val name: String,
    override val path: String,
    override val isDirectory: Boolean,
    override val size: Long,
    override val lastModified: Long
) : FileSystemItem

actual class FileSystemProvider {
    actual fun getUserHome(): String = AndroidSafFiles.appFilesDirectory()

    actual fun displayName(path: String): String =
        if (AndroidSafFiles.isSafPath(path)) AndroidSafFiles.displayName(path) else getFileName(path)

    actual fun displayPath(path: String): String = AndroidSafFiles.displayPath(path)

    actual fun isDirectoryEmpty(path: String): Boolean? {
        if (AndroidSafFiles.isSafPath(path)) return AndroidSafFiles.isDirectoryEmpty(path)
        if (!AndroidSafFiles.isPrivatePath(path)) return null
        return runCatching { File(path).listFiles()?.none { !it.isHidden } }.getOrNull()
    }

    actual fun listFiles(path: String): List<FileSystemItem> {
        if (AndroidSafFiles.isSafPath(path)) {
            return AndroidSafFiles.listChildren(path)
                .filter { !it.name.startsWith('.') }
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                .map { item ->
                    AndroidFileSystemItem(
                        name = item.name,
                        path = AndroidSafFiles.childPath(path, item.name),
                        isDirectory = item.isDirectory,
                        size = if (item.isDirectory) 0L else item.size,
                        lastModified = item.lastModified
                    )
                }
        }

        if (!AndroidSafFiles.isPrivatePath(path)) return emptyList()
        val directory = File(path)
        return runCatching {
            directory.listFiles()
                ?.filter { !it.isHidden }
                ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                ?.map { file -> fileSystemItem(file) }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    actual fun deleteFile(path: String): Boolean {
        if (AndroidSafFiles.isSafRoot(path)) return false
        if (!AndroidSafFiles.isSafPath(path) && runCatching {
                File(path).canonicalPath == File(getUserHome()).canonicalPath
            }.getOrDefault(false)
        ) return false
        return if (AndroidSafFiles.isSafPath(path)) {
            AndroidSafFiles.deleteDocument(path)
        } else {
            if (!AndroidSafFiles.isPrivatePath(path)) false
            else runCatching { File(path).deleteRecursively() }.getOrDefault(false)
        }
    }

    actual fun renameFile(oldPath: String, newPath: String): Boolean {
        if (AndroidSafFiles.isSafPath(oldPath) || AndroidSafFiles.isSafPath(newPath)) {
            if (!AndroidSafFiles.isSafPath(oldPath) || !AndroidSafFiles.isSafPath(newPath)) return false
            val oldParent = oldPath.substringBeforeLast('/', "")
            val newParent = newPath.substringBeforeLast('/', "")
            if (oldParent != newParent) return false
            if (oldPath != newPath && AndroidSafFiles.documentUri(newPath) != null) return false
            return AndroidSafFiles.renameDocument(oldPath, newPath.substringAfterLast('/')) != null
        }
        if (!AndroidSafFiles.isPrivatePath(oldPath) || !AndroidSafFiles.isPrivatePath(newPath)) return false
        if (oldPath != newPath && File(newPath).exists()) return false
        return runCatching { File(oldPath).renameTo(File(newPath)) }.getOrDefault(false)
    }

    actual fun copyFile(sourcePath: String, targetPath: String): Boolean {
        val sourceIsSaf = AndroidSafFiles.isSafPath(sourcePath)
        val targetIsSaf = AndroidSafFiles.isSafPath(targetPath)
        if (sourceIsSaf && AndroidSafFiles.isSafRoot(sourcePath)) return false
        if ((!sourceIsSaf && !AndroidSafFiles.isPrivatePath(sourcePath)) ||
            (!targetIsSaf && !AndroidSafFiles.isPrivatePath(targetPath))
        ) return false
        val sourceIsDirectory = if (sourceIsSaf) AndroidSafFiles.isDirectory(sourcePath) else File(sourcePath).isDirectory
        if (sourceIsSaf && sourceIsDirectory || sourceIsDirectory && targetIsSaf) return false
        if (sourceIsSaf || targetIsSaf) {
            if (if (targetIsSaf) AndroidSafFiles.documentUri(targetPath) != null else File(targetPath).exists()) return false
            val parentPath = targetPath.substringBeforeLast('/', "")
            val name = targetPath.substringAfterLast('/')
            val createdSafDocument = if (targetIsSaf) {
                AndroidSafFiles.createDocument(parentPath, name, "application/octet-stream")
            } else null
            if (targetIsSaf && createdSafDocument == null) return false
            val target = createdSafDocument?.let(AndroidSafFiles::openOutput)
                ?: if (!targetIsSaf) runCatching { FileOutputStream(File(targetPath)) }.getOrNull() else null
            if (target == null) {
                if (targetIsSaf) AndroidSafFiles.deleteDocument(targetPath)
                return false
            }
            val input = if (sourceIsSaf) AndroidSafFiles.openInput(sourcePath) else runCatching { FileInputStream(File(sourcePath)) }.getOrNull()
            if (input == null) {
                target.close()
                if (targetIsSaf) AndroidSafFiles.deleteDocument(targetPath) else File(targetPath).delete()
                return false
            }
            return runCatching {
                input.use { source -> target.use { destination -> source.copyTo(destination) } }
                true
            }.getOrElse {
                if (targetIsSaf) AndroidSafFiles.deleteDocument(targetPath) else File(targetPath).delete()
                false
            }
        }
        return runCatching {
            val source = File(sourcePath)
            val target = File(targetPath)
            if (source.isDirectory) {
                source.copyRecursively(target, overwrite = false)
            } else {
                target.parentFile?.mkdirs()
                source.copyTo(target, overwrite = false)
                true
            }
        }.getOrDefault(false)
    }

    actual fun readText(path: String): String = runCatching {
        if (AndroidSafFiles.isSafPath(path)) {
            AndroidSafFiles.openInput(path)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        } else {
            if (!AndroidSafFiles.isPrivatePath(path)) return ""
            File(path).readText()
        }
    }.getOrDefault("")

    actual fun readBytes(path: String): ByteArray {
        if (AndroidSafFiles.isSafPath(path)) {
            return AndroidSafFiles.openInput(path)?.use { it.readBytes() }
                ?: error("The selected document is unavailable.")
        }
        if (!AndroidSafFiles.isPrivatePath(path)) {
            error("The selected file is outside app-accessible storage.")
        }
        return File(path).readBytes()
    }

    actual fun contentIdentity(path: String): String {
        val input = when {
            AndroidSafFiles.isSafPath(path) -> AndroidSafFiles.openInput(path)
                ?: error("The selected file is unavailable.")
            AndroidSafFiles.isPrivatePath(path) -> File(path).inputStream()
            else -> error("The selected file is outside app-accessible storage.")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        input.buffered().use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return contentIdentityFromDigest(digest.digest())
    }

    actual fun writeText(path: String, text: String): Boolean =
        if (AndroidSafFiles.isSafPath(path)) AndroidSafFiles.writeTextAtomically(path, text)
        else if (AndroidSafFiles.isPrivatePath(path)) writePrivateTextAtomically(File(path), text) else false

    actual fun ensureDirectoryExists(path: String): Boolean {
        if (AndroidSafFiles.isSafPath(path)) {
            if (isDirectory(path)) return true
            if (AndroidSafFiles.documentUri(path) != null) return false
            val parent = path.substringBeforeLast('/', "")
            val name = path.substringAfterLast('/')
            return AndroidSafFiles.createDocument(parent, name, "vnd.android.document/directory") != null
        }
        if (!AndroidSafFiles.isPrivatePath(path)) return false
        return runCatching {
            val directory = File(path)
            directory.isDirectory || directory.mkdirs()
        }.getOrDefault(false)
    }

    actual fun isDirectory(path: String): Boolean =
        if (AndroidSafFiles.isSafPath(path)) AndroidSafFiles.isDirectory(path)
        else AndroidSafFiles.isPrivatePath(path) && runCatching { File(path).isDirectory }.getOrDefault(false)

    actual fun mountedVolumes(): List<MountedVolume> = AndroidSafFiles.grantedTreeRoots()
        .mapNotNull { path ->
            if (!AndroidSafFiles.isDirectory(path)) return@mapNotNull null
            MountedVolume(
                name = AndroidSafFiles.displayName(path),
                path = path,
                displayPath = AndroidSafFiles.displayPath(path)
            )
        }
        .sortedWith(compareBy({ it.name.lowercase() }, { it.path }))

    actual fun watchDirectories(paths: Set<String>, onChanged: (String) -> Unit): () -> Unit =
        AndroidSafFiles.watchDirectories(paths.filterTo(linkedSetOf(), AndroidSafFiles::isSafPath), onChanged)

    private fun writePrivateTextAtomically(target: File, text: String): Boolean {
        val parent = target.parentFile ?: return false
        return runCatching {
            if (!parent.exists() && !parent.mkdirs()) return false
            val temporary = File(parent, ".katana-write-${System.nanoTime()}.tmp")
            val backup = File(parent, ".katana-backup-${System.nanoTime()}.tmp")
            temporary.writeText(text)
            val hadTarget = target.exists()
            if (hadTarget && !target.renameTo(backup)) {
                temporary.delete()
                return false
            }
            if (!temporary.renameTo(target)) {
                if (hadTarget) backup.renameTo(target)
                temporary.delete()
                return false
            }
            if (hadTarget) backup.delete()
            true
        }.getOrDefault(false)
    }

    private fun fileSystemItem(file: File) = AndroidFileSystemItem(
        name = file.name,
        path = file.absolutePath,
        isDirectory = file.isDirectory,
        size = if (file.isDirectory) 0L else file.length(),
        lastModified = file.lastModified()
    )
}
