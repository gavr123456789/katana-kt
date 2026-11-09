package com.github.gavr123456789.katana.utils

// helpers to switch task markers in plain markdown text
private val taskMarkerRegex = Regex("""\[[ xX]]""")

// finds the line number that holds the marker at this offset
fun markdownTaskLineIndex(source: String, offset: Int): Int {
    if (offset < 0 || offset >= source.length) return -1
    val marker = source.substring(offset, (offset + 3).coerceAtMost(source.length))
    if (marker !in setOf("[ ]", "[x]", "[X]")) return -1
    return source.substring(0, offset).count { it == '\n' }
}

// switches the marker in the given line and returns the new text or null when nothing to switch
fun toggleMarkdownTaskMarker(source: String, lineIndex: Int): String? {
    val lines = source.split("\n").toMutableList()
    if (lineIndex !in lines.indices) return null
    val line = lines[lineIndex]
    val match = taskMarkerRegex.find(line) ?: return null
    val marker = match.value
    val next = when (marker) {
        "[ ]" -> "[x]"
        else -> "[ ]"
    }
    lines[lineIndex] = line.replaceRange(match.range, next)
    return lines.joinToString("\n")
}
