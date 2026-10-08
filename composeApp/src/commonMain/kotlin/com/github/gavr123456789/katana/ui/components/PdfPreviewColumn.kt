package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.contentIdentity
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.ui.UiDimensions
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.compose.KiteDocLayout
import io.github.yuroyami.kitepdf.compose.KiteDocView
import io.github.yuroyami.kitepdf.compose.KiteDocViewState
import io.github.yuroyami.kitepdf.compose.KiteRenderSpec
import io.github.yuroyami.kitepdf.compose.KiteScrollPosition
import io.github.yuroyami.kitepdf.compose.KiteZoomSpec
import io.github.yuroyami.kitepdf.core.KiteLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private data class PdfPreviewLoadResult(
    val document: PdfDocument? = null,
    val identity: String? = null,
    val initialPageIndex: Int = 0,
    val initialScrollOffsetPx: Int = 0,
    val error: String? = null
)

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
    savedMediaProgress: Map<String, MediaProgress>,
    onMediaProgressChanged: (String, MediaProgress) -> Unit
) {
    var loadedPdf by remember(path) { mutableStateOf<PdfPreviewLoadResult?>(null) }
    val focusRequester = remember(path) { FocusRequester() }
    val document = loadedPdf?.document
    val progressCallback = rememberUpdatedState(onMediaProgressChanged)
    val pdfViewState = remember(document, loadedPdf?.identity) {
        document?.let {
            val page = loadedPdf?.initialPageIndex?.coerceAtLeast(0) ?: 0
            val offset = loadedPdf?.initialScrollOffsetPx?.coerceAtLeast(0) ?: 0
            KiteDocViewState(it, KiteScrollPosition(KiteLocation(0, page), offset))
        }
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus, loadedPdf) {
        if (shouldRequestKeyboardFocus && loadedPdf != null) {
            if (document != null) focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    LaunchedEffect(path, fileSystemProvider) {
        loadedPdf = null
        loadedPdf = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = fileSystemProvider.readBytes(path)
                val identity = contentIdentity(bytes)
                val progress = savedMediaProgress[identity]
                PdfPreviewLoadResult(
                    document = PdfDocument.open(bytes),
                    identity = identity,
                    initialPageIndex = progress?.pdfPageIndex ?: 0,
                    initialScrollOffsetPx = progress?.pdfScrollOffsetPx ?: 0
                )
            }.getOrElse { error ->
                PdfPreviewLoadResult(error = error.message ?: "Could not open this PDF.")
            }
        }
    }

    LaunchedEffect(pdfViewState, loadedPdf?.identity) {
        val state = pdfViewState ?: return@LaunchedEffect
        val identity = loadedPdf?.identity ?: return@LaunchedEffect
        snapshotFlow { state.currentScrollPosition }
            .distinctUntilChanged()
            .collect { position ->
                progressCallback.value(
                    identity,
                    MediaProgress(
                        pdfPageIndex = position.location.page,
                        pdfScrollOffsetPx = position.offsetPx
                    )
                )
            }
    }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else if (event.key == Key.Delete || event.key == Key.Backspace) {
            onDeleteRequest()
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
                    onCloseRequest()
                    true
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
        modifier = Modifier.fillMaxSize().onPreviewKeyEvent(onPreviewKeyEvent),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            Surface(
                modifier = Modifier.fillMaxWidth().treeHeaderReorderDrag(treeIndex, onTreeDragChanged),
                color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = fileName,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onHeaderClick)
                            .pointerInput(path) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            onHeaderRightClick()
                                        }
                                    }
                                }
                            }
                            .padding(
                                horizontal = dimensions.rowHorizontalPadding,
                                vertical = dimensions.rowVerticalPadding
                            ),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                        maxLines = 1
                    )
                    WithTooltip(if (isExpanded) "Collapse preview" else "Expand preview") {
                        IconButton(
                            onClick = onExpandClick,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                                contentDescription = if (isExpanded) "Collapse preview" else "Expand preview",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                    WithTooltip("Close preview") {
                        IconButton(
                            onClick = onCloseRequest,
                            modifier = Modifier.size(dimensions.headerButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close preview",
                                modifier = Modifier.size(dimensions.headerIconSize)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    loadedPdf == null -> CircularProgressIndicator()
                    loadedPdf?.document != null -> {
                        val document = loadedPdf!!.document!!
                        KiteDocView(
                            state = pdfViewState!!,
                            modifier = Modifier
                                .focusRequester(focusRequester)
                                .fillMaxSize()
                                .padding(if (isExpanded) 4.dp else 8.dp),
                            layout = KiteDocLayout.Continuous(),
                            zoomSpec = KiteZoomSpec(maxZoom = 6f),
                            renderSpec = KiteRenderSpec.Rasterized()
                        )
                    }
                    else -> Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Unable to preview PDF",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = loadedPdf?.error.orEmpty(),
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
