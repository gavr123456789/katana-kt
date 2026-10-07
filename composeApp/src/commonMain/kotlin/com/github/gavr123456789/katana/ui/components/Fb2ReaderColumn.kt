package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PAGE_CHARACTERS = 1000

private data class Fb2Book(
    val title: String,
    val authors: String?,
    val pages: List<String>,
    val isComplete: Boolean
)

private data class Fb2Source(
    val title: String,
    val authors: String?,
    val bodyMarkup: String
)

private data class Fb2InitialPage(
    val source: Fb2Source,
    val firstPage: String
)

private data class Fb2LoadState(
    val isLoading: Boolean = true,
    val book: Fb2Book? = null,
    val error: String? = null
)

private data class Fb2XmlElement(
    val attributes: String,
    val content: String
)

@Composable
fun Fb2ReaderColumn(
    path: String,
    fileName: String,
    fileSystemProvider: FileSystemProvider,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: (() -> Unit)?,
    onDuplicateRequest: (() -> Unit)?,
    canClose: Boolean,
    keyboardShortcutsEnabled: Boolean
) {
    var loadState by remember(path) { mutableStateOf(Fb2LoadState()) }
    var pageIndex by remember(path) { mutableIntStateOf(0) }
    val focusRequester = remember(path) { FocusRequester() }
    val book = loadState.book

    LaunchedEffect(path, fileSystemProvider) {
        loadState = Fb2LoadState()
        pageIndex = 0
        try {
            val initial = withContext(Dispatchers.Default) {
                val source = extractFb2Source(fileSystemProvider.readText(path), fileName)
                Fb2InitialPage(source, extractFirstFb2Page(source.bodyMarkup))
            }
            loadState = Fb2LoadState(
                book = Fb2Book(
                    title = initial.source.title,
                    authors = initial.source.authors,
                    pages = listOf(initial.firstPage),
                    isComplete = false
                )
            )
            focusRequester.requestFocus()
            withFrameNanos { }
            val book = withContext(Dispatchers.Default) { parseFb2(initial.source) }
            loadState = Fb2LoadState(isLoading = false, book = book)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            loadState = Fb2LoadState(isLoading = false, error = error.message ?: "Could not open this FB2 book")
        }
    }

    val movePage: (Int) -> Unit = { change ->
        val lastIndex = (book?.pages?.lastIndex ?: 0).coerceAtLeast(0)
        pageIndex = (pageIndex + change).coerceIn(0, lastIndex)
    }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else if (event.key == Key.PageUp || event.key == Key.DirectionLeft) {
            movePage(-1)
            true
        } else if (event.key == Key.PageDown || event.key == Key.DirectionRight) {
            movePage(1)
            true
        } else {
            when (previewColumnKeyboardCommand(
                key = event.key,
                shiftPressed = event.isShiftPressed,
                ctrlPressed = event.isCtrlPressed,
                metaPressed = event.isMetaPressed,
                altPressed = event.isAltPressed,
                isAudioPreview = false
            )) {
                PreviewColumnKeyboardCommand.CLOSE -> {
                    onCloseRequest?.invoke()
                    onCloseRequest != null
                }
                PreviewColumnKeyboardCommand.TOGGLE_EXPANSION -> {
                    onExpandClick()
                    true
                }
                else -> false
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent(onPreviewKeyEvent)
            .focusable(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .treeHeaderReorderDrag(treeIndex, onTreeDragChanged)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    onHeaderRightClick()
                                }
                            }
                        }
                    },
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = dimensions.rowHorizontalPadding,
                        vertical = dimensions.rowVerticalPadding
                    ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = book?.title ?: fileName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                        maxLines = 1
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onExpandClick, modifier = Modifier.size(dimensions.headerButtonSize)) {
                            Icon(Icons.Filled.OpenInFull, contentDescription = "Expand")
                        }
                        IconButton(
                            onClick = { onDuplicateRequest?.invoke() },
                            enabled = onDuplicateRequest != null,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate book column")
                        }
                        IconButton(
                            onClick = { onCloseRequest?.invoke() },
                            enabled = canClose && onCloseRequest != null,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close book column")
                        }
                    }
                }
            }
            HorizontalDivider()
            when {
                book != null -> {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        ) {
                            if (!book.authors.isNullOrBlank()) {
                                Text(
                                    text = book.authors,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SelectionContainer {
                                Text(
                                    text = book.pages[pageIndex],
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = FontFamily.Serif,
                                        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.35f
                                    )
                                )
                            }
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { movePage(-1) }, enabled = pageIndex > 0) {
                                Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous page")
                            }
                            Text(
                                text = if (book.isComplete) {
                                    "${pageIndex + 1} / ${book.pages.size}"
                                } else {
                                    "${pageIndex + 1} / …"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                            IconButton(
                                onClick = { movePage(1) },
                                enabled = book.isComplete && pageIndex < book.pages.lastIndex
                            ) {
                                Icon(Icons.Filled.ChevronRight, contentDescription = "Next page")
                            }
                            if (!book.isComplete) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }
                loadState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                loadState.error != null -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(loadState.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun extractFb2Source(xml: String, fileName: String): Fb2Source {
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

private fun parseFb2(source: Fb2Source): Fb2Book {
    val content = fb2MarkupToText(source.bodyMarkup)
    require(content.isNotBlank()) { "This FB2 file contains no readable text" }
    return Fb2Book(source.title, source.authors, paginateFb2(content), isComplete = true)
}

private fun extractFirstFb2Page(markup: String): String {
    var prefixLength = minOf(markup.length, MAX_PAGE_CHARACTERS)
    while (true) {
        val content = fb2MarkupToText(markup.substring(0, prefixLength))
        if (content.isNotBlank() && (content.length >= MAX_PAGE_CHARACTERS || prefixLength == markup.length)) {
            return paginateFb2(content).first()
        }
        if (prefixLength == markup.length) {
            require(content.isNotBlank()) { "This FB2 file contains no readable text" }
            return content
        }
        prefixLength = minOf(markup.length, prefixLength * 2)
    }
}

private fun findFb2Elements(xml: String, targetTag: String): List<Fb2XmlElement> {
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

private fun findFb2ClosingTag(xml: String, qualifiedName: String, fromIndex: Int): Int {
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

private fun fb2MarkupToText(markup: String): String {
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

private fun decodeFb2Entities(text: String): String {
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

private fun codePointToString(codePoint: Int): String = when {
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

private fun paginateFb2(content: String): List<String> {
    val paragraphs = content.split(Regex("\n\\s*\n+"))
        .map(String::trim)
        .filter(String::isNotEmpty)
    val pages = mutableListOf<String>()
    var currentPage = ""
    paragraphs.forEach { paragraph ->
        val chunks = if (paragraph.length <= MAX_PAGE_CHARACTERS) {
            listOf(paragraph)
        } else {
            paragraph.chunked(MAX_PAGE_CHARACTERS)
        }
        chunks.forEach { chunk ->
            if (currentPage.isNotEmpty() && currentPage.length + chunk.length + 2 > MAX_PAGE_CHARACTERS) {
                pages += currentPage
                currentPage = ""
            }
            currentPage = if (currentPage.isEmpty()) chunk else "$currentPage\n\n$chunk"
        }
    }
    if (currentPage.isNotEmpty()) pages += currentPage
    return pages.ifEmpty { listOf(content) }
}
