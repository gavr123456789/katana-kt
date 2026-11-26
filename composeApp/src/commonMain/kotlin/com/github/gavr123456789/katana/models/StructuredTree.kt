package com.github.gavr123456789.katana.models

import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.sortItems

private const val structuredPathPrefix = "katana-structured:"

/** one structured file plus an adapter specific pointer to the visible node */
data class StructuredTreeLocation(
    val format: String,
    val sourcePath: String,
    val pointer: String
)

/** one row of a structured tree rendered through the shared directory component */
data class StructuredTreeItem(
    override val name: String,
    override val path: String,
    override val isDirectory: Boolean,
    override val size: Long,
    override val valueLabel: String? = null,
    override val copyText: String? = null,
    val sourceRange: IntRange? = null
) : FileSystemItem {
    override val lastModified: Long get() = 0L
}

/** turns one text format into nested columns */
interface StructuredTreeAdapter {
    val format: String
    val fileExtensions: Set<String>
    val supportsRawText: Boolean get() = false

    fun children(location: StructuredTreeLocation, sourceText: String): List<StructuredTreeItem>

    fun legacyLocation(path: String): StructuredTreeLocation? = null

    fun fallbackTitle(location: StructuredTreeLocation): String? = null

    fun rawText(location: StructuredTreeLocation, sourceText: String): StructuredTreeSourceSnippet? = null
}

private fun encodeStructuredPathValue(value: String): String = value
    .encodeToByteArray()
    .joinToString("") { byte ->
        when (byte) {
            '#'.code.toByte() -> "%23"
            '%'.code.toByte() -> "%25"
            else -> {
                val unsigned = byte.toInt() and 0xff
                if (unsigned in 0x21..0x7e && unsigned != '#'.code && unsigned != '%'.code) {
                    unsigned.toChar().toString()
                } else {
                    unsigned.toString(16).padStart(2, '0').let { "%$it" }
                }
            }
        }
    }

private fun decodeStructuredPathValue(value: String): String {
    val bytes = mutableListOf<Byte>()
    var index = 0
    while (index < value.length) {
        if (value[index] == '%' && index + 2 < value.length) {
            bytes += value.substring(index + 1, index + 3).toInt(16).toByte()
            index += 3
        } else {
            bytes += value[index].code.toByte()
            index++
        }
    }
    return bytes.toByteArray().decodeToString()
}

object StructuredTreeFormats {
    private val adapters by lazy { DefaultStructuredTreeAdapters.all }

    fun byFormat(format: String): StructuredTreeAdapter? = adapters.firstOrNull { it.format == format }

    fun forFile(path: String): StructuredTreeAdapter? {
        val extension = path.substringAfterLast('/').substringAfterLast('.').lowercase()
        return adapters.firstOrNull { extension in it.fileExtensions }
    }
}

fun structuredTreePath(format: String, sourcePath: String, pointer: String): String =
    "$structuredPathPrefix$format:${encodeStructuredPathValue(sourcePath)}#${encodeStructuredPathValue(pointer)}"

fun structuredTreeLocation(path: String): StructuredTreeLocation? {
    if (!path.startsWith(structuredPathPrefix)) {
        return DefaultStructuredTreeAdapters.all.firstNotNullOfOrNull { it.legacyLocation(path) }
    }
    val encoded = path.removePrefix(structuredPathPrefix)
    val formatSeparator = encoded.indexOf(':')
    val sourceSeparator = encoded.indexOf('#')
    if (formatSeparator <= 0 || sourceSeparator < formatSeparator + 1) return null
    val format = encoded.substring(0, formatSeparator)
    if (format.isEmpty() || StructuredTreeFormats.byFormat(format) == null) return null
    return StructuredTreeLocation(
        format = format,
        sourcePath = decodeStructuredPathValue(encoded.substring(formatSeparator + 1, sourceSeparator)),
        pointer = decodeStructuredPathValue(encoded.substring(sourceSeparator + 1))
    )
}

fun isStructuredTreePath(path: String): Boolean = structuredTreeLocation(path) != null

fun isStructuredTreeFile(path: String): Boolean = StructuredTreeFormats.forFile(path) != null

fun structuredRootPath(format: String, sourcePath: String): String {
    if (StructuredTreeFormats.byFormat(format) == null) return ""
    return structuredTreePath(format, sourcePath, "")
}

fun structuredPreviewSourcePath(path: String): String? = structuredTreeLocation(path)?.sourcePath

fun structuredPreviewColumnForFile(path: String, fileName: String): ColumnType.StructuredPreview? {
    val adapter = StructuredTreeFormats.forFile(path) ?: return null
    return ColumnType.StructuredPreview(
        format = adapter.format,
        path = structuredRootPath(adapter.format, path),
        fileName = fileName
    )
}

fun structuredPreviewTitle(path: String, readText: (String) -> String): String {
    val location = structuredTreeLocation(path) ?: return path
    if (location.pointer.isEmpty()) {
        val name = getFileName(location.sourcePath)
        return name.ifEmpty { location.sourcePath }
    }
    val parentPointer = location.pointer.substringBeforeLast('/')
    val parentPath = structuredTreePath(location.format, location.sourcePath, parentPointer)
    val loadedTitle = runCatching {
        loadStructuredTreeColumn(parentPath, readText).items
            .firstOrNull { it.path == path }
            ?.name
    }.getOrNull()
    return loadedTitle
        ?: StructuredTreeFormats.byFormat(location.format)?.fallbackTitle(location)
        ?: location.pointer
}

fun loadStructuredTreeColumn(path: String, readText: (String) -> String): ColumnData {
    val location = structuredTreeLocation(path)
        ?: error("not a structured tree column")
    val adapter = StructuredTreeFormats.byFormat(location.format)
        ?: error("unsupported structured tree format ${location.format}")
    val items = adapter.children(location, readText(location.sourcePath))
    return ColumnData(
        path = path,
        items = sortItems(items, SortType.NAME, SortOrder.ASCENDING),
        sortType = SortType.NAME,
        sortOrder = SortOrder.ASCENDING
    )
}

data class StructuredTreeSourceSnippet(
    val text: String,
    val start: Int,
    val endInclusive: Int
)

fun loadStructuredTreeRawText(
    path: String,
    readText: (String) -> String
): StructuredTreeSourceSnippet? {
    val location = structuredTreeLocation(path) ?: return null
    val adapter = StructuredTreeFormats.byFormat(location.format) ?: return null
    return adapter.rawText(location, readText(location.sourcePath))
}
