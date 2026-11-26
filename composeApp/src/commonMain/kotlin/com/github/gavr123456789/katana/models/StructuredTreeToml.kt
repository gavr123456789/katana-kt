package com.github.gavr123456789.katana.models

import com.akuleshov7.ktoml.TomlInputConfig
import com.akuleshov7.ktoml.TomlOutputConfig
import com.akuleshov7.ktoml.TomlIndentation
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
import com.akuleshov7.ktoml.writers.TomlEmitter

private class TomlTreeNodeView(
    val segment: String,
    val title: String,
    val isContainer: Boolean,
    val size: Long,
    val children: List<TomlTreeNodeView>,
    val valueLabel: String? = null,
    val copyText: String? = null,
    val sourceRange: IntRange
)

object TomlTreeAdapter : StructuredTreeAdapter {
    override val format = "toml"
    override val fileExtensions = setOf("toml")
    override val supportsRawText = true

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
                size = child.size,
                valueLabel = child.valueLabel,
                copyText = child.copyText
            )
        }
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return decodePointerSegment(location.pointer.substringAfterLast('/'))
    }

    override fun rawText(location: StructuredTreeLocation, sourceText: String): StructuredTreeSourceSnippet {
        val range = trimTrailingWhitespace(sourceText, nodeAt(parseTree(sourceText), location.pointer).sourceRange)
        return StructuredTreeSourceSnippet(
            text = sourceText.substring(range.first..range.last),
            start = range.first,
            endInclusive = range.last
        )
    }

    private fun parseTree(sourceText: String): TomlTreeNodeView {
        val file: TomlFile = TomlParser(TomlInputConfig()).parseString(sourceText)
        return nodeView(
            node = file,
            segment = "",
            title = "root",
            isArrayChild = false,
            sourceText = sourceText,
            parentRange = sourceText.indices
        )
    }

    private fun nodeView(
        node: TomlNode,
        segment: String,
        title: String,
        isArrayChild: Boolean,
        sourceText: String,
        parentRange: IntRange
    ): TomlTreeNodeView {
        val childNodes = when (node) {
            is TomlFile -> node.childCandidates(sourceText, parentRange) { child, index ->
                childCandidate(
                    node = child,
                    segment = pointerSegment(childName(child)),
                    title = tomlChildTitle(child),
                    isArrayChild = false
                )
            }
            is TomlTable -> if (node.type == TableType.ARRAY) {
                node.childCandidates(sourceText, parentRange) { child, index ->
                    childCandidate(
                        node = child,
                        segment = index.toString(),
                        title = tomlNodeTitle(child, index),
                        isArrayChild = true
                    )
                }
            } else {
                node.childCandidates(sourceText, parentRange) { child, index ->
                    childCandidate(
                        node = child,
                        segment = pointerSegment(childName(child)),
                        title = tomlChildTitle(child),
                        isArrayChild = false
                    )
                }
            }
            is TomlArrayOfTablesElement -> node.childCandidates(sourceText, parentRange) { child, index ->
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
                        value = value,
                        sourceRange = TomlSourceRanges.arrayElementRanges(sourceText, parentRange)
                            .getOrNull(index)
                            ?: parentRange
                    )
                }
            else -> emptyList()
        }
        val children = childNodes.map { candidate ->
            candidate.value?.let { value ->
                valueView(
                    segment = candidate.segment,
                    title = candidate.title,
                    value = value,
                    sourceText = sourceText,
                    sourceRange = candidate.sourceRange
                )
            } ?: nodeView(
                node = requireNotNull(candidate.node),
                segment = candidate.segment,
                title = candidate.title,
                isArrayChild = candidate.isArrayChild,
                sourceText = sourceText,
                parentRange = candidate.sourceRange
            )
        }
        val valueLabel = if (children.isEmpty() && node is TomlKeyValuePrimitive) {
            truncateTomlLabel(node.value.content.toString())
        } else {
            null
        }
        val copyText = if (children.isEmpty() && node is TomlKeyValuePrimitive) {
            "${node.key} = ${tomlValueText(node.value)}"
        } else {
            null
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
            children = children,
            valueLabel = valueLabel,
            copyText = copyText,
            sourceRange = parentRange
        )
    }

    private fun valueView(
        segment: String,
        title: String,
        value: TomlValue,
        sourceText: String,
        sourceRange: IntRange
    ): TomlTreeNodeView {
        val childValues = (value as? TomlArray)?.content as? List<*>
        val children = childValues.orEmpty()
            .filterIsInstance<TomlValue>()
            .mapIndexed { index, childValue ->
                valueView(
                    segment = index.toString(),
                    title = tomlValueLabel(childValue),
                    value = childValue,
                    sourceText = sourceText,
                    sourceRange = TomlSourceRanges.arrayElementRanges(sourceText, sourceRange)
                        .getOrNull(index)
                        ?: sourceRange
                )
            }
        val valueLabel = if (children.isEmpty()) truncateTomlLabel(value.content.toString()) else null
        val copyText = if (children.isEmpty()) tomlValueText(value) else null
        return TomlTreeNodeView(
            segment = segment,
            title = title,
            isContainer = children.isNotEmpty(),
            size = value.content.toString().length.toLong(),
            children = children,
            valueLabel = valueLabel,
            copyText = copyText,
            sourceRange = sourceRange
        )
    }

    private fun TomlNode.childCandidates(
        sourceText: String,
        parentRange: IntRange,
        candidate: (TomlNode, Int) -> TomlChildCandidate
    ): List<TomlChildCandidate> {
        val children = children.filterNot { it is TomlStubEmptyNode }
        val ranges = TomlSourceRanges.childRanges(this, children, parentRange, sourceText)
        return children.mapIndexed { index, child ->
            candidate(child, index).copy(
                sourceRange = ranges.getOrNull(index) ?: parentRange
            )
        }
    }

    private data class TomlChildCandidate(
        val node: TomlNode? = null,
        val segment: String,
        val title: String,
        val isArrayChild: Boolean,
        val value: TomlValue? = null,
        val sourceRange: IntRange = 0..0
    )

    private fun childCandidate(
        node: TomlNode? = null,
        segment: String,
        title: String,
        isArrayChild: Boolean,
        value: TomlValue? = null,
        sourceRange: IntRange = 0..0
    ): TomlChildCandidate = TomlChildCandidate(node, segment, title, isArrayChild, value, sourceRange)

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

    private fun tomlValueText(value: TomlValue): String {
        val builder = StringBuilder()
        value.write(TomlCopyEmitter(builder), TomlOutputConfig(indentation = TomlIndentation.NONE))
        return builder.toString()
    }

    private fun pointerSegment(value: String): String =
        value.replace("~", "~0").replace("/", "~1")

    private fun decodePointerSegment(value: String): String =
        value.replace("~1", "/").replace("~0", "~")

    private fun joinPointer(parent: String, segment: String): String =
        if (parent.isEmpty()) segment else "$parent/$segment"

    private val preferredTomlKeys = setOf("name", "title", "label", "key", "id")
}

private class TomlCopyEmitter(
    private val builder: StringBuilder
) : TomlEmitter(TomlOutputConfig(indentation = TomlIndentation.NONE)) {
    override fun emit(fragment: String): TomlEmitter {
        builder.append(fragment)
        return this
    }

    override fun emit(fragment: Char): TomlEmitter {
        builder.append(fragment)
        return this
    }
}

private fun trimTrailingWhitespace(text: String, range: IntRange): IntRange {
    var end = range.last
    while (end > range.first && text.getOrNull(end)?.isWhitespace() == true) end--
    return range.first..end
}

private object TomlSourceRanges {
    fun childRanges(
        parent: TomlNode,
        children: List<TomlNode>,
        parentRange: IntRange,
        sourceText: String
    ): List<IntRange> = when {
        parent is TomlTable && parent.type == TableType.ARRAY -> {
            val ranges = braceBlockRanges(sourceText, parentRange)
            if (ranges.size == children.size) ranges else lineChildRanges(children, parentRange, sourceText)
        }
        parent is TomlInlineTable -> {
            val ranges = inlineTableChildRanges(sourceText, parentRange)
            if (ranges.size == children.size) ranges else lineChildRanges(children, parentRange, sourceText)
        }
        parent is TomlKeyValueArray -> arrayElementRanges(sourceText, parentRange)
        parent is TomlArrayOfTablesElement && children.all { it.lineNo <= parent.lineNo } -> {
            val ranges = inlineTableChildRanges(sourceText, parentRange)
            if (ranges.size == children.size) ranges else lineChildRanges(children, parentRange, sourceText)
        }
        else -> lineChildRanges(children, parentRange, sourceText)
    }.ifEmpty { children.map { parentRange } }

    private fun lineChildRanges(
        children: List<TomlNode>,
        parentRange: IntRange,
        sourceText: String
    ): List<IntRange> {
        val lineStarts = lineStartOffsets(sourceText)
        return children.mapIndexed { index, child ->
            val startLine = (child.lineNo - child.comments.size).coerceAtLeast(1)
            val start = lineStarts.getOrNull(startLine - 1) ?: parentRange.first
            val next = children.getOrNull(index + 1)
            val end = if (next == null) {
                parentRange.last
            } else {
                val nextLine = (next.lineNo - next.comments.size).coerceAtLeast(1)
                (lineStarts.getOrNull(nextLine - 1) ?: parentRange.last + 1) - 1
            }
            (start.coerceIn(parentRange.first, parentRange.last))..
                (end.coerceAtLeast(start).coerceAtMost(parentRange.last))
        }
    }

    fun braceBlockRanges(text: String, range: IntRange): List<IntRange> {
        val blocks = mutableListOf<IntRange>()
        var depth = 0
        var start = -1
        var quote: Char? = null
        var escaped = false
        for (index in range) {
            val char = text.getOrNull(index) ?: break
            if (quote != null) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == quote -> quote = null
                }
                continue
            }
            when (char) {
                '"' -> quote = '"'
                '\'' -> quote = '\''
                '{' -> {
                    if (depth == 0) start = index
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && start >= 0) {
                        blocks += start..index
                        start = -1
                    }
                }
            }
        }
        return blocks
    }

    fun inlineTableChildRanges(text: String, range: IntRange): List<IntRange> {
        val block = balancedBlockRange(text, range, '{', '}') ?: return listOf(range)
        return splitByTopLevelDelimiter(text, (block.first + 1)..(block.last - 1), ',')
    }

    fun arrayElementRanges(text: String, range: IntRange): List<IntRange> {
        val block = balancedBlockRange(text, range, '[', ']') ?: return listOf(range)
        return splitByTopLevelDelimiter(text, (block.first + 1)..(block.last - 1), ',')
    }

    private fun balancedBlockRange(
        text: String,
        range: IntRange,
        open: Char,
        close: Char
    ): IntRange? {
        var depth = 0
        var start = -1
        var quote: Char? = null
        var escaped = false
        for (index in range) {
            val char = text.getOrNull(index) ?: break
            if (quote != null) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == quote -> quote = null
                }
                continue
            }
            when (char) {
                '"' -> quote = '"'
                '\'' -> quote = '\''
                open -> {
                    if (depth == 0) start = index
                    depth++
                }
                close -> {
                    depth--
                    if (depth == 0 && start >= 0) return start..index
                }
            }
        }
        return null
    }

    private fun splitByTopLevelDelimiter(
        text: String,
        range: IntRange,
        delimiter: Char
    ): List<IntRange> {
        if (range.isEmpty()) return emptyList()
        val segments = mutableListOf<IntRange>()
        var depth = 0
        var quote: Char? = null
        var escaped = false
        var start = range.first
        for (index in range) {
            val char = text.getOrNull(index) ?: break
            if (quote != null) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == quote -> quote = null
                }
                continue
            }
            when (char) {
                '"' -> quote = '"'
                '\'' -> quote = '\''
                '[', '{' -> depth++
                ']', '}' -> depth--
                delimiter -> if (depth == 0) {
                    segments += trimmedRange(text, start..(index - 1))
                    start = index + 1
                }
            }
        }
        segments += trimmedRange(text, start..range.last)
        return segments.filter { it.first <= it.last }
    }

    private fun trimmedRange(text: String, range: IntRange): IntRange {
        var start = range.first
        var end = range.last
        while (start <= end && text[start].isWhitespace()) start++
        while (end >= start && text[end].isWhitespace()) end--
        return start..end
    }

    private fun lineStartOffsets(text: String): List<Int> {
        val offsets = mutableListOf(0)
        text.forEachIndexed { index, char ->
            if (char == '\n') offsets += index + 1
        }
        return offsets
    }
}
