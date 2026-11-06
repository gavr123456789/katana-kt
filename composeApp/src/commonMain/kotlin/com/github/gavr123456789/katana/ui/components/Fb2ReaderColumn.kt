package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.CloseFullscreen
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalDensity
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
import com.github.gavr123456789.katana.contentIdentity
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PAGE_CHARACTERS = 1000
private val FB2_PARAGRAPH_SEPARATOR = Regex("\n\\s*\n+")

private data class Fb2Book(
    val title: String,
    val authors: String?,
    val content: String,
    val isComplete: Boolean
)

private data class Fb2Page(
    val startOffset: Int,
    val text: String
)

private data class Fb2Source(
    val title: String,
    val authors: String?,
    val bodyMarkup: String
)

private data class Fb2InitialPage(
    val identity: String,
    val source: Fb2Source,
    val initialContent: String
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
    isExpanded: Boolean = false,
    onCloseRequest: (() -> Unit)?,
    onDuplicateRequest: (() -> Unit)?,
    canClose: Boolean,
    keyboardShortcutsEnabled: Boolean,
    savedMediaProgress: Map<String, MediaProgress>,
    onMediaProgressChanged: (String, MediaProgress) -> Unit
) {
    var loadState by remember(path) { mutableStateOf(Fb2LoadState()) }
    var pageIndex by remember(path) { mutableIntStateOf(0) }
    var pageCount by remember(path) { mutableIntStateOf(1) }
    var characterOffset by remember(path) { mutableIntStateOf(0) }
    var currentPageCharacterOffset by remember(path) { mutableIntStateOf(0) }
    var pageOffsets by remember(path) { mutableStateOf(listOf(0)) }
    var fileIdentity by remember(path) { mutableStateOf<String?>(null) }
    val focusRequester = remember(path) { FocusRequester() }
    val book = loadState.book

    LaunchedEffect(path, fileSystemProvider) {
        loadState = Fb2LoadState()
        pageIndex = 0
        pageCount = 1
        characterOffset = 0
        currentPageCharacterOffset = 0
        pageOffsets = listOf(0)
        fileIdentity = null
        try {
            val initial = withContext(Dispatchers.Default) {
                val bytes = fileSystemProvider.readBytes(path)
                val identity = contentIdentity(bytes)
                val source = extractFb2Source(bytes.decodeToString(), fileName)
                Fb2InitialPage(identity, source, extractFirstFb2Page(source.bodyMarkup))
            }
            loadState = Fb2LoadState(
                book = Fb2Book(
                    title = initial.source.title,
                    authors = initial.source.authors,
                    content = initial.initialContent,
                    isComplete = false
                )
            )
            fileIdentity = initial.identity
            focusRequester.requestFocus()
            withFrameNanos { }
            val book = withContext(Dispatchers.Default) { parseFb2(initial.source) }
            val savedProgress = savedMediaProgress[initial.identity]
            pageIndex = (savedProgress?.fb2PageIndex ?: 0).coerceAtLeast(0)
            characterOffset = savedProgress?.fb2CharacterOffset
                ?: (savedProgress?.fb2PageIndex ?: 0) * MAX_PAGE_CHARACTERS
            loadState = Fb2LoadState(isLoading = false, book = book)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            loadState = Fb2LoadState(isLoading = false, error = error.message ?: "Could not open this FB2 book")
        }
    }

    LaunchedEffect(fileIdentity, pageIndex, currentPageCharacterOffset, book?.isComplete) {
        val identity = fileIdentity ?: return@LaunchedEffect
        if (book?.isComplete == true) {
            onMediaProgressChanged(
                identity,
                MediaProgress(
                    fb2PageIndex = pageIndex,
                    fb2CharacterOffset = currentPageCharacterOffset
                )
            )
        }
    }

    val movePage: (Int) -> Unit = { change ->
        val lastIndex = (pageCount - 1).coerceAtLeast(0)
        val nextPageIndex = (pageIndex + change).coerceIn(0, lastIndex)
        pageIndex = nextPageIndex
        characterOffset = pageOffsets.getOrElse(nextPageIndex) { currentPageCharacterOffset }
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
                        start = dimensions.rowHorizontalPadding,
                        end = dimensions.rowHorizontalPadding + dimensions.scrollbarClearance,
                        top = dimensions.rowVerticalPadding,
                        bottom = dimensions.rowVerticalPadding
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
                        IconButton(
                            onClick = onExpandClick,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                                contentDescription = if (isExpanded) "Collapse preview" else "Expand preview"
                            )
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
                        if (!book.authors.isNullOrBlank()) {
                            Text(
                                text = book.authors,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val density = LocalDensity.current
                            val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Serif,
                                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.35f
                            )
                            val fontSizePx = with(density) { bodyStyle.fontSize.toPx() }.coerceAtLeast(1f)
                            val lineHeightPx = with(density) { bodyStyle.lineHeight.toPx() }.coerceAtLeast(1f)
                            val contentWidthPx = with(density) {
                                maxWidth.toPx() - 40.dp.toPx()
                            }.coerceAtLeast(fontSizePx)
                            val contentHeightPx = with(density) {
                                maxHeight.toPx() - 24.dp.toPx()
                            }.coerceAtLeast(lineHeightPx)
                            val charactersPerLine = (contentWidthPx / (fontSizePx * 0.52f))
                                .toInt()
                                .coerceAtLeast(1)
                            val linesPerPage = (contentHeightPx / lineHeightPx)
                                .toInt()
                                .coerceAtLeast(1)
                            val averageParagraphLength = remember(book.content) {
                                averageFb2ParagraphLength(book.content)
                            }
                            val estimatedCharactersPerPage = linesPerPage.toFloat() /
                                (1f / charactersPerLine + 1f / averageParagraphLength)
                            val pageCharacterLimit = (estimatedCharactersPerPage * 0.9f)
                                .toInt()
                                .coerceAtLeast(100)
                            val pages = remember(book.content, pageCharacterLimit) {
                                paginateFb2(book.content, pageCharacterLimit)
                            }
                            val visiblePageIndex = if (book.isComplete) {
                                pages.indexOfLast { it.startOffset <= characterOffset }.coerceAtLeast(0)
                            } else {
                                pageIndex.coerceIn(0, pages.lastIndex)
                            }
                            SideEffect {
                                pageCount = pages.size
                                pageIndex = visiblePageIndex
                                pageOffsets = pages.map(Fb2Page::startOffset)
                                currentPageCharacterOffset = pages[visiblePageIndex].startOffset
                                if (characterOffset > book.content.length) characterOffset = book.content.length
                            }
                            key(pageCharacterLimit, visiblePageIndex) {
                                SelectionContainer(
                                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = pages[visiblePageIndex].text,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                                        style = bodyStyle
                                    )
                                }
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
                                    "${pageIndex + 1} / $pageCount"
                                } else {
                                    "${pageIndex + 1} / …"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                            IconButton(
                                onClick = { movePage(1) },
                                enabled = book.isComplete && pageIndex < pageCount - 1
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
    return Fb2Book(source.title, source.authors, content, isComplete = true)
}

private fun extractFirstFb2Page(markup: String): String {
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

private fun paginateFb2(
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

private fun averageFb2ParagraphLength(content: String): Float {
    val paragraphCount = FB2_PARAGRAPH_SEPARATOR.findAll(content).count() + 1
    return (content.length.toFloat() / paragraphCount).coerceAtLeast(1f)
}
