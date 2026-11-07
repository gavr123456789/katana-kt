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
            Fb2ReaderHeader(
                title = book?.title ?: fileName,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                onHeaderRightClick = onHeaderRightClick,
                dimensions = dimensions,
                isExpanded = isExpanded,
                onExpandClick = onExpandClick,
                onDuplicateRequest = onDuplicateRequest,
                canClose = canClose,
                onCloseRequest = onCloseRequest
            )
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
                loadState.isLoading -> CenterMessage { CircularProgressIndicator() }
                loadState.error != null -> CenterMessage(detail = loadState.error)
            }
        }
    }
}
