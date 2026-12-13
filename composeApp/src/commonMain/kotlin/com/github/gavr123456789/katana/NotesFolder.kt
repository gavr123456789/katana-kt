package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val NOTES_COLORS_FILE_NAME = ".katana-notes-colors.json"

val noteColorKeys = listOf(
    "default",
    "red",
    "orange",
    "yellow",
    "green",
    "teal",
    "blue",
    "purple",
    "brown",
    "gray"
)

@Serializable
data class NotesColorSettings(
    val version: Int = 1,
    val updatedAt: Long = 0L,
    val colors: Map<String, String> = emptyMap(),
    val order: List<String> = emptyList()
)

val notesColorSettingsJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
}

data class NoteLine(
    val text: String,
    val isTask: Boolean = false,
    val checked: Boolean = false,
    val sourceIndex: Int = 0
)

fun normalizeNoteColorKey(value: String?): String =
    value?.lowercase()?.takeIf { it in noteColorKeys } ?: "default"

fun normalizeNotesFolderPath(folder: String): String =
    folder.replace('\\', '/').trimEnd('/')

fun notesColorsFilePath(folder: String): String {
    val root = normalizeNotesFolderPath(folder)
    if (root.isEmpty()) return NOTES_COLORS_FILE_NAME
    return "$root/$NOTES_COLORS_FILE_NAME"
}

fun isNotesFolder(files: List<FileSystemItem>): Boolean {
    val visible = files.filter { !it.name.startsWith(".") }
    if (visible.isEmpty()) return false
    return visible.all { !it.isDirectory && FileTypeRegistry.isMarkdown(it.path) }
}

fun encodeNotesColorSettings(settings: NotesColorSettings): String =
    notesColorSettingsJson.encodeToString(settings)

fun decodeNotesColorSettings(content: String): NotesColorSettings? {
    val decoded = runCatching {
        notesColorSettingsJson.decodeFromString<NotesColorSettings>(content)
    }.getOrNull() ?: return null
    if (decoded.version != 1) return null
    val colors = decoded.colors
        .filterKeys { it.isNotBlank() }
        .mapValues { normalizeNoteColorKey(it.value) }
    return decoded.copy(
        colors = colors,
        order = decoded.order.distinct().filter { it.isNotBlank() }
    )
}

fun buildNotesColorSettings(
    colors: Map<String, String>,
    updatedAt: Long,
    order: List<String> = emptyList()
): NotesColorSettings = NotesColorSettings(
    version = 1,
    updatedAt = updatedAt,
    colors = colors
        .filterKeys { it.isNotBlank() }
        .mapValues { normalizeNoteColorKey(it.value) },
    order = order.distinct().filter { it.isNotBlank() }
)

private val noteTaskPattern = Regex("""^\s*[-*]\s+\[([ xX])]\s*(.*)$""")

fun parseNoteLines(source: String): List<NoteLine> =
    source.split("\n").mapIndexedNotNull { index, rawLine ->
        val line = rawLine.trimEnd('\r')
        val match = noteTaskPattern.find(line)
        if (match != null) {
            NoteLine(
                text = match.groupValues[2],
                isTask = true,
                checked = match.groupValues[1] != " ",
                sourceIndex = index
            )
        } else {
            line.trim().takeIf { it.isNotEmpty() }?.let { NoteLine(it, sourceIndex = index) }
        }
    }

fun noteTitle(source: String, fileName: String): String {
    val heading = source.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
    if (heading != null && heading.startsWith("# ")) {
        return heading.removePrefix("# ").trim().ifEmpty { fileName }
    }
    return fileName.substringBeforeLast(".md", fileName).ifEmpty { fileName }
}
