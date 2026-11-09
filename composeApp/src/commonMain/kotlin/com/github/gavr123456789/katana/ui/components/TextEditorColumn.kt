package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.data.MediaProgress
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.toggleMarkdownTaskMarker

data class TextEditorDraft(
    val text: String,
    val isDirty: Boolean,
    val savedVersion: Int = 0
)

@Composable
fun TextEditorColumn(
    path: String,
    fileName: String,
    fileSystemProvider: FileSystemProvider,
    isToolBarVisible: Boolean,
    isExpanded: Boolean = false,
    dimensions: UiDimensions,
    shape: Shape,
    draft: TextEditorDraft? = null,
    savedMediaProgress: Map<String, MediaProgress> = emptyMap(),
    onMediaProgressChanged: (String, MediaProgress) -> Unit = { _, _ -> },
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onDraftChange: (path: String, text: String, isDirty: Boolean) -> Unit = { _, _, _ -> },
    onSaveDraft: (path: String, text: String) -> Boolean = { draftPath, text ->
        fileSystemProvider.writeText(draftPath, text)
    },
    canClose: Boolean = true,
    onCloseRequest: (() -> Unit)? = null,
    onDuplicateRequest: (() -> Unit)? = null,
    onHeaderRightClick: () -> Unit,
    onExpandClick: () -> Unit,
    keyboardShortcutsEnabled: Boolean = true
) {
    if (FileTypeRegistry.isFb2(path)) {
        Fb2ReaderColumn(
            path = path,
            fileName = fileName,
            fileSystemProvider = fileSystemProvider,
            dimensions = dimensions,
            shape = shape,
            treeIndex = treeIndex,
            onTreeDragChanged = onTreeDragChanged,
            onHeaderRightClick = onHeaderRightClick,
            onExpandClick = onExpandClick,
            isExpanded = isExpanded,
            onCloseRequest = onCloseRequest,
            onDuplicateRequest = onDuplicateRequest,
            canClose = canClose,
            keyboardShortcutsEnabled = keyboardShortcutsEnabled,
            savedMediaProgress = savedMediaProgress,
            onMediaProgressChanged = onMediaProgressChanged
        )
        return
    }

    var textFieldValue by remember(path) { mutableStateOf(TextFieldValue(draft?.text.orEmpty())) }
    var isDirty by remember(path) { mutableStateOf(draft?.isDirty ?: false) }
    var observedSavedVersion by remember(path) { mutableIntStateOf(draft?.savedVersion ?: 0) }
    val isMarkdownDocument = FileTypeRegistry.isMarkdown(path)
    var isMarkdownPreviewVisible by remember(path) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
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
                    val closeRequest = onCloseRequest
                    if (closeRequest == null) false else {
                        closeRequest()
                        true
                    }
                }
                PreviewColumnKeyboardCommand.TOGGLE_EXPANSION -> {
                    onExpandClick()
                    true
                }
                else -> false
            }
        }
    }

    // Animate toolbar height
    val toolbarHeight by animateDpAsState(
        targetValue = if (isToolBarVisible) 48.dp else 0.dp,
        animationSpec = tween(300)
    )

    LaunchedEffect(path) {
        val initialDraft = draft
        val content = initialDraft?.text ?: fileSystemProvider.readText(path)
        textFieldValue = TextFieldValue(content)
        isDirty = initialDraft?.isDirty ?: false
        observedSavedVersion = initialDraft?.savedVersion ?: 0
        onDraftChange(path, content, isDirty)
        focusRequester.requestFocus()
    }

    LaunchedEffect(path, draft?.savedVersion) {
        val currentDraft = draft ?: return@LaunchedEffect
        if (currentDraft.savedVersion != observedSavedVersion) {
            textFieldValue = TextFieldValue(currentDraft.text)
            isDirty = currentDraft.isDirty
            observedSavedVersion = currentDraft.savedVersion
        }
    }

    PreviewColumnShell(
        shape = shape,
        onPreviewKeyEvent = onPreviewKeyEvent,
        focusable = false
    ) {
        Column {
            // Header with filename and controls
            TextEditorHeader(
                fileName = fileName,
                isDirty = isDirty,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                onHeaderRightClick = onHeaderRightClick,
                dimensions = dimensions,
                isExpanded = isExpanded,
                onExpandClick = onExpandClick,
                isMarkdownDocument = isMarkdownDocument,
                isMarkdownPreviewVisible = isMarkdownPreviewVisible,
                onMarkdownPreviewToggle = { isMarkdownPreviewVisible = !isMarkdownPreviewVisible },
                onDuplicateRequest = onDuplicateRequest,
                canClose = canClose,
                onCloseRequest = onCloseRequest
            )

            // Collapsible Toolbar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(toolbarHeight)
                    .clip(RectangleShape),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (isToolBarVisible || toolbarHeight > 0.dp) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (onSaveDraft(path, textFieldValue.text)) {
                                    isDirty = false
                                    onDraftChange(path, textFieldValue.text, isDirty)
                                }
                            },
                            enabled = isDirty
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = "Save"
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // Keep the editor draft in this column while switching between edit and rendered Markdown.
            if (isMarkdownDocument && isMarkdownPreviewVisible) {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    MarkdownDocumentPreview(
                        source = textFieldValue.text,
                        documentPath = path,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        onToggleTask = { lineIndex ->
                            val newText = toggleMarkdownTaskMarker(textFieldValue.text, lineIndex)
                            if (newText != null) {
                                textFieldValue = TextFieldValue(newText)
                                isDirty = true
                                onDraftChange(path, newText, true)
                            }
                        }
                    )
                }
            } else {
                TextField(
                    value = textFieldValue,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    onValueChange = { newValue ->
                        if (newValue.text != textFieldValue.text) {
                            isDirty = true
                            onDraftChange(path, newValue.text, true)
                        }
                        textFieldValue = newValue
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(focusRequester),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        disabledContainerColor = MaterialTheme.colorScheme.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
            }
        }
    }
}
