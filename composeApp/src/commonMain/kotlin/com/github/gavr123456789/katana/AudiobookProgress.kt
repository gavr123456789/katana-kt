package com.github.gavr123456789.katana

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.utils.isAudioFile

// bookmarks hidden inside a folder
// keeps position in sync when the folder moves
const val AUDIOBOOK_PROGRESS_FILE_NAME = ".katana-audiobook-progress.json"

@Serializable
data class AudiobookProgress(
    val version: Int = 1,
    val updatedAt: Long = 0L,
    val positions: Map<String, Long> = emptyMap()
)

val audiobookProgressJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
}

fun normalizeBookFolderPath(folder: String): String =
    folder.replace('\\', '/').trimEnd('/')

fun audiobookProgressFilePath(folder: String): String {
    val root = normalizeBookFolderPath(folder)
    if (root.isEmpty()) return AUDIOBOOK_PROGRESS_FILE_NAME
    return "$root/$AUDIOBOOK_PROGRESS_FILE_NAME"
}

fun isAudiobookFolder(files: List<FileSystemItem>): Boolean {
    val visible = files.filter { !it.isDirectory && !it.name.startsWith(".") }
    if (visible.isEmpty()) return false
    return visible.all { isAudioFile(it) }
}

fun encodeAudiobookProgress(progress: AudiobookProgress): String =
    audiobookProgressJson.encodeToString(progress)

fun decodeAudiobookProgress(content: String): AudiobookProgress? {
    val decoded = runCatching {
        audiobookProgressJson.decodeFromString<AudiobookProgress>(content)
    }.getOrNull() ?: return null
    if (decoded.version != 1) return null
    return decoded.copy(positions = decoded.positions.filterValues { it > 0L })
}

fun buildAudiobookProgress(
    positions: Map<String, Long>,
    updatedAt: Long
): AudiobookProgress =
    AudiobookProgress(
        version = 1,
        updatedAt = updatedAt,
        positions = positions.filterValues { it > 0L }
    )
