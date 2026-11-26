package com.github.gavr123456789.katana.models

import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.composer.Composer
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode
import it.krzeminski.snakeyaml.engine.kmp.parser.ParserImpl
import it.krzeminski.snakeyaml.engine.kmp.scanner.StreamReader

private class YamlTreeNodeView(
    val segment: String,
    val title: String,
    val isContainer: Boolean,
    val size: Long,
    val children: List<YamlTreeNodeView>,
    val valueLabel: String? = null,
    val copyText: String? = null,
    val sourceRange: IntRange? = null
)

object YamlTreeAdapter : StructuredTreeAdapter {
    override val format = "yaml"
    override val fileExtensions = setOf("yaml", "yml")
    override val supportsRawText = true
    private const val maxDepth = 64

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        val root = nodeView(rootNode(sourceText), "", "root", false, 0)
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
                size = child.size,
                valueLabel = child.valueLabel,
                copyText = child.copyText
            )
        }
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return decodePointerSegment(location.pointer.substringAfterLast('/'))
    }

    override fun rawText(
        location: StructuredTreeLocation,
        sourceText: String
    ): StructuredTreeSourceSnippet? {
        val node = nodeAt(nodeView(rootNode(sourceText), "", "root", false, 0), location.pointer)
        val range = node.sourceRange ?: return null
        return StructuredTreeSourceSnippet(
            text = sourceText.substring(range),
            start = range.first,
            endInclusive = range.last
        )
    }

    private fun rootNode(sourceText: String): Node? {
        val settings = LoadSettings.builder().build()
        val composer = Composer(settings, ParserImpl(settings, StreamReader(settings, sourceText)))
        return composer.getSingleNode()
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
        node: Node?,
        segment: String,
        title: String,
        isArrayChild: Boolean,
        depth: Int,
        keyText: String? = null
    ): YamlTreeNodeView {
        if (node == null || depth >= maxDepth) {
            return YamlTreeNodeView(segment, if (node == null) "missing yaml node" else "nested too deeply", false, 0L, emptyList())
        }
        val children = when (node) {
            is MappingNode -> node.value.map { tuple ->
                val keyText = yamlScalarText(tuple.keyNode)
                nodeView(
                    node = tuple.valueNode,
                    segment = pointerSegment(keyText),
                    title = childTitle(keyText, tuple.valueNode, false),
                    isArrayChild = false,
                    depth = depth + 1,
                    keyText = keyText
                )
            }
            is SequenceNode -> node.value.mapIndexed { index, child ->
                nodeView(
                    node = child,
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
            size = if (children.isEmpty()) yamlScalarText(node).length.toLong() else 0L,
            children = children,
            valueLabel = if (children.isEmpty()) yamlScalarText(node) else null,
            copyText = when {
                node is ScalarNode && isArrayChild -> node.value
                node is ScalarNode && keyText != null -> "$keyText = ${yamlScalarText(node)}"
                else -> null
            },
            sourceRange = node.sourceRange()
        )
    }

    private fun childTitle(key: String, value: Node, isArrayChild: Boolean): String {
        if (isArrayChild) return yamlValueLabel(value)
        val isContainer = value is MappingNode || value is SequenceNode
        return if (isContainer) "$key/" else key
    }

    private fun yamlValueLabel(node: Node): String {
        val text = when (node) {
            is ScalarNode -> node.value
            is MappingNode -> if (node.value.isEmpty()) {
                "object empty"
            } else {
                preferredYamlValue(node)
                    ?: "object ${node.value.size}"
            }
            is SequenceNode -> if (node.value.isEmpty()) "array empty" else "array ${node.value.size}"
            else -> node.tag.value
        }
        return if (text.length > 48) "${text.take(45)}..." else text
    }

    private fun preferredYamlValue(node: MappingNode): String? {
        val preferredKeys = listOf("name", "title", "label", "key", "id")
        val preferred = preferredKeys.firstNotNullOfOrNull { key ->
            node.value.firstOrNull { tuple ->
                (tuple.keyNode as? ScalarNode)?.value == key
            }?.valueNode
        } ?: node.value.firstOrNull()?.valueNode
        return preferred?.let(::yamlScalarText)
    }

    private fun yamlScalarText(node: Node): String = when (node) {
        is ScalarNode -> node.value
        is MappingNode -> yamlValueLabel(node)
        is SequenceNode -> yamlValueLabel(node)
        else -> node.tag.value
    }

    private fun Node.sourceRange(): IntRange? {
        val start = startMark?.index ?: return null
        val end = (endMark?.index ?: start + 1) - 1
        return start..end.coerceAtLeast(start)
    }

    private fun pointerSegment(value: String): String =
        value.replace("~", "~0").replace("/", "~1")

    private fun decodePointerSegment(value: String): String =
        value.replace("~1", "/").replace("~0", "~")

    private fun joinPointer(parent: String, segment: String): String =
        if (parent.isEmpty()) segment else "$parent/$segment"
}
