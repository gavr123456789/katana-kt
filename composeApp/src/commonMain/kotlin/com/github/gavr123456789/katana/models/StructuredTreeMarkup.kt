package com.github.gavr123456789.katana.models

/** normalized element used by xml and html adapters */
internal data class MarkupTreeNode(
    val tag: String,
    val attributes: List<MarkupAttribute>,
    val text: String,
    val children: List<MarkupTreeNode>,
    val isGroup: Boolean = false,
    val sourceRange: IntRange? = null,
    val attributeRanges: Map<String, IntRange> = emptyMap(),
    val textRange: IntRange? = null
)

/** one markup attribute in source order */
internal data class MarkupAttribute(
    val name: String,
    val value: String
)

internal interface MarkupElementLabeler {
    val preferredAttributeNames: List<String>
    val fallbackToFirstAttribute: Boolean

    fun scalarPrefixName(name: String): String

    fun containerTitle(tag: String, elements: List<MarkupTreeNode>): String = "$tag/"
}

internal object MarkupTreeAdapter {
    fun children(
        location: StructuredTreeLocation,
        sourceText: String,
        parse: (String) -> MarkupTreeNode,
        labeler: MarkupElementLabeler
    ): List<StructuredTreeItem> {
        val node = nodeAt(parse(sourceText), location.pointer)
        return when {
            node.isGroup -> node.children.mapIndexed { index, child ->
                elementItem(location, child, index, labeler)
            }
            node.tag.startsWith("@") || node.tag == "#text" -> emptyList()
            else -> {
                val attributeItems = node.attributes.map { attribute ->
                    val range = node.attributeRanges[attribute.name]
                    StructuredTreeItem(
                        name = labeler.scalarPrefixName(attribute.name) + markupScalarLabel(attribute.value),
                        path = structuredTreePath(
                            format = location.format,
                            sourcePath = location.sourcePath,
                            pointer = childPointer(location.pointer, "@${attribute.name}")
                        ),
                        isDirectory = false,
                        size = attribute.value.length.toLong(),
                        valueLabel = markupScalarLabel(attribute.value),
                        copyText = "${attribute.name} = \"${attribute.value.replace("\"", "\\\"")}\"",
                        sourceRange = range
                    )
                }
                val textItem = if (markupTextIsBlank(node.text)) {
                    emptyList()
                } else {
                    listOf(
                        StructuredTreeItem(
                            name = "#text",
                            path = structuredTreePath(
                                format = location.format,
                                sourcePath = location.sourcePath,
                                pointer = childPointer(location.pointer, "#text")
                            ),
                            isDirectory = false,
                            size = node.text.length.toLong(),
                            valueLabel = markupScalarLabel(node.text),
                            copyText = node.text,
                            sourceRange = node.textRange
                        )
                    )
                }
                val groupItems = node.children
                    .groupBy { it.tag }
                    .map { (tag, grouped) ->
                        StructuredTreeItem(
                            name = labeler.containerTitle(tag, grouped),
                            path = structuredTreePath(
                                format = location.format,
                                sourcePath = location.sourcePath,
                                pointer = childPointer(location.pointer, tag)
                            ),
                            isDirectory = true,
                            size = grouped.sumOf { markupElementSize(it) },
                            sourceRange = markupGroupRange(grouped)
                        )
                    }
                attributeItems + textItem + groupItems
            }
        }
    }

    fun fallbackTitle(location: StructuredTreeLocation): String {
        return pointerSegment(location.pointer.substringAfterLast('/'))
    }

    fun rawText(
        location: StructuredTreeLocation,
        sourceText: String,
        parse: (String) -> MarkupTreeNode
    ): StructuredTreeSourceSnippet? {
        val node = nodeAt(parse(sourceText), location.pointer)
        val range = node.sourceRange ?: return null
        return StructuredTreeSourceSnippet(
            text = sourceText.substring(range),
            start = range.first,
            endInclusive = range.last
        )
    }

    private fun elementItem(
        location: StructuredTreeLocation,
        child: MarkupTreeNode,
        index: Int,
        labeler: MarkupElementLabeler
    ): StructuredTreeItem {
        return StructuredTreeItem(
            name = elementTitle(child, index, labeler),
            path = structuredTreePath(location.format, location.sourcePath, childPointer(location.pointer, index.toString())),
            isDirectory = true,
            size = markupElementSize(child),
            sourceRange = child.sourceRange
        )
    }

    private fun elementTitle(
        node: MarkupTreeNode,
        index: Int,
        labeler: MarkupElementLabeler
    ): String {
        val preferred = labeler.preferredAttributeNames.firstNotNullOfOrNull { name ->
            node.attributes.firstOrNull { it.name == name }
                ?.takeIf { it.value.isNotBlank() }
                ?.let { truncateMarkupLabel(it.value) }
        }
        val firstAttribute = if (labeler.fallbackToFirstAttribute) {
            node.attributes.firstOrNull()
                ?.takeIf { it.value.isNotBlank() }
                ?.let { truncateMarkupLabel(it.value) }
        } else {
            null
        }
        val shortText = node.text
            .takeIf { !markupTextIsBlank(it) }
            ?.let(::markupScalarLabel)
        return preferred ?: firstAttribute ?: shortText ?: "${node.tag} ${index + 1}"
    }

    private fun nodeAt(root: MarkupTreeNode, pointer: String): MarkupTreeNode {
        var current = root
        var groupTag: String? = null
        pointer.takeIf { it.isNotEmpty() }?.split('/')?.forEach { rawSegment ->
            current = if (rawSegment == "#text") {
                if (markupTextIsBlank(current.text)) error("missing markup text")
                current.copy(
                    tag = "#text",
                    attributes = emptyList(),
                    children = emptyList(),
                    sourceRange = current.textRange
                )
            } else if (rawSegment.startsWith("@")) {
                val name = pointerSegment(rawSegment.removePrefix("@"))
                val attribute = current.attributes.firstOrNull { it.name == name }
                    ?: error("missing markup attribute $name")
                current.copy(
                    tag = "@${attribute.name}",
                    attributes = listOf(attribute),
                    text = attribute.value,
                    children = emptyList(),
                    sourceRange = current.attributeRanges[name]
                )
            } else {
                val segment = pointerSegment(rawSegment)
                if (groupTag != null) {
                    val tag = requireNotNull(groupTag)
                    val child = current.children.firstOrNull { pointerSegment(it.tag) == tag }
                        ?: error("missing markup element $tag")
                    val index = segment.toIntOrNull() ?: error("invalid markup element index $segment")
                    groupTag = null
                    child
                } else {
                    val elements = current.children.filter { pointerSegment(it.tag) == segment }
                    if (elements.isEmpty()) error("missing markup node $segment")
                    groupTag = segment
                    MarkupTreeNode(
                        tag = segment,
                        attributes = emptyList(),
                        text = "",
                        children = elements,
                        isGroup = true,
                        sourceRange = markupGroupRange(elements)
                    )
                }
            }
        }
        return current
    }

    private fun childPointer(parent: String, segment: String): String {
        return if (parent.isEmpty()) segment else "$parent/$segment"
    }

    private fun markupElementSize(node: MarkupTreeNode): Long {
        val ownSize = node.attributes.sumOf { it.name.length + it.value.length } + node.text.length
        return ownSize + node.children.sumOf(::markupElementSize)
    }

    internal fun markupScalarLabel(value: String): String {
        val text = value.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").trim()
        return truncateMarkupLabel(text)
    }

    private fun truncateMarkupLabel(value: String): String {
        return if (value.length > 48) "${value.take(45)}..." else value
    }

    private fun markupTextIsBlank(value: String): Boolean {
        return value.all { it.isWhitespace() }
    }

    private fun pointerSegment(value: String): String =
        value.replace("~", "~0").replace("/", "~1")

    private fun markupGroupRange(nodes: List<MarkupTreeNode>): IntRange? {
        val ranges = nodes.mapNotNull { it.sourceRange }
        if (ranges.isEmpty()) return null
        return ranges.minOf { it.first }..ranges.maxOf { it.last }
    }
}
