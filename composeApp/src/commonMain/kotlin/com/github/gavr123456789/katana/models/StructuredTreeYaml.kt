package com.github.gavr123456789.katana.models

import it.krzeminski.snakeyaml.engine.kmp.api.Load

private class YamlTreeNodeView(
    val segment: String,
    val title: String,
    val isContainer: Boolean,
    val size: Long,
    val children: List<YamlTreeNodeView>
)

object YamlTreeAdapter : StructuredTreeAdapter {
    override val format = "yaml"
    override val fileExtensions = setOf("yaml", "yml")
    private const val maxDepth = 64

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        val root = nodeView(Load().loadOne(sourceText), "", "root", false, 0)
        val node = nodeAt(root, location.pointer)
        return node.children.map { child ->
            StructuredTreeItem(
                name = child.title,
                path = structuredTreePath(
                    format = location.format,
                    sourcePath = location.sourcePath,
                    pointer = joinPointer(location.pointer, child.segment)
                ),
                isDirectory = child.isContainer,
                size = child.size
            )
        }
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return decodePointerSegment(location.pointer.substringAfterLast('/'))
    }

    private fun nodeAt(root: YamlTreeNodeView, pointer: String): YamlTreeNodeView {
        var current = root
        pointer.takeIf { it.isNotEmpty() }?.split('/')?.forEach { segment ->
            current = current.children.firstOrNull { it.segment == segment }
                ?: error("missing yaml node $segment")
        }
        return current
    }

    private fun nodeView(
        value: Any?,
        segment: String,
        title: String,
        isArrayChild: Boolean,
        depth: Int
    ): YamlTreeNodeView {
        if (depth >= maxDepth) {
            return YamlTreeNodeView(segment, "nested too deeply", false, 0L, emptyList())
        }
        val children = when (value) {
            is Map<*, *> -> value.entries.map { (key, child) ->
                val keyText = key?.toString().orEmpty()
                nodeView(
                    value = child,
                    segment = pointerSegment(keyText),
                    title = childTitle(keyText, child, false),
                    isArrayChild = false,
                    depth = depth + 1
                )
            }
            is List<*> -> value.mapIndexed { index, child ->
                nodeView(
                    value = child,
                    segment = index.toString(),
                    title = childTitle(index.toString(), child, true),
                    isArrayChild = true,
                    depth = depth + 1
                )
            }
            else -> emptyList()
        }
        return YamlTreeNodeView(
            segment = segment,
            title = title,
            isContainer = children.isNotEmpty(),
            size = if (children.isEmpty()) yamlValueLabel(value).length.toLong() else 0L,
            children = children
        )
    }

    private fun childTitle(key: String, value: Any?, isArrayChild: Boolean): String {
        if (isArrayChild) return yamlValueLabel(value)
        val isContainer = value is Map<*, *> || value is List<*>
        return if (isContainer) "$key/" else key
    }

    private fun yamlValueLabel(value: Any?): String {
        val text = when (value) {
            null -> "null"
            is Map<*, *> -> if (value.isEmpty()) {
                "object empty"
            } else {
                preferredYamlValue(value)
                    ?: "object ${value.size}"
            }
            is List<*> -> if (value.isEmpty()) {
                "array empty"
            } else {
                "array ${value.size}"
            }
            else -> value.toString()
        }
        return if (text.length > 48) "${text.take(45)}..." else text
    }

    private fun preferredYamlValue(value: Map<*, *>): String? {
        val preferredKeys = listOf("name", "title", "label", "key", "id")
        return preferredKeys.firstNotNullOfOrNull { key ->
            value.entries
                .firstOrNull { it.key?.toString() == key }
                ?.value
                ?.let(::yamlScalarLabel)
        } ?: value.values.firstOrNull()?.let(::yamlScalarLabel)
    }

    private fun yamlScalarLabel(value: Any?): String = when (value) {
        is Map<*, *> -> if (value.isEmpty()) "object empty" else "object ${value.size}"
        is List<*> -> if (value.isEmpty()) "array empty" else "array ${value.size}"
        else -> value?.toString() ?: "null"
    }

    private fun pointerSegment(value: String): String =
        value.replace("~", "~0").replace("/", "~1")

    private fun decodePointerSegment(value: String): String =
        value.replace("~1", "/").replace("~0", "~")

    private fun joinPointer(parent: String, segment: String): String =
        if (parent.isEmpty()) segment else "$parent/$segment"
}
