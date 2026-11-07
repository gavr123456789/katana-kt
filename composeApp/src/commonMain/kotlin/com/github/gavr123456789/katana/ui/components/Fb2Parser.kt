package com.github.gavr123456789.katana.ui.components

import kotlin.math.ceil

private const val MAX_PAGE_CHARACTERS = 1000
private val FB2_PARAGRAPH_SEPARATOR = Regex("\n\\s*\n+")

internal data class Fb2Book(
    val title: String,
    val authors: String?,
    val content: String,
    val isComplete: Boolean
)

internal data class Fb2Page(
    val startOffset: Int,
    val text: String
)

internal data class Fb2Source(
    val title: String,
    val authors: String?,
    val bodyMarkup: String
)

internal data class Fb2InitialPage(
    val identity: String,
    val source: Fb2Source,
    val initialContent: String
)

internal data class Fb2LoadState(
    val isLoading: Boolean = true,
    val book: Fb2Book? = null,
    val error: String? = null
)

internal data class Fb2XmlElement(
    val attributes: String,
    val content: String
)

internal fun extractFb2Source(xml: String, fileName: String): Fb2Source {
    require(xml.isNotBlank()) { "This FB2 file is empty" }
    val description = findFb2Elements(xml, "description").firstOrNull()?.content ?: xml
    val titleInfo = findFb2Elements(description, "title-info").firstOrNull()?.content ?: description
    val title = findFb2Elements(titleInfo, "book-title").firstOrNull()?.content
        ?.let(::fb2MarkupToText)
        ?.takeIf { it.isNotBlank() }
        ?: fileName.substringBeforeLast('.', fileName)
    val authors = findFb2Elements(titleInfo, "author")
        .mapNotNull { author ->
            listOf("first-name", "middle-name", "last-name", "nickname")
                .mapNotNull { tag ->
                    findFb2Elements(author.content, tag).firstOrNull()?.content
                        ?.let(::fb2MarkupToText)
                        ?.takeIf(String::isNotBlank)
                }
                .joinToString(" ")
                .takeIf(String::isNotBlank)
        }
        .distinct()
        .joinToString(", ")
        .takeIf(String::isNotBlank)
    val bodies = findFb2Elements(xml, "body")
    val mainBody = bodies.firstOrNull { body ->
        !Regex("name\\s*=\\s*['\"]notes['\"]", RegexOption.IGNORE_CASE).containsMatchIn(body.attributes)
    } ?: bodies.firstOrNull()
    val bodyMarkup = mainBody?.content ?: error("This FB2 file has no readable body")
    return Fb2Source(title, authors, bodyMarkup)
}

internal fun parseFb2(source: Fb2Source): Fb2Book {
    val content = fb2MarkupToText(source.bodyMarkup)
    require(content.isNotBlank()) { "This FB2 file contains no readable text" }
    return Fb2Book(source.title, source.authors, content, isComplete = true)
}

internal fun extractFirstFb2Page(markup: String): String {
    var prefixLength = minOf(markup.length, MAX_PAGE_CHARACTERS)
    while (true) {
        val content = fb2MarkupToText(markup.substring(0, prefixLength))
        if (content.isNotBlank() && (content.length >= MAX_PAGE_CHARACTERS || prefixLength == markup.length)) {
            return paginateFb2(content).first().text
        }
        if (prefixLength == markup.length) {
            require(content.isNotBlank()) { "This FB2 file contains no readable text" }
            return content
        }
        prefixLength = minOf(markup.length, prefixLength * 2)
    }
}

internal fun findFb2Elements(xml: String, targetTag: String): List<Fb2XmlElement> {
    val elements = mutableListOf<Fb2XmlElement>()
    var cursor = 0
    while (cursor < xml.length) {
        val openStart = xml.indexOf('<', cursor)
        if (openStart < 0 || openStart + 1 >= xml.length) break
        if (xml[openStart + 1] == '!' || xml[openStart + 1] == '?' || xml[openStart + 1] == '/') {
            cursor = openStart + 1
            continue
        }

        val openEnd = xml.indexOf('>', openStart + 1)
        if (openEnd < 0) break
        val nameStart = openStart + 1
        var nameEnd = nameStart
        while (nameEnd < openEnd && !xml[nameEnd].isWhitespace() && xml[nameEnd] != '/' && xml[nameEnd] != '>') {
            nameEnd++
        }
        val qualifiedName = xml.substring(nameStart, nameEnd)
        val localName = qualifiedName.substringAfterLast(':')
        if (localName.equals(targetTag, ignoreCase = true) &&
            (openEnd == openStart || xml[openEnd - 1] != '/')
        ) {
            val closeStart = findFb2ClosingTag(xml, qualifiedName, openEnd + 1)
            if (closeStart >= 0) {
                val closeEnd = xml.indexOf('>', closeStart)
                if (closeEnd >= 0) {
                    elements += Fb2XmlElement(
                        attributes = xml.substring(nameEnd, openEnd),
                        content = xml.substring(openEnd + 1, closeStart)
                    )
                    cursor = closeEnd + 1
                    continue
                }
            }
        }
        cursor = openEnd + 1
    }
    return elements
}

internal fun findFb2ClosingTag(xml: String, qualifiedName: String, fromIndex: Int): Int {
    var closeStart = xml.indexOf("</$qualifiedName", fromIndex)
    while (closeStart >= 0) {
        val nameEnd = closeStart + qualifiedName.length + 2
        if (nameEnd < xml.length && (xml[nameEnd].isWhitespace() || xml[nameEnd] == '>')) {
            return closeStart
        }
        closeStart = xml.indexOf("</$qualifiedName", closeStart + 2)
    }
    return -1
}

internal fun fb2MarkupToText(markup: String): String {
    val withLineBreaks = markup
        .replace(Regex("<!\\[CDATA\\[(.*?)]]>", setOf(RegexOption.DOT_MATCHES_ALL))) { it.groupValues[1] }
        .replace(Regex("<(?:[\\w.-]+:)?empty-line\\b[^>]*/\\s*>", RegexOption.IGNORE_CASE), "\n\n")
        .replace(Regex("<br\\b[^>]*/?\\s*>", RegexOption.IGNORE_CASE), "\n")
        .replace(
            Regex("</?(?:[\\w.-]+:)?(?:p|title|subtitle|section|v|stanza|text-author|date|epigraph|cite|poem)\\b[^>]*>", RegexOption.IGNORE_CASE),
            "\n\n"
        )
        .replace(Regex("<[^>]*>"), "")
    return decodeFb2Entities(withLineBreaks)
        .replace('\r', '\n')
        .replace(Regex("[\\t ]+"), " ")
        .replace(Regex(" *\n *"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

internal fun decodeFb2Entities(text: String): String {
    val namedEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "ensp" to " ", "emsp" to "  ", "thinsp" to " ",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "laquo" to "«", "raquo" to "»",
        "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’",
        "copy" to "©", "reg" to "®", "trade" to "™", "euro" to "€", "bull" to "•",
        "sect" to "§", "para" to "¶", "deg" to "°", "plusmn" to "±", "times" to "×", "divide" to "÷"
    )
    return Regex("&(#x[0-9a-fA-F]+|#\\d+|[A-Za-z]+);").replace(text) { match ->
        val value = match.groupValues[1]
        when {
            value.startsWith("#x", ignoreCase = true) -> value.drop(2).toIntOrNull(16)?.let(::codePointToString)
            value.startsWith('#') -> value.drop(1).toIntOrNull()?.let(::codePointToString)
            else -> namedEntities[value]
        } ?: match.value
    }
}

internal fun codePointToString(codePoint: Int): String = when {
    codePoint in 0..0xFFFF -> codePoint.toChar().toString()
    codePoint in 0x10000..0x10FFFF -> {
        val adjusted = codePoint - 0x10000
        charArrayOf(
            (0xD800 + (adjusted shr 10)).toChar(),
            (0xDC00 + (adjusted and 0x3FF)).toChar()
        ).concatToString()
    }
    else -> "�"
}

internal fun paginateFb2(
    content: String,
    pageCharacterLimit: Int = MAX_PAGE_CHARACTERS
): List<Fb2Page> {
    val safePageCharacterLimit = pageCharacterLimit.coerceAtLeast(100)
    val paragraphs = mutableListOf<Pair<Int, String>>()
    var paragraphStart = 0
    fun addParagraph(startIndex: Int, endIndex: Int) {
        var start = startIndex
        var end = endIndex
        while (start < end && content[start].isWhitespace()) start++
        while (end > start && content[end - 1].isWhitespace()) end--
        if (start < end) paragraphs += start to content.substring(start, end)
    }
    FB2_PARAGRAPH_SEPARATOR.findAll(content).forEach { match ->
        addParagraph(paragraphStart, match.range.first)
        paragraphStart = match.range.last + 1
    }
    addParagraph(paragraphStart, content.length)

    val chunks = mutableListOf<Fb2Page>()
    paragraphs.forEach { (startOffset, paragraph) ->
        var chunkStart = 0
        while (paragraph.length - chunkStart > safePageCharacterLimit) {
            var chunkEnd = chunkStart + safePageCharacterLimit
            val wordBreak = paragraph.lastIndexOf(' ', chunkEnd)
            if (wordBreak > chunkStart + safePageCharacterLimit / 2) chunkEnd = wordBreak
            var chunkTextEnd = chunkEnd
            while (chunkTextEnd > chunkStart && paragraph[chunkTextEnd - 1].isWhitespace()) chunkTextEnd--
            chunks += Fb2Page(startOffset + chunkStart, paragraph.substring(chunkStart, chunkTextEnd))
            chunkStart = chunkEnd
            while (chunkStart < paragraph.length && paragraph[chunkStart].isWhitespace()) chunkStart++
        }
        if (chunkStart < paragraph.length) {
            chunks += Fb2Page(startOffset + chunkStart, paragraph.substring(chunkStart).trim())
        }
    }

    val pages = mutableListOf<Fb2Page>()
    var currentPage = ""
    var currentPageStartOffset = 0
    chunks.forEach { chunk ->
        if (currentPage.isNotEmpty() && currentPage.length + chunk.text.length + 2 > safePageCharacterLimit) {
            pages += Fb2Page(currentPageStartOffset, currentPage)
            currentPage = ""
        }
        if (currentPage.isEmpty()) currentPageStartOffset = chunk.startOffset
        currentPage = if (currentPage.isEmpty()) chunk.text else "$currentPage\n\n${chunk.text}"
    }
    if (currentPage.isNotEmpty()) pages += Fb2Page(currentPageStartOffset, currentPage)
    return pages.ifEmpty { listOf(Fb2Page(0, content)) }
}

internal fun averageFb2ParagraphLength(content: String): Float {
    val paragraphCount = FB2_PARAGRAPH_SEPARATOR.findAll(content).count() + 1
    return (content.length.toFloat() / paragraphCount).coerceAtLeast(1f)
}
