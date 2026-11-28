package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.printDocument
import com.github.gavr123456789.katana.contentIdentity
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.models.ReaderFocusStage
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.core.KiteBookmark
import io.github.yuroyami.kitepdf.core.KiteWarningListener
import io.github.yuroyami.kitepdf.epub.EpubDocument
import io.github.yuroyami.kitepdf.core.KiteDocument
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import io.github.yuroyami.kitepdf.core.KiteLocation
import io.github.yuroyami.kitepdf.core.KiteOutlineItem
import io.github.yuroyami.kitepdf.compose.KiteDocLayout
import io.github.yuroyami.kitepdf.compose.KiteDocViewState
import io.github.yuroyami.kitepdf.compose.KiteDocViewColors
import io.github.yuroyami.kitepdf.compose.KiteScrollPosition
import io.github.yuroyami.kitepdf.core.render.ReaderTheme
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
    var printError by remember(path) { mutableStateOf<String?>(null) }
    var warnings by remember(path) { mutableStateOf<List<String>>(emptyList()) }
    val warningsLock = remember(path) { Any() }
    val document = loadedDocument?.document
    // close the document only after it is no longer used
    DisposableEffect(document) {
        onDispose {
            runCatching { document?.close() }
        }
    }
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
        warnings = emptyList()
        loadedDocument = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = fileSystemProvider.readBytes(path)
                val identity = contentIdentity(bytes)
                val progress = savedMediaProgress[identity]
                val extension = FileTypeRegistry.extension(path)
                val document: KiteDocument = when (extension) {
                    "epub" -> EpubDocument.open(bytes)
                    "fb2" -> EpubDocument.openFb2(bytes)
                    "mobi", "kf8" -> EpubDocument.openMobi(bytes)
                    "html", "htm" -> EpubDocument.openHtml(bytes)
                    "txt" -> EpubDocument.openText(bytes)
                    else -> PdfDocument.open(bytes)
                }
                // keep one-line messages from the engine, they fire from render workers
                val listener = KiteWarningListener { warning ->
                    val message = warning.message.trim().take(120)
                    if (message.isEmpty()) return@KiteWarningListener
                    synchronized(warningsLock) {
                        if (message !in warnings && warnings.size < 5) {
                            warnings = warnings + message
                        }
                    }
                }
                when (document) {
                    is PdfDocument -> document.warnings = listener
                    is EpubDocument -> document.warnings = listener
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
                    initialPosition = if (extension != "pdf") null else initialPosition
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
        onPrintRequest = {
            val doc = loadedDocument?.document
            if (doc != null) printError = printDocument(doc, null)
        },
        content = {
            val currentViewerState = viewerState
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (printError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Text(
                            text = printError ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (warnings.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "warnings: ${warnings.joinToString(" | ")}",
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                when {
                    loadedDocument == null -> CenterProgress()
                    loadedDocument?.document == null -> CenterMessage(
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
        }
    )
}