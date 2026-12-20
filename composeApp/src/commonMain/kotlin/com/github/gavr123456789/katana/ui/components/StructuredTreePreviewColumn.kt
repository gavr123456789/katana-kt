package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.FileKeyboardCommand
import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.StructuredTreeFormats
import com.github.gavr123456789.katana.models.StructuredTreeItem
import com.github.gavr123456789.katana.models.loadStructuredTreeColumn
import com.github.gavr123456789.katana.models.loadStructuredTreeRawText
import com.github.gavr123456789.katana.models.structuredTreeLocation
import com.github.gavr123456789.katana.ui.UiDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StructuredTreePreviewColumn(
    format: String,
    path: String,
    fileName: String,
    readText: (String) -> String,
    writeText: (String, String) -> Boolean,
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
    onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit,
    onOpenStructuredItem: (FileSystemItem, Boolean) -> Unit
) {
    var columnData by remember(path) { mutableStateOf<ColumnData?>(null) }
    var error by remember(path) { mutableStateOf<String?>(null) }
    var isTextMode by remember(path) { mutableStateOf(false) }
    var sourceVersion by remember(path) { mutableIntStateOf(0) }
    var snippet by remember(path) { mutableStateOf<StructuredSnippetState?>(null) }
    var editorValue by remember(path) { mutableStateOf(TextFieldValue("")) }
    var isDirty by remember(path) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val supportsRawText = remember(format) { StructuredTreeFormats.byFormat(format)?.supportsRawText == true }

    LaunchedEffect(path, sourceVersion) {
        columnData = null
        error = null
        try {
            columnData = withContext(Dispatchers.Default) { loadStructuredTreeColumn(path, readText) }
        } catch (failure: Throwable) {
            error = failure.message ?: "could not read this file"
        }
    }

    LaunchedEffect(path, isTextMode, sourceVersion) {
        if (!isTextMode || !supportsRawText) {
            snippet = null
            return@LaunchedEffect
        }
        try {
            val loaded = withContext(Dispatchers.Default) { loadStructuredTreeRawText(path, readText) }
            snippet = loaded?.let { StructuredSnippetState(it.text, it.start, it.endInclusive) }
            if (!isDirty) {
                editorValue = TextFieldValue(loaded?.text.orEmpty())
            }
        } catch (failure: Throwable) {
            error = failure.message ?: "could not read this file"
        }
    }

    fun saveSnippet() {
        val currentSnippet = snippet ?: return
        val sourcePath = structuredTreeLocation(path)?.sourcePath ?: return
        val sourceText = readText(sourcePath)
        val updatedText = sourceText.replaceRange(
            currentSnippet.start..currentSnippet.endInclusive,
            editorValue.text
        )
        if (writeText(sourcePath, updatedText)) {
            isDirty = false
            sourceVersion++
        } else {
            error = "could not save file"
        }
    }

    PreviewColumnShell(
        shape = shape,
        focusable = false
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            StructuredTreePreviewHeader(
                path = path,
                title = fileName,
                isTextMode = isTextMode,
                supportsRawText = supportsRawText,
                isDirty = isDirty,
                dimensions = dimensions,
                treeIndex = treeIndex,
                isTargetSelected = isTargetSelected,
                isExpanded = isExpanded,
                onTreeDragChanged = onTreeDragChanged,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                onToggleTextMode = { isTextMode = !isTextMode },
                onSave = ::saveSnippet,
                onExpandClick = onExpandClick,
                onCloseRequest = onCloseRequest
            )

            when {
                error != null -> CenterMessage(title = "Unable to preview $format", detail = error)
                isTextMode && snippet == null -> CenterProgress()
                isTextMode -> StructuredTreeTextEditor(
                    value = editorValue,
                    onValueChange = { value ->
                        val textChanged = value.text != editorValue.text
                        editorValue = value
                        if (textChanged) isDirty = true
                    },
                    onSave = ::saveSnippet
                )
                columnData == null -> CenterProgress()
                else -> DirectoryColumn(
                    state = DirectoryColumnState(
                        columnData = columnData!!,
                        fileSystemProvider = null,
                        cachedRecursiveDirectorySizes = emptyMap(),
                        columnTitle = fileName,
                        selectedIndex = -1,
                        selectedFiles = emptySet(),
                        isSelectionSuppressed = true,
                        isSortBarVisible = false,
                        isTargetSelected = isTargetSelected,
                        dimensions = dimensions,
                        shape = shape,
                        shouldRequestKeyboardFocus = shouldRequestKeyboardFocus,
                        requestFirstItemKeyboardFocus = false,
                        fileShortcutsEnabled = false,
                        treeIndex = treeIndex,
                        isTreeRoot = false,
                        canCloseTree = true,
                        collapsedGroupTitles = emptySet(),
                        isLoading = false,
                        isHeaderVisible = false
                    ),
                    actions = object : DirectoryColumnActions {
                        override val onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit = onRecursiveDirectorySizesCalculated@{}
                        override val onKeyboardFocusRequestConsumed: () -> Unit = onKeyboardFocusRequestConsumed
                        override val onKeyboardFocusGained: () -> Unit = onKeyboardFocusGained@{}
                        override val onKeyboardFocusLeft: () -> Unit = onKeyboardFocusLeft@{}
                        override val onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit = onKeyboardFocusedItemChanged
                        override val onFileShortcut: (FileKeyboardCommand) -> Unit = onFileShortcut@{}
                        override val onTreeShortcut: (Int) -> Boolean = onTreeShortcut@{ false }
                        override val onItemClick: (Int, FileSystemItem, Boolean) -> Unit = onItemClick@{ _, item, fromKeyboard ->
                        val copyText = (item as? StructuredTreeItem)?.copyText
                        if (copyText != null) {
                            clipboard.setText(AnnotatedString(copyText))
                        } else {
                            onOpenStructuredItem(item, fromKeyboard)
                        }
                    }
                        override val onItemSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit = onItemSelectionClick@{ _, _, _ -> }
                        override val onItemRightClick: (FileSystemItem) -> Unit = onItemRightClick@{}
                        override val onItemDoubleClick: (FileSystemItem) -> Unit = onItemDoubleClick@{}
                        override val onActivateDirectory: () -> Unit = onActivateDirectory@{}
                        override val onSelectAllItems: (List<String>) -> Unit = onSelectAllItems@{}
                        override val onClearSelection: () -> Unit = onClearSelection@{}
                        override val onHeaderClick: () -> Unit = onHeaderClick
                        override val onHeaderRightClick: () -> Unit = onHeaderRightClick
                        override val onTreeColumnCenter: (Int, Float) -> Unit = onTreeColumnCenter@{ _, _ -> }
                        override val onTreeDragChanged: (Int, Float, Boolean) -> Unit = onTreeDragChanged
                        override val onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit = onCopyColumn@{}
                        override val onOpenTerminal: () -> Unit = onOpenTerminal@{}
                        override val onOpenNativeTerminal: () -> Unit = onOpenNativeTerminal@{}
                        override val onCloseColumn: () -> Unit = onCloseRequest
                        override val onSortChange: (SortType) -> Unit = onSortChange@{}
                        override val onCollapsedGroupTitlesChange: (Set<String>) -> Unit = onCollapsedGroupTitlesChange@{}
                        override val onScrollHorizontally: (Float) -> Unit = onScrollHorizontally@{}
                    }
                )
            }
        }
    }
}

@Composable
private fun StructuredTreePreviewHeader(
    path: String,
    title: String,
    isTextMode: Boolean,
    supportsRawText: Boolean,
    isDirty: Boolean,
    dimensions: UiDimensions,
    treeIndex: Int,
    isTargetSelected: Boolean,
    isExpanded: Boolean,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    onToggleTextMode: () -> Unit,
    onSave: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit
) {
    PreviewHeaderSurface(
        path = path,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        isTargetSelected = isTargetSelected,
        dimensions = dimensions,
        focusRequester = null,
        onHeaderClick = onHeaderClick,
        onHeaderRightClick = onHeaderRightClick,
        titleText = title
    ) {
        if (supportsRawText) {
            if (isTextMode) {
                PreviewHeaderIconButton(
                    tooltip = "Save source",
                    icon = Icons.Filled.Save,
                    contentDescription = "Save source",
                    dimensions = dimensions,
                    enabled = isDirty,
                    onClick = onSave
                )
            }
            PreviewHeaderIconButton(
                tooltip = if (isTextMode) "Show tree" else "Show source",
                icon = if (isTextMode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (isTextMode) "Show tree" else "Show source",
                dimensions = dimensions,
                onClick = onToggleTextMode
            )
        }
        PreviewExpandButton(
            isExpanded = isExpanded,
            onExpandClick = onExpandClick,
            dimensions = dimensions
        )
        PreviewHeaderIconButton(
            tooltip = "Close preview",
            icon = Icons.Filled.Close,
            contentDescription = "Close preview",
            dimensions = dimensions,
            onClick = onCloseRequest
        )
    }
}

@Composable
private fun StructuredTreeTextEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSave: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    TextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier.fillMaxSize().focusRequester(focusRequester),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
}

private data class StructuredSnippetState(
    val text: String,
    val start: Int,
    val endInclusive: Int
)
