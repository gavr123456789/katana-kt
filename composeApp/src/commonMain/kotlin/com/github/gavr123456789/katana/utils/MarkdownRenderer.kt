package com.github.gavr123456789.katana.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp

/** Builds styled inline text; active links are restricted to HTTP(S) URLs. */
fun renderMarkdown(source: String): AnnotatedString {
    val result = AnnotatedString.Builder()
    var inCodeBlock = false

    source.lineSequence().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            inCodeBlock = !inCodeBlock
        } else if (inCodeBlock) {
            result.pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x12000000)))
            result.append(line)
            result.pop()
        } else when {
            trimmed.isEmpty() -> Unit
            trimmed in setOf("---", "***", "___") -> result.append("────────────────────")
            headingContent(trimmed) != null -> {
                val (level, content) = headingContent(trimmed)!!
                result.pushStyle(
                    SpanStyle(
                        fontSize = (24 - (level - 1) * 2).sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                result.appendInline(content)
                result.pop()
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                result.append("• ")
                result.appendInline(trimmed.drop(2).trim())
            }
            orderedListContent(trimmed) != null -> {
                val (number, content) = orderedListContent(trimmed)!!
                result.append("$number. ")
                result.appendInline(content)
            }
            trimmed.startsWith("> ") -> {
                result.pushStyle(SpanStyle(color = Color(0xFF78909C), fontStyle = FontStyle.Italic))
                result.append("│ ")
                result.appendInline(trimmed.drop(2).trim())
                result.pop()
            }
            else -> result.appendInline(line)
        }
        result.append("\n")
    }

    return result.toAnnotatedString()
}

private fun headingContent(line: String): Pair<Int, String>? {
    val level = line.takeWhile { it == '#' }.length
    if (level !in 1..6 || line.getOrNull(level) != ' ') return null
    return level to line.drop(level).trim()
}

private fun orderedListContent(line: String): Pair<String, String>? {
    val separator = line.indexOf(". ")
    if (separator <= 0) return null
    val number = line.substring(0, separator)
    if (number.any { !it.isDigit() }) return null
    return number to line.substring(separator + 2).trim()
}

fun renderMarkdownInline(value: String): AnnotatedString =
    AnnotatedString.Builder().apply { appendInline(value) }.toAnnotatedString()

fun renderMarkdownInlineLink(label: String, url: String): AnnotatedString {
    if (!url.startsWith("https://", ignoreCase = true) &&
        !url.startsWith("http://", ignoreCase = true)
    ) return renderMarkdownInline(label)

    return AnnotatedString.Builder().apply {
        pushStyle(
            SpanStyle(
                color = Color(0xFF4169A1),
                textDecoration = TextDecoration.Underline
            )
        )
        pushLink(LinkAnnotation.Url(url = url))
        appendInline(label)
        pop()
        pop()
    }.toAnnotatedString()
}

private fun AnnotatedString.Builder.appendInline(value: String) {
    var index = 0
    while (index < value.length) {
        val doubleMarker = value.substring(index).take(2)
        if (doubleMarker == "**" || doubleMarker == "__") {
            val closing = value.indexOf(doubleMarker, index + 2)
            if (closing >= 0) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                appendInline(value.substring(index + 2, closing))
                pop()
                index = closing + 2
                continue
            }
        }

        if (value[index] == '`') {
            val closing = value.indexOf('`', index + 1)
            if (closing > index + 1) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x12000000)))
                append(value.substring(index + 1, closing))
                pop()
                index = closing + 1
                continue
            }
        }

        if (value[index] == '[') {
            val labelEnd = value.indexOf("](", index + 1)
            val linkEnd = if (labelEnd >= 0) value.indexOf(')', labelEnd + 2) else -1
            if (labelEnd >= 0 && linkEnd > labelEnd + 2) {
                val url = value.substring(labelEnd + 2, linkEnd).trim()
                if (url.startsWith("https://", ignoreCase = true) ||
                    url.startsWith("http://", ignoreCase = true)
                ) {
                    pushStyle(
                        SpanStyle(
                            color = Color(0xFF4169A1),
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    pushLink(LinkAnnotation.Url(url = url))
                    appendInline(value.substring(index + 1, labelEnd))
                    pop()
                    pop()
                    index = linkEnd + 1
                    continue
                }
            }
        }

        val marker = value[index]
        if (marker == '*' || marker == '_') {
            val closing = value.indexOf(marker, index + 1)
            if (closing > index + 1) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInline(value.substring(index + 1, closing))
                pop()
                index = closing + 1
                continue
            }
        }

        append(value[index])
        index++
    }
}
