package com.github.gavr123456789.katana.models

import kotlin.math.max

private object XmlElementLabeler : MarkupElementLabeler {
    override val preferredAttributeNames = listOf("name", "id", "title", "label", "key")
    override val fallbackToFirstAttribute = true
    override fun scalarPrefixName(name: String) = "$name "
}

object XmlTreeAdapter : StructuredTreeAdapter {
    override val format = "xml"
    override val fileExtensions = setOf("xml")

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        return MarkupTreeAdapter.children(location, sourceText, ::parseXmlTree, XmlElementLabeler)
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return MarkupTreeAdapter.fallbackTitle(location)
    }

    private fun parseXmlTree(sourceText: String): MarkupTreeNode {
        val rootElements = XmlTreeParser(sourceText).parseRootElements()
        return MarkupTreeNode("", emptyList(), "", rootElements)
    }
}

private class XmlTreeParser(private val source: String) {
    private var position = 0

    fun parseRootElements(): List<MarkupTreeNode> {
        val roots = mutableListOf<MarkupTreeNode>()
        var text = StringBuilder()
        while (position < source.length) {
            when (source[position]) {
                '<' -> {
                    if (source.startsWith("</", position)) error("xml has an unexpected closing tag")
                    if (source.startsWith("<!--", position)) {
                        skipComment()
                    } else if (source.startsWith("<![CDATA[", position)) {
                        error("xml cdata must be inside an element")
                    } else if (source.startsWith("<!", position)) {
                        skipDoctype()
                    } else if (source.startsWith("<?", position)) {
                        skipProcessingInstruction()
                    } else {
                        text = appendMarkupText(text)
                        roots.add(parseStartElement())
                    }
                }
                else -> text.append(source[position++])
            }
        }
        if (text.isNotBlank()) error("xml text must be inside one root element")
        if (roots.isEmpty()) error("xml has no root element")
        if (roots.size > 1) error("xml must have one root element")
        return roots
    }

    private fun appendMarkupText(current: StringBuilder): StringBuilder {
        if (current.isNotBlank()) error("xml text must be inside one root element")
        return StringBuilder()
    }

    fun parseElement(tagName: String): MarkupTreeNode {
        val attributes = mutableListOf<MarkupAttribute>()
        val textParts = mutableListOf<String>()
        val children = mutableListOf<MarkupTreeNode>()
        while (true) {
            val textStart = position
            position = source.indexOf('<', position)
            if (position < 0) error("xml element $tagName is not closed")
            if (position > textStart) textParts += unescapeXml(source.substring(textStart, position))
            when {
                source.startsWith("</", position) -> {
                    position += 2
                    val closingTag = readTag()
                    if (closingTag != tagName) error("xml closing tag $closingTag does not match $tagName")
                    return MarkupTreeNode(tagName, attributes, textParts.joinToString(""), children)
                }
                source.startsWith("<!--", position) -> {
                    skipComment()
                }
                source.startsWith("<![CDATA[", position) -> {
                    position += 9
                    val end = source.indexOf("]]>", position)
                    if (end < 0) error("xml cdata is not closed")
                    textParts += source.substring(position, end)
                    position = end + 3
                }
                source.startsWith("<!", position) -> {
                    skipDoctype()
                }
                source.startsWith("<?", position) -> {
                    skipProcessingInstruction()
                }
                else -> {
                    children.add(parseStartElement())
                }
            }
        }
    }

    private fun parseStartElement(): MarkupTreeNode {
        position++
        if (position >= source.length || !isNameStart(source[position])) {
            error("xml contains an invalid element name")
        }
        val tagName = readName()
        val attributes = mutableListOf<MarkupAttribute>()
        while (true) {
            skipWhitespace()
            if (position >= source.length) error("xml element $tagName is not closed")
            when {
                source[position] == '/' -> {
                    position++
                    expect('>')
                    return MarkupTreeNode(tagName, attributes, "", emptyList())
                }
                source[position] == '>' -> {
                    position++
                    return parseElement(tagName).let { element ->
                        element.copy(attributes = attributes + element.attributes)
                    }
                }
                else -> {
                    val attribute = parseAttribute()
                    if (attributes.any { it.name == attribute.name }) error("xml has a duplicate attribute ${attribute.name}")
                    attributes += attribute
                }
            }
        }
    }

    private fun parseAttribute(): MarkupAttribute {
        val start = position
        val name = readName()
        if (name.isEmpty()) error("xml contains an invalid attribute")
        skipWhitespace()
        expect('=')
        skipWhitespace()
        if (position >= source.length) error("xml attribute $name has no value")
        val quote = source[position]
        if (quote != '"' && quote != '\'') error("xml attribute $name is not quoted")
        position++
        val valueStart = position
        val valueEnd = source.indexOf(quote, position)
        if (valueEnd < 0) error("xml attribute $name is not closed")
        position = valueEnd + 1
        return MarkupAttribute(name, unescapeXml(source.substring(valueStart, valueEnd)))
    }

    private fun skipComment() {
        val end = source.indexOf("-->", position)
        if (end < 0) error("xml comment is not closed")
        position = end + 3
    }

    private fun skipDoctype() {
        var depth = 0
        var index = position + 2
        while (index < source.length) {
            when (source[index]) {
                '[' -> depth++
                ']' -> depth = max(depth - 1, 0)
                '>' -> {
                    if (depth == 0) {
                        position = index + 1
                        return
                    }
                }
            }
            index++
        }
        error("xml doctype is not closed")
    }

    private fun skipProcessingInstruction() {
        val end = source.indexOf("?>", position)
        if (end < 0) error("xml processing instruction is not closed")
        position = end + 2
    }

    private fun readTag(): String {
        val name = readName()
        skipWhitespace()
        expect('>')
        return name
    }

    private fun readName(): String {
        val start = position
        if (position < source.length && isNameStart(source[position])) position++
        while (position < source.length && isNamePart(source[position])) position++
        return source.substring(start, position)
    }

    private fun expect(character: Char) {
        if (position >= source.length || source[position] != character) {
            error("xml expected $character")
        }
        position++
    }

    private fun skipWhitespace() {
        while (position < source.length && source[position].isWhitespace()) position++
    }

    private fun isNameStart(value: Char): Boolean {
        return value == '_' || value == ':' || value.isLetter()
    }

    private fun isNamePart(value: Char): Boolean {
        return value == '-' || value == '.' || value == ':' || value.isLetterOrDigit()
    }
}

private fun unescapeXml(value: String): String {
    val result = StringBuilder()
    var index = 0
    while (index < value.length) {
        if (value[index] != '&') {
            result.append(value[index])
            index++
            continue
        }
        val end = value.indexOf(';', index + 1)
        if (end <= index + 1) error("xml has an invalid entity")
        val entity = value.substring(index + 1, end)
        result.append(
            when {
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "quot" -> "\""
                entity == "apos" -> "'"
                entity.startsWith("#x") || entity.startsWith("#X") -> {
                    val code = entity.substring(2).toIntOrNull(16)
                        ?: error("xml has an invalid entity")
                    charArrayOf(code.toChar()).concatToString()
                }
                entity.startsWith("#") -> {
                    val code = entity.substring(1).toIntOrNull()
                        ?: error("xml has an invalid entity")
                    charArrayOf(code.toChar()).concatToString()
                }
                else -> error("xml has an unknown entity &$entity;")
            }
        )
        index = end + 1
    }
    return result.toString()
}
