package com.github.gavr123456789.katana.models

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.DataNode
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode

private object HtmlElementLabeler : MarkupElementLabeler {
    override val preferredAttributeNames = listOf("id", "name", "title", "label", "href", "src")
    override val fallbackToFirstAttribute = false
    override fun scalarPrefixName(name: String) = "$name "

    override fun containerTitle(tag: String, elements: List<MarkupTreeNode>): String {
        val first = elements.firstOrNull()
        val id = first?.attributes?.firstOrNull { it.name == "id" }?.value.orEmpty()
        val className = first?.attributes?.firstOrNull { it.name == "class" }?.value.orEmpty()
        val allClassName = elements.firstNotNullOfOrNull {
            it.attributes.firstOrNull { attribute -> attribute.name == "class" && attribute.value.isNotBlank() }?.value
        }
        return when {
            id.isNotBlank() -> "$tag#$id/"
            className.isNotBlank() -> "$tag.$className/"
            allClassName != null -> "$tag.$allClassName/"
            else -> "$tag/"
        }
    }
}

object HtmlTreeAdapter : StructuredTreeAdapter {
    override val format = "html"
    override val fileExtensions = setOf("html", "htm")

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        return MarkupTreeAdapter.children(location, sourceText, ::parseHtmlTree, HtmlElementLabeler)
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return MarkupTreeAdapter.fallbackTitle(location)
    }

    private fun parseHtmlTree(sourceText: String): MarkupTreeNode {
        val document = Ksoup.parse(sourceText)
        return htmlContainer(document)
    }

    private fun htmlContainer(document: Document): MarkupTreeNode {
        val element = if (document.children().size == 1) document.child(0) else document
        val containerTag = element.tagName().lowercase()
        val wrapper = if (containerTag == "html") {
            elementToMarkupNode(element)
        } else {
            MarkupTreeNode("html", emptyList(), "", element.children().map(::elementToMarkupNode))
        }
        return MarkupTreeNode("", emptyList(), "", listOf(wrapper))
    }

    private fun elementToMarkupNode(element: Element): MarkupTreeNode {
        val attributes = element.attributes().asList().map { attribute ->
            MarkupAttribute(attribute.key, attribute.attributeValue ?: "")
        }
        val textParts = (element.childNodes().filterIsInstance<TextNode>().map { it.text() } +
            element.childNodes().filterIsInstance<DataNode>().map { it.getWholeData() })
        val children = element.childNodes().filterIsInstance<Element>().map(::elementToMarkupNode)
        return MarkupTreeNode(element.tagName().lowercase(), attributes, textParts.joinToString(" "), children)
    }
}
