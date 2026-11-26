package com.github.gavr123456789.katana.models

private object XmlElementLabeler : MarkupElementLabeler {
    override val preferredAttributeNames = listOf("name", "id", "title", "label", "key")
    override val fallbackToFirstAttribute = true
    override fun scalarPrefixName(name: String) = "$name "
}

object XmlTreeAdapter : StructuredTreeAdapter {
    override val format = "xml"
    override val fileExtensions = setOf("xml")
    override val supportsRawText = true

    override fun children(
        location: StructuredTreeLocation,
        sourceText: String
    ): List<StructuredTreeItem> {
        return MarkupTreeAdapter.children(location, sourceText, MarkupTreeSourceParser::parseXml, XmlElementLabeler)
    }

    override fun fallbackTitle(location: StructuredTreeLocation): String {
        return MarkupTreeAdapter.fallbackTitle(location)
    }

    override fun rawText(
        location: StructuredTreeLocation,
        sourceText: String
    ): StructuredTreeSourceSnippet? {
        return MarkupTreeAdapter.rawText(location, sourceText, MarkupTreeSourceParser::parseXml)
    }
}
