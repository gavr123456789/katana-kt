package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume

expect class FileSystemProvider() {
    fun getUserHome(): String
    fun displayName(path: String): String
    fun displayPath(path: String): String
    fun listFiles(path: String): List<FileSystemItem>
    fun isDirectoryEmpty(path: String): Boolean?
    fun deleteFile(path: String): Boolean
    fun renameFile(oldPath: String, newPath: String): Boolean
    fun copyFile(sourcePath: String, targetPath: String): Boolean
    fun readText(path: String): String
    fun readBytes(path: String): ByteArray
    fun contentIdentity(path: String): String
    fun writeText(path: String, text: String): Boolean
    fun ensureDirectoryExists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    /** Returns user-accessible mounted roots, or previously granted storage roots on mobile. */
    fun mountedVolumes(): List<MountedVolume>
    /** Watches external changes in directories when supported; call the result to stop watching. */
    fun watchDirectories(paths: Set<String>, onChanged: (String) -> Unit): () -> Unit
}

fun FileSystemProvider.displayNameWithHomeAlias(path: String): String =
    if (normalizeDisplayPath(path) == normalizeDisplayPath(getUserHome())) "Home" else displayName(path)

fun FileSystemProvider.displayPathWithHomeAlias(path: String): String {
    val normalizedPath = normalizeDisplayPath(path)
    val normalizedHome = normalizeDisplayPath(getUserHome())
    if (normalizedPath == normalizedHome) return "Home"
    val homePrefix = if (normalizedHome.endsWith('/')) normalizedHome else "$normalizedHome/"
    if (normalizedPath.startsWith(homePrefix)) {
        return "Home/${normalizedPath.removePrefix(homePrefix)}"
    }
    return displayPath(path)
}

private fun normalizeDisplayPath(path: String): String {
    val normalized = path.replace('\\', '/')
    return if (normalized == "/" ||
        (normalized.length == 3 && normalized[1] == ':' && normalized[2] == '/')
    ) {
        normalized
    } else {
        normalized.trimEnd('/')
    }
}
