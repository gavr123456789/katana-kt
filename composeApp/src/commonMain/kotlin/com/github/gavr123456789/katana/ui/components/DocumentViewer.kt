package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.core.KiteSearchOptions
import io.github.yuroyami.kitepdf.compose.KiteDocLayout
import io.github.yuroyami.kitepdf.compose.KiteDocView
import io.github.yuroyami.kitepdf.compose.KiteDocViewColors
import io.github.yuroyami.kitepdf.compose.KiteDocViewState
import io.github.yuroyami.kitepdf.compose.KiteNavigationControls
import io.github.yuroyami.kitepdf.compose.KitePageIndicator
import io.github.yuroyami.kitepdf.compose.KiteRenderSpec
import io.github.yuroyami.kitepdf.compose.KiteSelectionMenu
import io.github.yuroyami.kitepdf.compose.KiteSelectionMenuItem
import io.github.yuroyami.kitepdf.compose.KiteThumbnailStrip
import io.github.yuroyami.kitepdf.compose.KiteZoomSpec
import io.github.yuroyami.kitepdf.core.KiteBookmark
import io.github.yuroyami.kitepdf.core.KiteOutlineItem
import io.github.yuroyami.kitepdf.core.KiteSearchHit
import io.github.yuroyami.kitepdf.epub.EpubDocument
import io.github.yuroyami.kitepdf.text.search
import com.github.gavr123456789.katana.models.PreviewEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DocumentViewer(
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
                is PdfDocument -> document.search(searchQuery, KiteSearchOptions(wholeWord = true, ignoreDiacritics = true)).take(500).toList()
                is EpubDocument -> document.search(searchQuery, KiteSearchOptions(wholeWord = true, ignoreDiacritics = true)).take(500).toList()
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
            PreviewSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                onClear = { searchQuery = "" },
                placeholder = "Find text",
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
                trailingContent = {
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

internal fun documentPreviewEntries(items: List<KiteOutlineItem>, prefix: String = "outline"): List<PreviewEntry> {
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

internal fun documentPreviewActivationEntryId(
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

internal fun documentPreviewAnchors(items: List<KiteOutlineItem>, prefix: String = "outline"): List<Pair<String, KiteBookmark>> {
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

internal fun documentPreviewEntryId(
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

internal fun documentPreviewBookmarkKey(bookmark: KiteBookmark): Pair<Int, Int> {
    return when (bookmark) {
        is KiteBookmark.Page -> 0 to bookmark.pageIndex
        is KiteBookmark.Flow -> bookmark.chapter to bookmark.charOffset
    }
}

internal fun documentPreviewTargets(items: List<KiteOutlineItem>, prefix: String = "outline"): Map<String, KiteBookmark> {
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




