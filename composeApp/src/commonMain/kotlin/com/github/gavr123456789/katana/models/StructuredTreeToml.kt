package com.github.gavr123456789.katana.models

import com.akuleshov7.ktoml.TomlInputConfig
import com.akuleshov7.ktoml.parsers.TomlParser
import com.akuleshov7.ktoml.tree.nodes.TomlArrayOfTablesElement
import com.akuleshov7.ktoml.tree.nodes.TomlFile
import com.akuleshov7.ktoml.tree.nodes.TomlInlineTable
import com.akuleshov7.ktoml.tree.nodes.TomlKeyValueArray
import com.akuleshov7.ktoml.tree.nodes.TomlKeyValuePrimitive
import com.akuleshov7.ktoml.tree.nodes.TomlNode
import com.akuleshov7.ktoml.tree.nodes.TomlStubEmptyNode
import com.akuleshov7.ktoml.tree.nodes.TomlTable
import com.akuleshov7.ktoml.tree.nodes.TableType
import com.akuleshov7.ktoml.tree.nodes.pairs.values.TomlArray
import com.akuleshov7.ktoml.tree.nodes.pairs.values.TomlNull
import com.akuleshov7.ktoml.tree.nodes.pairs.values.TomlValue

private class TomlTreeNodeView(
    val segment: String,
    val title: String,
    val isContainer: Boolean,
    val size: Long,
    val children: List<TomlTreeNodeView>
)

object TomlTreeAdapter : StructuredTreeAdapter {
    override val format = "toml"
    override val fileExtensions = setOf("toml")

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        val root = parseTree(sourceText)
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

    private fun parseTree(sourceText: String): TomlTreeNodeView {
        val file: TomlFile = TomlParser(TomlInputConfig()).parseString(sourceText)
        return nodeView(
            node = file,
            segment = "",
            title = "root",
            isArrayChild = false
        )
    }

    private fun nodeView(
        node: TomlNode,
        segment: String,
        title: String,
        isArrayChild: Boolean
    ): TomlTreeNodeView {
        val childNodes = when (node) {
            is TomlFile -> node.children.filterNot { it is TomlStubEmptyNode }.map { child ->
                childCandidate(
                    node = child,
                    segment = pointerSegment(childName(child)),
                    title = tomlChildTitle(child),
                    isArrayChild = false
                )
            }
            is TomlTable -> if (node.type == TableType.ARRAY) {
                node.children.filterNot { it is TomlStubEmptyNode }.mapIndexed { index, child ->
                    childCandidate(
                        node = child,
                        segment = index.toString(),
                        title = tomlNodeTitle(child, index),
                        isArrayChild = true
                    )
                }
            } else {
                node.children.filterNot { it is TomlStubEmptyNode }.map { child ->
                    childCandidate(
                        node = child,
                        segment = pointerSegment(childName(child)),
                        title = tomlChildTitle(child),
                        isArrayChild = false
                    )
                }
            }
            is TomlArrayOfTablesElement -> node.children.filterNot { it is TomlStubEmptyNode }.map { child ->
                childCandidate(
                    node = child,
                    segment = pointerSegment(childName(child)),
                    title = tomlChildTitle(child),
                    isArrayChild = false
                )
            }
            is TomlKeyValueArray -> ((node.value as? TomlArray)?.content as? List<*>)
                .orEmpty()
                .filterIsInstance<TomlValue>()
                .mapIndexed { index, value ->
                    childCandidate(
                        segment = index.toString(),
                        title = tomlValueLabel(value),
                        isArrayChild = true,
                        value = value
                    )
                }
            else -> emptyList()
        }
        val children = childNodes.map { candidate ->
            candidate.value?.let { value ->
                valueView(candidate.segment, candidate.title, value)
            } ?: nodeView(
                requireNotNull(candidate.node),
                candidate.segment,
                candidate.title,
                candidate.isArrayChild
            )
        }
        return TomlTreeNodeView(
            segment = segment,
            title = title,
            isContainer = children.isNotEmpty(),
            size = if (isArrayChild && node is TomlKeyValuePrimitive) {
                node.value.content.toString().length.toLong()
            } else {
                node.toString().length.toLong()
            },
            children = children
        )
    }

    private fun valueView(
        segment: String,
        title: String,
        value: TomlValue
    ): TomlTreeNodeView {
        val childValues = (value as? TomlArray)?.content as? List<*>
        val children = childValues.orEmpty()
            .filterIsInstance<TomlValue>()
            .mapIndexed { index, childValue ->
                valueView(
                    segment = index.toString(),
                    title = tomlValueLabel(childValue),
                    value = childValue
                )
            }
        return TomlTreeNodeView(
            segment = segment,
            title = title,
            isContainer = children.isNotEmpty(),
            size = value.content.toString().length.toLong(),
            children = children
        )
    }

    private data class TomlChildCandidate(
        val node: TomlNode?,
        val segment: String,
        val title: String,
        val isArrayChild: Boolean,
        val value: TomlValue? = null
    )

    private fun childCandidate(
        node: TomlNode? = null,
        segment: String,
        title: String,
        isArrayChild: Boolean,
        value: TomlValue? = null
    ): TomlChildCandidate = TomlChildCandidate(node, segment, title, isArrayChild, value)

    private fun nodeAt(root: TomlTreeNodeView, pointer: String): TomlTreeNodeView {
        var current = root
        pointer.takeIf { it.isNotEmpty() }?.split('/')?.forEach { segment ->
            current = current.children.firstOrNull { it.segment == segment }
                ?: error("missing toml node $segment")
        }
        return current
    }

    private fun childName(node: TomlNode): String = when (node) {
        is TomlTable -> node.name
        is TomlInlineTable -> node.key.last()
        is TomlKeyValueArray -> node.name
        is TomlKeyValuePrimitive -> node.name
        else -> node.name
    }

    private fun tomlChildTitle(node: TomlNode): String {
        val name = childName(node)
        val isContainer = node is TomlTable || node is TomlInlineTable || node is TomlKeyValueArray
        return if (isContainer) "$name/" else name
    }

    private fun tomlNodeTitle(node: TomlNode, index: Int): String = when (node) {
        is TomlArrayOfTablesElement -> preferredTomlNodeLabel(node) ?: "table ${index + 1}"
        is TomlTable -> preferredTomlNodeLabel(node) ?: "table ${index + 1}"
        is TomlInlineTable -> preferredTomlNodeLabel(node) ?: "table ${index + 1}"
        else -> tomlChildTitle(node)
    }

    private fun preferredTomlNodeLabel(node: TomlNode): String? {
        val primitives = node.children.filterIsInstance<TomlKeyValuePrimitive>()
        return preferredTomlKeys.firstNotNullOfOrNull { key ->
            primitives.firstOrNull { childName(it) == key }?.let { tomlValueLabel(it.value) }
        } ?: primitives.firstOrNull()?.let { tomlValueLabel(it.value) }
    }

    private fun tomlValueLabel(value: TomlValue): String = when (value) {
        is TomlArray -> if (value.content.toString().length <= 2) {
            "array empty"
        } else {
            "array ${(value.content as List<*>).size}"
        }
        is TomlNull -> "null"
        else -> truncateTomlLabel(value.content.toString())
    }

    private fun truncateTomlLabel(value: String): String =
        if (value.length > 48) "${value.take(45)}..." else value

    private fun pointerSegment(value: String): String =
        value.replace("~", "~0").replace("/", "~1")

    private fun decodePointerSegment(value: String): String =
        value.replace("~1", "/").replace("~0", "~")

    private fun joinPointer(parent: String, segment: String): String =
        if (parent.isEmpty()) segment else "$parent/$segment"

    private val preferredTomlKeys = setOf("name", "title", "label", "key", "id")
}
