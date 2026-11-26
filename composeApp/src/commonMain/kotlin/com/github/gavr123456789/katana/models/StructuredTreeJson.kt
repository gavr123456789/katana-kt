package com.github.gavr123456789.katana.models

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object JsonTreeAdapter : StructuredTreeAdapter {
    override val format = "json"
    override val fileExtensions = setOf("json")
    override val supportsRawText = true

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        val value = nodeAt(location, sourceText)
        return when (value) {
            is JsonObject -> value.entries.map { (key, child) ->
                item(location, key, child, isArrayChild = false)
            }
            is JsonArray -> value.mapIndexed { index, child ->
                item(location, index.toString(), child, isArrayChild = true)
            }
            else -> emptyList()
        }
    }

    override fun legacyLocation(path: String): StructuredTreeLocation? {
        val prefix = "katana-json:"
        if (!path.startsWith(prefix)) return null
        val encoded = path.removePrefix(prefix)
        val separator = encoded.indexOf('#')
        if (separator < 0) return null
        return StructuredTreeLocation(
            format = format,
            sourcePath = decodeLegacyValue(encoded.substring(0, separator)),
            pointer = decodeLegacyValue(encoded.substring(separator + 1))
        )
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return location.pointer.substringAfterLast('/')
            .replace("~1", "/")
            .replace("~0", "~")
    }

    override fun rawText(
        location: StructuredTreeLocation,
        sourceText: String
    ): StructuredTreeSourceSnippet? {
        return JsonSourceRanges.snippetFor(sourceText, location.pointer)
    }

    private fun item(
        parent: StructuredTreeLocation,
        key: String,
        value: JsonElement,
        isArrayChild: Boolean
    ): StructuredTreeItem {
        val pointer = childPointer(parent.pointer, key)
        val isContainer = value is JsonObject || value is JsonArray
        return StructuredTreeItem(
            name = childName(key, value, isArrayChild),
            path = structuredTreePath(parent.format, parent.sourcePath, pointer),
            isDirectory = isContainer,
            size = value.toString().length.toLong(),
            valueLabel = when (value) {
                is JsonPrimitive -> jsonScalarLabel(value)
                is JsonArray -> if (value.isEmpty()) "array empty" else "array ${value.size}"
                is JsonObject -> if (value.isEmpty()) "object empty" else "object ${value.size}"
            },
            copyText = when {
                isContainer -> null
                isArrayChild -> (value as? JsonPrimitive)?.content
                else -> jsonCopyText(key, value)
            }
        )
    }

    private fun jsonCopyText(key: String, value: JsonElement): String? {
        if (value !is JsonPrimitive) return null
        val escapedKey = key.replace("\"", "\\\"")
        return when (value.isString) {
            true -> "$escapedKey = \"${value.content.replace("\"", "\\\"")}\""
            false -> "$escapedKey = ${value.content}"
        }
    }

    private fun nodeAt(location: StructuredTreeLocation, sourceText: String): JsonElement {
        var value: JsonElement = Json.parseToJsonElement(sourceText)
        location.pointer.takeIf { it.isNotEmpty() }?.split('/')?.forEach { rawSegment ->
            val segment = rawSegment.replace("~1", "/").replace("~0", "~")
            value = when (value) {
                is JsonObject -> value[segment] ?: error("missing json key $segment")
                is JsonArray -> value[segment.toInt()]
                else -> error("json node has no children")
            }
        }
        return value
    }

    private fun decodeLegacyValue(value: String): String {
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

    private fun childPointer(pointer: String, name: String): String {
        val escapedName = name.replace("~", "~0").replace("/", "~1")
        return if (pointer.isEmpty()) escapedName else "$pointer/$escapedName"
    }

    private fun jsonScalarLabel(value: JsonPrimitive): String {
        val text = value.content
        return if (text.length > 48) "${text.take(45)}..." else text
    }

    private fun childName(key: String, value: JsonElement, isArrayChild: Boolean): String {
        if (isArrayChild) return jsonContainerLabel(value)
        return when (value) {
            is JsonObject, is JsonArray -> "$key/"
            else -> key
        }
    }

    private fun jsonContainerLabel(value: JsonElement): String = when (value) {
        is JsonArray -> if (value.isEmpty()) "array empty" else "array ${value.size}"
        is JsonPrimitive -> jsonScalarLabel(value)
        is JsonObject -> listOf("name", "title", "label", "key", "id")
            .firstNotNullOfOrNull { preferredKey ->
                (value[preferredKey] as? JsonPrimitive)
                    ?.takeIf { it.content.isNotBlank() }
                    ?.let(::jsonScalarLabel)
            }
            ?: value.entries
                .asSequence()
                .map { it.value }
                .filterIsInstance<JsonPrimitive>()
                .firstOrNull { it.content.isNotBlank() }
                ?.let(::jsonScalarLabel)
            ?: if (value.isEmpty()) "object empty" else "object ${value.size}"
    }
}

internal object JsonSourceRanges {
    fun snippetFor(sourceText: String, pointer: String): StructuredTreeSourceSnippet? {
        val root = parse(sourceText) ?: return null
        var node = root
        if (pointer.isNotEmpty()) {
            pointer.split('/').forEach { rawSegment ->
                val segment = rawSegment.replace("~1", "/").replace("~0", "~")
                node = node.children.firstOrNull { it.pointer.substringAfterLast('/') == segment } ?: return null
            }
        }
        val range = if (node.children.isEmpty()) node.itemRange else node.valueRange
        return StructuredTreeSourceSnippet(
            text = sourceText.substring(range),
            start = range.first,
            endInclusive = range.last
        )
    }

    private fun parse(sourceText: String): JsonSourceNode? {
        val parser = JsonSourceParser(sourceText)
        return parser.parseRoot()
    }

    internal class JsonSourceNode(
        val pointer: String,
        val itemRange: IntRange,
        val valueRange: IntRange,
        val children: List<JsonSourceNode>
    )

    private class JsonSourceParser(private val source: String) {
        private var position = 0

        fun parseRoot(): JsonSourceNode? {
            val node = parseValue("", 0..source.lastIndex) ?: return null
            return node
        }

        private fun parseValue(pointer: String, range: IntRange): JsonSourceNode? {
            skipWhitespace(range.first)
            if (position >= range.last) return null
            val start = position
            return when (source[position]) {
                '{' -> parseObject(pointer, start, range)
                '[' -> parseArray(pointer, start, range)
                else -> parseScalar(pointer, start, range)
            }
        }

        private fun parseObject(pointer: String, start: Int, range: IntRange): JsonSourceNode {
            position++
            val children = mutableListOf<JsonSourceNode>()
            while (position <= range.last) {
                skipWhitespace(range.last)
                if (position >= range.last) break
                if (source[position] == '}') {
                    val itemRange = start..position
                    position++
                    return JsonSourceNode(pointer, itemRange, itemRange, children)
                }
                val keyStart = position
                val key = readString() ?: break
                val keyEnd = position - 1
                skipWhitespace(range.last)
                if (position >= range.last || source[position] != ':') break
                position++
                skipWhitespace(range.last)
                val childPointer = childPointer(pointer, key)
                val child = parseValue(childPointer, range) ?: break
                children += JsonSourceNode(
                    pointer = child.pointer,
                    itemRange = keyStart..child.itemRange.last,
                    valueRange = child.valueRange,
                    children = child.children
                )
                skipWhitespace(range.last)
                if (position >= range.last) break
                if (source[position] == ',') {
                    position++
                } else if (source[position] == '}') {
                    val itemRange = start..position
                    position++
                    return JsonSourceNode(pointer, itemRange, itemRange, children)
                } else {
                    break
                }
            }
            return JsonSourceNode(pointer, start..source.lastIndex, start..source.lastIndex, children)
        }

        private fun parseArray(pointer: String, start: Int, range: IntRange): JsonSourceNode {
            position++
            val children = mutableListOf<JsonSourceNode>()
            var index = 0
            while (position <= range.last) {
                skipWhitespace(range.last)
                if (position >= range.last) break
                if (source[position] == ']') {
                    val itemRange = start..position
                    position++
                    return JsonSourceNode(pointer, itemRange, itemRange, children)
                }
                val childPointer = childPointer(pointer, index.toString())
                val child = parseValue(childPointer, range) ?: break
                children += child
                index++
                skipWhitespace(range.last)
                if (position >= range.last) break
                if (source[position] == ',') {
                    position++
                } else if (source[position] == ']') {
                    val itemRange = start..position
                    position++
                    return JsonSourceNode(pointer, itemRange, itemRange, children)
                } else {
                    break
                }
            }
            return JsonSourceNode(pointer, start..source.lastIndex, start..source.lastIndex, children)
        }

        private fun parseScalar(pointer: String, start: Int, range: IntRange): JsonSourceNode {
            val end = when (source[start]) {
                '"' -> {
                    position++
                    var escaped = false
                    while (position <= range.last) {
                        val char = source[position]
                        position++
                        when {
                            escaped -> escaped = false
                            char == '\\' -> escaped = true
                            char == '"' -> break
                        }
                    }
                    position - 1
                }
                else -> {
                    var end = start
                    while (end <= range.last) {
                        val char = source[end]
                        if (char == ',' || char == '}' || char == ']' || char.isWhitespace()) {
                            break
                        }
                        end++
                    }
                    position = end
                    end - 1
                }
            }
            return JsonSourceNode(pointer, start..end.coerceAtLeast(start), start..end.coerceAtLeast(start), emptyList())
        }

        private fun readString(): String? {
            if (position >= source.length || source[position] != '"') return null
            position++
            val start = position
            var escaped = false
            while (position < source.length) {
                val char = source[position]
                position++
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> return source.substring(start, position - 1)
                }
            }
            return null
        }

        private fun skipWhitespace(until: Int) {
            while (position <= until && source[position].isWhitespace()) position++
        }

        private fun childPointer(parent: String, key: String): String {
            val escapedKey = key.replace("~", "~0").replace("/", "~1")
            return if (parent.isEmpty()) escapedKey else "$parent/$escapedKey"
        }
    }
}
