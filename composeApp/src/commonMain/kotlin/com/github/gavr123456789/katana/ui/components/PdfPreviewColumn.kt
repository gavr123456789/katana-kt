package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.contentIdentity
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.models.ReaderFocusStage
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kitepdf.core.KiteBookmark
import io.github.yuroyami.kitepdf.core.KiteDocument
import io.github.yuroyami.kitepdf.core.KiteLocation
import io.github.yuroyami.kitepdf.core.KiteOutlineItem
import io.github.yuroyami.kitepdf.compose.KiteDocLayout
import io.github.yuroyami.kitepdf.compose.KiteDocView
import io.github.yuroyami.kitepdf.compose.KiteDocViewState
import io.github.yuroyami.kitepdf.compose.KiteDocViewColors
import io.github.yuroyami.kitepdf.compose.KiteNavigationControls
import io.github.yuroyami.kitepdf.compose.KitePageIndicator
import io.github.yuroyami.kitepdf.compose.KiteThumbnailStrip
import io.github.yuroyami.kitepdf.compose.KiteRenderSpec
import io.github.yuroyami.kitepdf.compose.KiteScrollPosition
import io.github.yuroyami.kitepdf.compose.KiteSelectionMenu
import io.github.yuroyami.kitepdf.compose.KiteSelectionMenuItem
import io.github.yuroyami.kitepdf.compose.KiteZoomSpec
import io.github.yuroyami.kitepdf.core.KiteSearchHit
import io.github.yuroyami.kitepdf.core.render.ReaderTheme
import io.github.yuroyami.kitepdf.epub.EpubDocument
import io.github.yuroyami.kitepdf.text.search
import io.github.yuroyami.kitepdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private data class DocumentPreviewLoadResult(
    val document: KiteDocument? = null,
    val identity: String? = null,
    val initialBookmark: KiteBookmark? = null,
    val initialPosition: KiteScrollPosition? = null,
    val error: String? = null
)

private enum class DocumentViewMode(val label: String, val tooltip: String) {
    CONTINUOUS("C", "continuous vertical pages"),
    PAGED("P", "paged vertical pages"),
    HORIZONTAL("H", "paged horizontal pages"),
    SPREAD("2", "two page spread")
}

private enum class ReaderThemeMode(val label: String, val tooltip: String) {
    LIGHT("L", "light reading theme"),
    DARK("D", "dark reading theme"),
    SEPIA("S", "sepia reading theme")
}

/** preview for pdf and epub documents with a reusable entry list when an outline exists */
@Composable
fun PdfPreviewColumn(
    path: String,
    fileName: String,
    fileSystemProvider: FileSystemProvider,
    isExpanded: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    keyboardShortcutsEnabled: Boolean,
    keyboardFocusStage: ReaderFocusStage? = null,
    onKeyboardOutlineLeft: () -> Unit = {},
    savedMediaProgress: Map<String, MediaProgress>,
    onMediaProgressChanged: (String, MediaProgress) -> Unit
) {
    var loadedDocument by remember(path) { mutableStateOf<DocumentPreviewLoadResult?>(null) }
    var viewMode by remember(path) { mutableStateOf(DocumentViewMode.PAGED) }
    var showPageIndicator by remember(path) { mutableStateOf(true) }
    var showNavigationControls by remember(path) { mutableStateOf(false) }
    var showThumbnailStrip by remember(path) { mutableStateOf(false) }
    var themeMode by remember(path) { mutableStateOf(ReaderThemeMode.SEPIA) }
    var selectedEntryId by remember(path) { mutableStateOf<String?>(null) }
    var activeEntryId by remember(path) { mutableStateOf<String?>(null) }
    var keyboardEntryId by remember(path) { mutableStateOf<String?>(null) }
    var isSearchInputFocused by remember(path) { mutableStateOf(false) }
    val progressCallback = rememberUpdatedState(onMediaProgressChanged)
    val document = loadedDocument?.document
    val outlineEntries = remember(document) { documentPreviewEntries(document?.outline.orEmpty()) }
    val outlineTargets = remember(document) { documentPreviewTargets(document?.outline.orEmpty()) }
    val outlineAnchors = remember(document) { documentPreviewAnchors(document?.outline.orEmpty()) }
    val viewerColors = when (themeMode) {
        ReaderThemeMode.LIGHT -> KiteDocViewColors(theme = ReaderTheme.Light)
        ReaderThemeMode.DARK -> KiteDocViewColors(theme = ReaderTheme.Dark)
        ReaderThemeMode.SEPIA -> KiteDocViewColors(theme = ReaderTheme.Sepia)
    }
    val readerLayout = remember(viewMode, document?.metadata?.rightToLeft) {
        when (viewMode) {
            DocumentViewMode.CONTINUOUS -> KiteDocLayout.Continuous(Orientation.Vertical)
            DocumentViewMode.PAGED -> KiteDocLayout.Paged(
                orientation = Orientation.Vertical,
                offscreenPages = 3,
                reverseLayout = document?.metadata?.rightToLeft == true
            )
            DocumentViewMode.HORIZONTAL -> KiteDocLayout.Paged(
                orientation = Orientation.Horizontal,
                offscreenPages = 3,
                reverseLayout = document?.metadata?.rightToLeft == true
            )
            DocumentViewMode.SPREAD -> KiteDocLayout.Spread(
                orientation = Orientation.Horizontal,
                offscreenPages = 3,
                reverseLayout = document?.metadata?.rightToLeft == true
            )
        }
    }
    val selectedTarget = selectedEntryId?.let(outlineTargets::get)
    var viewerState by remember(document, loadedDocument?.identity) {
        mutableStateOf<KiteDocViewState?>(null)
    }

    LaunchedEffect(document, loadedDocument?.identity, selectedTarget) {
        val doc = document ?: return@LaunchedEffect
        val target = selectedTarget
        viewerState = when {
            target != null -> KiteDocViewState(doc, target)
            viewerState != null -> viewerState
            loadedDocument?.initialPosition != null -> KiteDocViewState(doc, loadedDocument!!.initialPosition!!)
            loadedDocument?.initialBookmark != null -> KiteDocViewState(doc, loadedDocument!!.initialBookmark!!)
            else -> KiteDocViewState(doc)
        }
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus, loadedDocument) {
        if (shouldRequestKeyboardFocus && loadedDocument != null && (selectedTarget != null || outlineEntries.isEmpty())) {
            onKeyboardFocusRequestConsumed()
        }
    }

    LaunchedEffect(path, fileSystemProvider) {
        loadedDocument = null
        loadedDocument = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = fileSystemProvider.readBytes(path)
                val identity = contentIdentity(bytes)
                val progress = savedMediaProgress[identity]
                val document: KiteDocument = when {
                    path.endsWith(".epub", ignoreCase = true) -> EpubDocument.open(bytes)
                    else -> PdfDocument.open(bytes)
                }
                val initialBookmark = when {
                    progress?.epubChapter != null -> KiteBookmark.Flow(
                        chapter = progress.epubChapter.coerceAtLeast(0),
                        charOffset = progress.epubCharacterOffset ?: 0,
                        fragment = progress.epubFragment
                    )
                    progress?.pdfPageIndex != null -> KiteBookmark.Page(progress.pdfPageIndex.coerceAtLeast(0))
                    else -> null
                }
                val initialPosition = progress?.pdfPageIndex?.let { page ->
                    KiteScrollPosition(
                        location = KiteLocation(0, page),
                        offsetPx = progress.pdfScrollOffsetPx ?: 0
                    )
                }
                DocumentPreviewLoadResult(
                    document = document,
                    identity = identity,
                    initialBookmark = initialBookmark,
                    initialPosition = if (path.endsWith(".epub", ignoreCase = true)) null else initialPosition
                )
            }.getOrElse { error ->
                DocumentPreviewLoadResult(error = error.message ?: "Could not open this document.")
            }
        }
    }

    LaunchedEffect(viewerState, loadedDocument?.identity) {
        val state = viewerState ?: return@LaunchedEffect
        val identity = loadedDocument?.identity ?: return@LaunchedEffect
        val doc = document ?: return@LaunchedEffect
        snapshotFlow { state.currentScrollPosition }
            .distinctUntilChanged()
            .collect { position ->
                // do not overwrite the saved position before it opens
                if (position.location == KiteLocation.START) return@collect
                val bookmark = runCatching { doc.bookmarkOf(position.location) }.getOrNull()
                progressCallback.value(
                    identity,
                    when (bookmark) {
                        is KiteBookmark.Page -> MediaProgress(
                            pdfPageIndex = position.location.page,
                            pdfScrollOffsetPx = position.offsetPx
                        )
                        is KiteBookmark.Flow -> MediaProgress(
                            epubChapter = bookmark.chapter,
                            epubCharacterOffset = bookmark.charOffset,
                            epubFragment = bookmark.fragment
                        )
                        else -> MediaProgress()
                    }
                )
            }
    }

    val outlineTargetCount = outlineTargets.size
    LaunchedEffect(viewerState, outlineAnchors) {
        val state = viewerState ?: return@LaunchedEffect
        val doc = document ?: return@LaunchedEffect
        snapshotFlow { state.currentScrollPosition }
            .distinctUntilChanged()
            .collect { position ->
                val bookmark = runCatching { doc.bookmarkOf(position.location) }.getOrNull()
                activeEntryId = bookmark?.let { documentPreviewEntryId(it, outlineAnchors) }
            }
    }

    StructuredPreviewColumn(
        path = path,
        title = fileName,
        entries = outlineEntries,
        selectedEntryId = selectedEntryId,
        showContentWithoutSelection = outlineTargetCount == 0,
        isExpanded = isExpanded,
        isTargetSelected = isTargetSelected,
        dimensions = dimensions,
        shape = shape,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        onHeaderClick = onHeaderClick,
        onHeaderRightClick = onHeaderRightClick,
        onExpandClick = onExpandClick,
        onCloseRequest = onCloseRequest,
        onDeleteRequest = onDeleteRequest,
        shouldRequestKeyboardFocus = shouldRequestKeyboardFocus,
        onKeyboardFocusRequestConsumed = onKeyboardFocusRequestConsumed,
        keyboardShortcutsEnabled = keyboardShortcutsEnabled,
        keyboardFocusStage = keyboardFocusStage,
        isTextInputFocused = isSearchInputFocused,
        onKeyboardFocusStageChanged = { stage ->
            if (stage == ReaderFocusStage.OUTLINE) selectedEntryId = null
        },
        onKeyboardFocusedEntryChanged = { id -> keyboardEntryId = id },
        onKeyboardEntryActivated = { id ->
            val targetId = documentPreviewActivationEntryId(id, outlineEntries, outlineTargets)
            if (targetId != null) selectedEntryId = targetId
        },
        onKeyboardContentLeft = {
            selectedEntryId = null
            keyboardEntryId = activeEntryId
        },
        onKeyboardOutlineLeft = onKeyboardOutlineLeft,
        allowEntryPaneCollapse = true,
        showContentBesideEntries = true,
        activeEntryId = keyboardEntryId ?: activeEntryId,
        onEntryClick = { entry ->
            if (outlineTargets.containsKey(entry.id)) selectedEntryId = entry.id
        },
        onBackToEntries = { selectedEntryId = null },
        viewModeLabel = viewMode.label,
        viewModeTooltip = viewMode.tooltip,
        onViewModeClick = {
            val modes = DocumentViewMode.entries
            viewMode = modes[(viewMode.ordinal + 1) % modes.size]
        },
        extraHeaderButtons = listOf(
            "1" to ("page indicator" to showPageIndicator),
            "\u25c0\u25b6" to ("navigation controls" to showNavigationControls),
            "\u25a4" to ("thumbnail strip" to showThumbnailStrip)
        ),
        onExtraHeaderButton = { label ->
            when (label) {
                "1" -> showPageIndicator = !showPageIndicator
                "\u25c0\u25b6" -> showNavigationControls = !showNavigationControls
                "\u25a4" -> showThumbnailStrip = !showThumbnailStrip
            }
        },
        themeLabel = themeMode.label,
        themeTooltip = themeMode.tooltip,
        onThemeClick = {
            val modes = ReaderThemeMode.entries
            themeMode = modes[(themeMode.ordinal + 1) % modes.size]
        },
        content = {
            val currentViewerState = viewerState
            when {
                loadedDocument == null -> CenterProgress()
                loadedDocument?.document == null -> CenterError(
                    title = "Unable to preview document",
                    detail = loadedDocument?.error.orEmpty()
                )
                currentViewerState == null -> CenterProgress()
                else -> DocumentViewer(
                        state = currentViewerState,
                        layout = readerLayout,
                        colors = viewerColors,
                        showPageIndicator = showPageIndicator,
                        showNavigationControls = showNavigationControls,
                        showThumbnailStrip = showThumbnailStrip,
                        requestViewerFocus = selectedTarget != null,
                        onSearchInputFocusedChanged = { focused -> isSearchInputFocused = focused }
                    )
            }
        }
    )
}

@Composable
private fun DocumentViewer(
    state: KiteDocViewState,
    layout: KiteDocLayout,
    colors: KiteDocViewColors,
    showPageIndicator: Boolean,
    showNavigationControls: Boolean,
    showThumbnailStrip: Boolean,
    requestViewerFocus: Boolean = false,
    onSearchInputFocusedChanged: (Boolean) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember(state) { FocusRequester() }
    val searchFocusRequester = remember(state) { FocusRequester() }
    var isSearchVisible by remember(state) { mutableStateOf(false) }
    var searchQuery by remember(state) { mutableStateOf("") }
    var searchHits by remember(state) { mutableStateOf(emptyList<KiteSearchHit>()) }
    var isSearching by remember(state) { mutableStateOf(false) }
    var searchMessage by remember(state) { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(state, requestViewerFocus) {
        if (requestViewerFocus) focusRequester.requestFocus()
    }

    androidx.compose.runtime.LaunchedEffect(isSearchVisible) {
        if (isSearchVisible) searchFocusRequester.requestFocus()
    }

    androidx.compose.runtime.LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            searchHits = emptyList()
            state.searchHighlights = emptyList()
            searchMessage = null
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        searchMessage = null
        delay(250)
        val hits = withContext(Dispatchers.Default) {
            when (val document = state.document) {
                is PdfDocument -> document.search(searchQuery).take(500).toList()
                is EpubDocument -> document.search(searchQuery).take(500).toList()
                else -> emptyList()
            }
        }
        if (searchQuery.isBlank()) return@LaunchedEffect
        searchHits = hits
        state.searchHighlights = hits
        isSearching = false
        searchMessage = when {
            hits.isEmpty() -> "No matches"
            else -> "${hits.size} match${if (hits.size == 1) "" else "es"}"
        }
    }

    val onKeyEvent: (KeyEvent) -> Boolean = { event ->
        when {
            event.type == KeyEventType.KeyDown &&
                (event.isCtrlPressed || event.isMetaPressed) &&
                event.key == Key.F -> {
                isSearchVisible = true
                true
            }
            event.type == KeyEventType.KeyDown &&
                (event.isCtrlPressed || event.isMetaPressed) &&
                event.key == Key.C -> {
                state.selection?.let { clipboard.setText(AnnotatedString(it.text)) }
                true
            }
            else -> false
        }
    }

    val onViewerKeyEvent: (KeyEvent) -> Boolean = { event ->
        when {
            onKeyEvent(event) -> true
            event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft -> true
            event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight -> true
            else -> false
        }
    }

    Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
        Box(modifier = Modifier.fillMaxSize()) {
            KiteDocView(
                state = state,
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent(onViewerKeyEvent),
                layout = layout,
                colors = colors,
                zoomSpec = KiteZoomSpec(maxZoom = 6f),
                renderSpec = KiteRenderSpec.Rasterized(cacheBudgetBytes = 256L * 1024 * 1024),
                overlay = { viewerState ->
                    if (showPageIndicator) {
                        KitePageIndicator(
                            state = viewerState,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface)
                        )
                    }
                    if (showNavigationControls) {
                        KiteNavigationControls(
                            state = viewerState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 100.dp)
                        )
                    }
                    if (showThumbnailStrip) {
                        KiteThumbnailStrip(
                            state = viewerState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(8.dp)
                        )
                    }
                    KiteSelectionMenu(
                        state = viewerState,
                        items = listOf(
                            KiteSelectionMenuItem("Copy") { selection ->
                                clipboard.setText(AnnotatedString(selection.text))
                            }
                        )
                    )
                }
            )
        }

        if (isSearchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
                    .widthIn(max = 520.dp)
                    .focusRequester(searchFocusRequester)
                    .onFocusChanged { onSearchInputFocusedChanged(it.hasFocus) }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                searchHits.firstOrNull()?.let { hit ->
                                    scope.launch { state.animateScrollToPage(hit.pageIndex) }
                                }
                                true
                            }
                            Key.Escape -> {
                                isSearchVisible = false
                                true
                            }
                            else -> false
                        }
                    },
                singleLine = true,
                placeholder = { Text("Find text") },
                trailingIcon = {
                    Text(
                        text = if (isSearching) "..." else searchMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

private fun documentPreviewEntries(items: List<KiteOutlineItem>, prefix: String = "outline"): List<PreviewEntry> {
    return items.mapIndexed { index, item ->
        val id = "$prefix/$index"
        PreviewEntry(
            id = id,
            title = item.title.ifBlank { "Untitled" },
            subtitle = when {
                item.pageIndex != null -> "page ${(item.pageIndex ?: 0) + 1}"
                item.target != null -> "chapter"
                else -> "section"
            },
            isGroup = item.children.isNotEmpty(),
            children = documentPreviewEntries(item.children, id)
        )
    }
}

private fun documentPreviewActivationEntryId(
    id: String,
    entries: List<PreviewEntry>,
    targets: Map<String, KiteBookmark>
): String? {
    if (targets.containsKey(id)) return id
    val entry = entries.firstNotNullOfOrNull { it.find(id) } ?: return null
    fun visit(node: PreviewEntry): String? {
        if (targets.containsKey(node.id)) return node.id
        return node.children.firstNotNullOfOrNull(::visit)
    }
    return visit(entry)
}

private fun documentPreviewAnchors(items: List<KiteOutlineItem>, prefix: String = "outline"): List<Pair<String, KiteBookmark>> {
    val result = mutableListOf<Pair<String, KiteBookmark>>()
    fun visit(nodes: List<KiteOutlineItem>, prefix: String) {
        nodes.forEachIndexed { index, node ->
            val id = "$prefix/$index"
            node.target?.let { result.add(id to it) }
            visit(node.children, id)
        }
    }
    visit(items, prefix)
    return result
}

private fun documentPreviewEntryId(
    bookmark: KiteBookmark,
    anchors: List<Pair<String, KiteBookmark>>
): String? {
    val here = documentPreviewBookmarkKey(bookmark)
    return anchors
        .filter { anchor ->
            val key = documentPreviewBookmarkKey(anchor.second)
            key.first < here.first || (key.first == here.first && key.second <= here.second)
        }
        .maxWithOrNull(
            compareBy(
                { documentPreviewBookmarkKey(it.second).first },
                { documentPreviewBookmarkKey(it.second).second }
            )
        )
        ?.first
}

private fun documentPreviewBookmarkKey(bookmark: KiteBookmark): Pair<Int, Int> {
    return when (bookmark) {
        is KiteBookmark.Page -> 0 to bookmark.pageIndex
        is KiteBookmark.Flow -> bookmark.chapter to bookmark.charOffset
    }
}

private fun documentPreviewTargets(items: List<KiteOutlineItem>, prefix: String = "outline"): Map<String, KiteBookmark> {
    val result = mutableMapOf<String, KiteBookmark>()
    fun visit(nodes: List<KiteOutlineItem>, prefix: String) {
        nodes.forEachIndexed { index, node ->
            val id = "$prefix/$index"
            val target = node.target
            val page = node.pageIndex
            when {
                target != null -> result[id] = target
                page != null -> result[id] = KiteBookmark.Page(page)
            }
            visit(node.children, id)
        }
    }
    visit(items, prefix)
    return result
}

@Composable
private fun CenterProgress() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun CenterError(
    title: String,
    detail: String
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
