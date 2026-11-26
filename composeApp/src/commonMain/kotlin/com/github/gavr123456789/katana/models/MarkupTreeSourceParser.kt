package com.github.gavr123456789.katana.models

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.DataNode
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode
import com.fleeksoft.ksoup.parser.Parser

internal object MarkupTreeSourceParser {
    fun parseHtml(sourceText: String): MarkupTreeNode {
        val document = Ksoup.parse(sourceText, Parser.htmlParser().setTrackPosition(true))
        return documentContainer(sourceText, document)
    }

    fun parseXml(sourceText: String): MarkupTreeNode {
        val document = Ksoup.parse(sourceText, Parser.xmlParser().setTrackPosition(true))
        if (document.children().isEmpty()) error("xml has no root element")
        return documentContainer(sourceText, document)
    }

    private fun documentContainer(sourceText: String, document: com.fleeksoft.ksoup.nodes.Document): MarkupTreeNode {
        return MarkupTreeNode(
            tag = "",
            attributes = emptyList(),
            text = "",
            children = document.children().map(::elementToMarkupNode),
            sourceRange = if (sourceText.isEmpty()) null else 0..sourceText.lastIndex
        )
    }

    private fun elementToMarkupNode(element: Element): MarkupTreeNode {
        val attributes = element.attributes().asList().map { attribute ->
            MarkupAttribute(attribute.key, attribute.attributeValue ?: "")
        }
        val attributeRanges = element.attributes().asList().mapNotNull { attribute ->
            val range = element.attributes().sourceRange(attribute.key)
            if (!range.nameRange().isTracked() || !range.valueRange().isTracked()) {
                null
            } else {
                attribute.key to (range.nameRange().startPos()..range.valueRange().endPos())
            }
        }.toMap()
        val textNodes = element.childNodes().filterIsInstance<TextNode>() +
            element.childNodes().filterIsInstance<DataNode>()
        val textRanges = textNodes.mapNotNull { node ->
            val range = node.sourceRange()
            if (!range.isTracked()) null else range.startPos()..(range.endPos() - 1)
        }
        val sourceRange = elementRange(element)
        val text = textNodes.joinToString(" ") { node ->
            when (node) {
                is TextNode -> node.text()
                is DataNode -> node.getWholeData()
                else -> ""
            }
        }
        val children = element.childNodes().filterIsInstance<Element>().map(::elementToMarkupNode)
        return MarkupTreeNode(
            tag = element.tagName().lowercase(),
            attributes = attributes,
            text = text,
            children = children,
            sourceRange = sourceRange,
            attributeRanges = attributeRanges,
            textRange = if (textRanges.isEmpty()) null else textRanges.minOf { it.first }..textRanges.maxOf { it.last }
        )
    }

    private fun elementRange(element: Element): IntRange? {
        val start = element.sourceRange()
        if (!start.isTracked()) return null
        val startOffset = start.startPos()
        val endOffset = if (element.endSourceRange().endPos() > start.endPos()) {
            element.endSourceRange().endPos()
        } else {
            start.endPos()
        }
        return startOffset..(endOffset - 1).coerceAtLeast(startOffset)
    }
}
