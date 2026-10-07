package com.github.gavr123456789.katana.utils

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Code(val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
    data class Image(val alt: String, val source: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class ListBlock(val ordered: Boolean, val items: List<MarkdownListItem>) : MarkdownBlock
}

sealed interface MarkdownInlinePart {
    data class Text(val value: String) : MarkdownInlinePart
    data class ImageReference(val alt: String, val source: String) : MarkdownInlinePart
}

private val inlineImagePattern = Regex("!\\[([^\\]]*)\\]\\(([^)]+)\\)")

fun parseMarkdownInlineParts(value: String): List<MarkdownInlinePart> {
    val parts = mutableListOf<MarkdownInlinePart>()
    var cursor = 0
    var index = 0
    var codeDelimiterLength = 0

    while (index < value.length) {
        if (value[index] == '`' && !isMarkdownEscaped(value, index)) {
            val delimiterLength = backtickRunLength(value, index)
            if (codeDelimiterLength == 0) {
                if (hasClosingBacktickRun(value, index + delimiterLength, delimiterLength)) {
                    codeDelimiterLength = delimiterLength
                }
            } else if (delimiterLength == codeDelimiterLength) {
                codeDelimiterLength = 0
            }
            index += delimiterLength
            continue
        }

        if (codeDelimiterLength == 0 && value[index] == '!' && !isMarkdownEscaped(value, index)) {
            val match = inlineImagePattern.find(value, index)
            if (match?.range?.first == index) {
                if (index > cursor) parts += MarkdownInlinePart.Text(value.substring(cursor, index))
                parts += MarkdownInlinePart.ImageReference(
                    alt = match.groupValues[1],
                    source = match.groupValues[2].trim()
                )
                index = match.range.last + 1
                cursor = index
                continue
            }
        }

        index++
    }

    if (cursor < value.length || parts.isEmpty()) parts += MarkdownInlinePart.Text(value.substring(cursor))
    return parts
}

private fun isMarkdownEscaped(value: String, index: Int): Boolean {
    var backslashCount = 0
    var cursor = index - 1
    while (cursor >= 0 && value[cursor] == '\\') {
        backslashCount++
        cursor--
    }
    return backslashCount % 2 == 1
}

private fun backtickRunLength(value: String, start: Int): Int {
    var end = start
    while (end < value.length && value[end] == '`') end++
    return end - start
}

private fun hasClosingBacktickRun(value: String, start: Int, delimiterLength: Int): Boolean {
    var index = start
    while (index < value.length) {
        if (value[index] == '`' && !isMarkdownEscaped(value, index)) {
            val runLength = backtickRunLength(value, index)
            if (runLength == delimiterLength) return true
            index += runLength
        } else {
            index++
        }
    }
    return false
}

data class MarkdownListItem(
    val marker: String,
    val text: String,
    val nestedLists: List<MarkdownBlock.ListBlock> = emptyList()
)

private data class ListMarker(
    val indent: Int,
    val ordered: Boolean,
    val marker: String,
    val text: String
)

private val imagePattern = Regex("^!\\[([^\\]]*)\\]\\((.+)\\)$")
private val orderedMarkerPattern = Regex("^(\\d+)[.)]\\s+(.+)$")
private val tableDividerPattern = Regex("^:?-{3,}:?$")

/** Parses the safe block subset used by editable and keyboard Markdown previews. */
fun parseMarkdownDocument(source: String): List<MarkdownBlock> {
    val lines = source.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var index = 0

    while (index < lines.size) {
        val line = lines[index]
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> index++
            isCodeFence(trimmed) -> {
                index++
                val code = mutableListOf<String>()
                while (index < lines.size && !isCodeFence(lines[index].trim())) {
                    code += lines[index]
                    index++
                }
                if (index < lines.size) index++
                blocks += MarkdownBlock.Code(code.joinToString("\n"))
            }
            trimmed in setOf("---", "***", "___") -> {
                blocks += MarkdownBlock.HorizontalRule
                index++
            }
            headingContent(trimmed) != null -> {
                val (level, text) = headingContent(trimmed)!!
                blocks += MarkdownBlock.Heading(level, text)
                index++
            }
            trimmed.startsWith(">") -> {
                val quote = mutableListOf<String>()
                while (index < lines.size && lines[index].trim().startsWith(">")) {
                    quote += lines[index].trim().removePrefix(">").removePrefix(" ")
                    index++
                }
                blocks += MarkdownBlock.Quote(quote.joinToString(" "))
            }
            imagePattern.matchEntire(trimmed) != null -> {
                val image = imagePattern.matchEntire(trimmed)!!
                blocks += MarkdownBlock.Image(image.groupValues[1], image.groupValues[2].trim())
                index++
            }
            isTableHeader(lines, index) -> {
                val headers = splitTableRow(lines[index])
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size && lines[index].isNotBlank() && '|' in lines[index]) {
                    rows += fitTableRow(splitTableRow(lines[index]), headers.size)
                    index++
                }
                blocks += MarkdownBlock.Table(headers, rows)
            }
            parseListMarker(line) != null -> {
                val first = parseListMarker(line)!!
                val (list, nextIndex) = parseList(lines, index, first.indent, first.ordered)
                blocks += list
                index = if (nextIndex > index) nextIndex else index + 1
            }
            else -> {
                val paragraph = mutableListOf(line.trim())
                index++
                while (index < lines.size && !startsBlock(lines, index)) {
                    if (lines[index].isNotBlank()) paragraph += lines[index].trim()
                    index++
                }
                blocks += MarkdownBlock.Paragraph(paragraph.joinToString(" "))
            }
        }
    }

    return blocks
}

private fun parseList(
    lines: List<String>,
    startIndex: Int,
    indent: Int,
    ordered: Boolean
): Pair<MarkdownBlock.ListBlock, Int> {
    val items = mutableListOf<MarkdownListItem>()
    var index = startIndex

    while (index < lines.size) {
        if (lines[index].isBlank()) {
            var next = index + 1
            while (next < lines.size && lines[next].isBlank()) next++
            val nextMarker = lines.getOrNull(next)?.let(::parseListMarker)
            if (nextMarker != null && nextMarker.indent >= indent) {
                index++
                continue
            }
            break
        }

        val marker = parseListMarker(lines[index]) ?: break
        when {
            marker.indent < indent -> break
            marker.indent > indent -> {
                if (items.isEmpty()) break
                val (nested, nextIndex) = parseList(lines, index, marker.indent, marker.ordered)
                val lastIndex = items.lastIndex
                items[lastIndex] = items[lastIndex].copy(
                    nestedLists = items[lastIndex].nestedLists + nested
                )
                index = nextIndex
            }
            marker.ordered != ordered -> break
            else -> {
                items += MarkdownListItem(marker.marker, marker.text)
                index++
            }
        }
    }

    return MarkdownBlock.ListBlock(ordered, items) to index
}

private fun parseListMarker(line: String): ListMarker? {
    var charIndex = 0
    var indent = 0
    while (charIndex < line.length && (line[charIndex] == ' ' || line[charIndex] == '\t')) {
        indent += if (line[charIndex] == '\t') 4 else 1
        charIndex++
    }

    val content = line.substring(charIndex)
    if (content.length >= 2 && content[0] in "-*+" && content[1].isWhitespace()) {
        return ListMarker(indent, false, "•", content.substring(2).trim())
    }

    val ordered = orderedMarkerPattern.matchEntire(content) ?: return null
    return ListMarker(indent, true, ordered.groupValues[1] + ".", ordered.groupValues[2].trim())
}

private fun startsBlock(lines: List<String>, index: Int): Boolean {
    val trimmed = lines[index].trim()
    return trimmed.isEmpty() ||
        isCodeFence(trimmed) ||
        trimmed in setOf("---", "***", "___") ||
        headingContent(trimmed) != null ||
        trimmed.startsWith(">") ||
        imagePattern.matches(trimmed) ||
        parseListMarker(lines[index]) != null ||
        isTableHeader(lines, index)
}

private fun headingContent(line: String): Pair<Int, String>? {
    val level = line.takeWhile { it == '#' }.length
    if (level !in 1..6 || line.getOrNull(level) != ' ') return null
    return level to line.drop(level).trim()
}

private fun isCodeFence(line: String): Boolean =
    line.length >= 3 && line.take(3).all { it.code == 96 }

private fun isTableHeader(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size || '|' !in lines[index] || '|' !in lines[index + 1]) return false
    val headers = splitTableRow(lines[index])
    val dividers = splitTableRow(lines[index + 1])
    return headers.isNotEmpty() &&
        headers.size == dividers.size &&
        dividers.all { tableDividerPattern.matches(it.replace(" ", "")) }
}

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map(String::trim)

private fun fitTableRow(cells: List<String>, size: Int): List<String> =
    (0 until size).map { cells.getOrElse(it) { "" } }
