package com.github.gavr123456789.katana.models

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object JsonTreeAdapter : StructuredTreeAdapter {
    override val format = "json"
    override val fileExtensions = setOf("json")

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
            size = value.toString().length.toLong()
        )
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

    private fun childName(key: String, value: JsonElement, isArrayChild: Boolean): String {
        if (isArrayChild) return jsonContainerLabel(value)
        return when (value) {
            is JsonObject, is JsonArray -> "$key/"
            else -> key
        }
    }
}
