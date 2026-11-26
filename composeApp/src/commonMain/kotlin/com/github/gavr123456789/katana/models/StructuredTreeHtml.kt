package com.github.gavr123456789.katana.models

internal object HtmlElementLabeler : MarkupElementLabeler {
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
    override val supportsRawText = true

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        return MarkupTreeAdapter.children(location, sourceText, MarkupTreeSourceParser::parseHtml, HtmlElementLabeler)
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return MarkupTreeAdapter.fallbackTitle(location)
    }

    override fun rawText(
        location: StructuredTreeLocation,
        sourceText: String
    ): StructuredTreeSourceSnippet? {
        return MarkupTreeAdapter.rawText(location, sourceText, MarkupTreeSourceParser::parseHtml)
    }
}
