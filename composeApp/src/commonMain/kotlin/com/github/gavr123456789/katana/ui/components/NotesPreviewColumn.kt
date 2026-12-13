package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.NotesColorSettings
import com.github.gavr123456789.katana.buildNotesColorSettings
import com.github.gavr123456789.katana.decodeNotesColorSettings
import com.github.gavr123456789.katana.encodeNotesColorSettings
import com.github.gavr123456789.katana.isNotesFolder
import com.github.gavr123456789.katana.noteColorKeys
import com.github.gavr123456789.katana.noteTitle
import com.github.gavr123456789.katana.notesColorsFilePath
import com.github.gavr123456789.katana.normalizeNoteColorKey
import com.github.gavr123456789.katana.parseNoteLines
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import com.github.gavr123456789.katana.utils.toggleMarkdownTaskMarker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

private data class NotesFolderContent(
    val notes: List<NoteCardData> = emptyList(),
    val isValid: Boolean = true
)

private data class NoteCardData(
    val path: String,
    val name: String,
    val title: String,
    val text: String,
    val color: String
)

@Composable
fun NotesPreviewColumn(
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
    onCloseRequest: (() -> Unit)?,
    onShowFiles: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    keyboardShortcutsEnabled: Boolean
) {
    var content by remember(path) { mutableStateOf(NotesFolderContent()) }
    var isLoading by remember(path) { mutableStateOf(true) }
    var selectedPath by remember(path) { mutableStateOf<String?>(null) }
    var reloadVersion by remember(path) { mutableIntStateOf(0) }
    var cardBounds by remember(path) { mutableStateOf<Map<String, Rect>>(emptyMap()) }
    var draggedNotePath by remember(path) { mutableStateOf<String?>(null) }
    var dragTargetPath by remember(path) { mutableStateOf<String?>(null) }
    var dragOffset by remember(path) { mutableStateOf(Offset.Zero) }
    val focusRequester = remember { FocusRequester() }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else {
            when (
                previewColumnKeyboardCommand(
                    key = event.key,
                    shiftPressed = event.isShiftPressed,
                    ctrlPressed = event.isCtrlPressed,
                    metaPressed = event.isMetaPressed,
                    altPressed = event.isAltPressed,
                    isAudioPreview = false
                )
            ) {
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

    LaunchedEffect(path, reloadVersion) {
        val isFirstLoad = reloadVersion == 0
        if (isFirstLoad) isLoading = true
        val nextContent = withContext(Dispatchers.Default) {
            loadNotesFolderContent(path, fileSystemProvider)
        }
        content = nextContent
        cardBounds = cardBounds.filterKeys { boundPath ->
            nextContent.notes.any { it.path == boundPath }
        }
        if (isFirstLoad) isLoading = false
        if (selectedPath != null && nextContent.notes.none { it.path == selectedPath }) {
            selectedPath = null
        }
    }

    LaunchedEffect(path) {
        val changes = Channel<String>(Channel.UNLIMITED)
        val stopWatching = fileSystemProvider.watchDirectories(setOf(path)) { changedPath ->
            changes.trySend(changedPath)
        }
        try {
            while (true) {
                changes.receive()
                delay(80.milliseconds)
                while (changes.tryReceive().getOrNull() != null) {
                }
                reloadVersion++
            }
        } finally {
            stopWatching()
            changes.close()
        }
    }

    LaunchedEffect(path, shouldRequestKeyboardFocus) {
        if (shouldRequestKeyboardFocus) {
            focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    fun toggleNoteTask(notePath: String, lineIndex: Int) {
        val note = content.notes.firstOrNull { it.path == notePath } ?: return
        val newText = toggleMarkdownTaskMarker(note.text, lineIndex) ?: return
        if (fileSystemProvider.writeText(notePath, newText)) {
            content = content.copy(
                notes = content.notes.map {
                    if (it.path == notePath) it.copy(text = newText) else it
                }
            )
        }
    }

    fun saveNoteText(notePath: String, text: String) {
        if (fileSystemProvider.writeText(notePath, text)) {
            content = content.copy(
                notes = content.notes.map {
                    if (it.path == notePath) it.copy(text = text) else it
                }
            )
        }
    }

    fun saveNoteColor(notePath: String, color: String) {
        val note = content.notes.firstOrNull { it.path == notePath } ?: return
        val settingsPath = notesColorsFilePath(path)
        val settings = decodeNotesColorSettings(fileSystemProvider.readText(settingsPath))
            ?: NotesColorSettings()
        val nextSettings = buildNotesColorSettings(
            colors = settings.colors + (note.name to color),
            updatedAt = getCurrentTimeMillis(),
            order = content.notes.map { it.name }
        )
        if (fileSystemProvider.writeText(settingsPath, encodeNotesColorSettings(nextSettings))) {
            content = content.copy(
                notes = content.notes.map {
                    if (it.path == notePath) it.copy(color = color) else it
                }
            )
        }
    }

    fun moveDraggedNote(targetPath: String) {
        val draggedPath = draggedNotePath ?: return
        if (draggedPath == targetPath) return
        val notes = content.notes
        val fromIndex = notes.indexOfFirst { it.path == draggedPath }
        val toIndex = notes.indexOfFirst { it.path == targetPath }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return
        val dragged = notes[fromIndex]
        content = content.copy(
            notes = if (fromIndex < toIndex) {
                notes.subList(0, fromIndex) +
                    notes.subList(fromIndex + 1, toIndex + 1) +
                    dragged +
                    notes.subList(toIndex + 1, notes.size)
            } else {
                notes.subList(0, toIndex) +
                    dragged +
                    notes.subList(toIndex, fromIndex) +
                    notes.subList(fromIndex + 1, notes.size)
            }
        )
        dragTargetPath = targetPath
    }

    fun saveNoteOrder() {
        val settingsPath = notesColorsFilePath(path)
        val settings = decodeNotesColorSettings(fileSystemProvider.readText(settingsPath))
            ?: NotesColorSettings()
        val nextSettings = buildNotesColorSettings(
            colors = settings.colors,
            updatedAt = getCurrentTimeMillis(),
            order = content.notes.map { it.name }
        )
        fileSystemProvider.writeText(settingsPath, encodeNotesColorSettings(nextSettings))
    }

    fun handleNoteDrag(notePath: String, pointer: Offset, delta: Offset, finished: Boolean) {
        if (finished) {
            if (draggedNotePath == notePath) saveNoteOrder()
            draggedNotePath = null
            dragTargetPath = null
            dragOffset = Offset.Zero
            return
        }
        if (draggedNotePath != notePath) {
            draggedNotePath = notePath
            dragTargetPath = null
            dragOffset = Offset.Zero
        }
        dragOffset += delta
        val targetPath = cardBounds
            .filterKeys { it != notePath }
            .entries
            .filter { it.value.contains(pointer) }
            .minByOrNull { (it.value.center - pointer).getDistance() }
            ?.key
        if (targetPath != null && targetPath != dragTargetPath) {
            moveDraggedNote(targetPath)
        }
    }

    fun openNote(notePath: String) {
        selectedPath = notePath
        if (!isExpanded) onExpandClick()
    }

    PreviewColumnShell(
        shape = shape,
        onPreviewKeyEvent = onPreviewKeyEvent,
        focusRequester = focusRequester
    ) {
        Column {
            PreviewHeaderSurface(
                path = path,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                focusRequester = focusRequester,
                onHeaderClick = {
                    selectedPath = null
                    onHeaderClick()
                },
                onHeaderRightClick = onHeaderRightClick,
                titleIcon = Icons.AutoMirrored.Filled.StickyNote2,
                titleText = fileName
            ) {
                PreviewHeaderIconButton(
                    tooltip = "Show files",
                    icon = Icons.Filled.Visibility,
                    contentDescription = "Show files",
                    dimensions = dimensions,
                    onClick = onShowFiles
                )
                PreviewExpandButton(
                    isExpanded = isExpanded,
                    onExpandClick = onExpandClick,
                    dimensions = dimensions
                )
                if (onCloseRequest != null) {
                    PreviewHeaderIconButton(
                        tooltip = "Close notes",
                        icon = Icons.Filled.Close,
                        contentDescription = "Close notes",
                        dimensions = dimensions,
                        onClick = onCloseRequest
                    )
                }
            }

            val selectedNote = selectedPath?.let { selected ->
                    content.notes.firstOrNull { it.path == selected }
                }
                if (selectedNote != null) {
                NoteDetail(
                    note = selectedNote,
                    onToggleTask = { lineIndex -> toggleNoteTask(selectedNote.path, lineIndex) },
                    onTextSave = { text -> saveNoteText(selectedNote.path, text) },
                    onColorChange = { color -> saveNoteColor(selectedNote.path, color) },
                    onClose = { text ->
                        if (text != selectedNote.text) saveNoteText(selectedNote.path, text)
                        selectedPath = null
                    }
                )
            } else if (isLoading) {
                CenterProgress()
            } else if (!content.isValid) {
                CenterMessage(
                    title = "Notes preview needs markdown only",
                    detail = "Add only md or markdown files to this folder"
                )
            } else if (content.notes.isEmpty()) {
                CenterMessage(title = "No notes")
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(180.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp
                    ) {
                        items(content.notes, key = { it.path }) { note ->
                            NoteCard(
                                note = note,
                                isDragged = draggedNotePath == note.path,
                                dragOffset = if (draggedNotePath == note.path) dragOffset else Offset.Zero,
                                onOpen = { openNote(note.path) },
                                onToggleTask = { lineIndex -> toggleNoteTask(note.path, lineIndex) },
                                onColorChange = { color -> saveNoteColor(note.path, color) },
                                onBoundsChanged = { bounds ->
                                    if (cardBounds[note.path] != bounds) {
                                        cardBounds = cardBounds + (note.path to bounds)
                                    }
                                },
                                onDragChanged = { pointer, delta, finished ->
                                    handleNoteDrag(note.path, pointer, delta, finished)
                                }
                            )
                        }
                    }
            }
        }
    }
}

private suspend fun loadNotesFolderContent(
    path: String,
    fileSystemProvider: FileSystemProvider
): NotesFolderContent {
    val items = fileSystemProvider.listFiles(path)
    val valid = isNotesFolder(items)
    if (!valid) return NotesFolderContent(isValid = false)
    val settings = decodeNotesColorSettings(
        fileSystemProvider.readText(notesColorsFilePath(path))
    ) ?: NotesColorSettings()
    val notes = items
        .asSequence()
        .filter { !it.isDirectory && FileTypeRegistry.isMarkdown(it.path) }
        .map { item ->
            val text = fileSystemProvider.readText(item.path)
            NoteCardData(
                path = item.path,
                name = item.name,
                title = noteTitle(text, item.name),
                text = text,
                color = normalizeNoteColorKey(settings.colors[item.name])
            )
        }
        .toList()
    val orderIndexes = settings.order.withIndex().associate { (index, name) -> name to index }
    val orderedNotes = notes.sortedWith(
        compareBy({ orderIndexes[it.name] ?: Int.MAX_VALUE }, { it.name.lowercase() })
    )
    return NotesFolderContent(notes = orderedNotes, isValid = true)
}

@Composable
private fun NoteCard(
    note: NoteCardData,
    isDragged: Boolean,
    dragOffset: Offset,
    onOpen: () -> Unit,
    onToggleTask: (Int) -> Unit,
    onColorChange: (String) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onDragChanged: (Offset, Offset, Boolean) -> Unit
) {
    val cardColor = noteCardColor(note.color)
    var headerBounds by remember { mutableStateOf(Rect.Zero) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardColor,
        contentColor = noteTextColor,
        border = if (isDragged) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, Color.Black.copy(alpha = 0.08f))
        },
        shadowElevation = if (isDragged) 6.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
            }
            .onGloballyPositioned { coordinates ->
                onBoundsChanged(coordinates.boundsInWindow())
            }
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .clickable(onClick = onOpen)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        headerBounds = coordinates.boundsInWindow()
                    }
                    .pointerInput(note.path) {
                        var lastPosition = Offset.Zero
                        detectDragGestures(
                            onDragStart = { position ->
                                lastPosition = position
                                onDragChanged(
                                    Offset(headerBounds.left + position.x, headerBounds.top + position.y),
                                    Offset.Zero,
                                    false
                                )
                            },
                            onDrag = { change, dragAmount ->
                                lastPosition = change.position
                                change.consume()
                                onDragChanged(
                                    Offset(headerBounds.left + change.position.x, headerBounds.top + change.position.y),
                                    dragAmount,
                                    false
                                )
                            },
                            onDragEnd = {
                                val position = lastPosition
                                onDragChanged(
                                    Offset(headerBounds.left + position.x, headerBounds.top + position.y),
                                    Offset.Zero,
                                    true
                                )
                            },
                            onDragCancel = {
                                val position = lastPosition
                                onDragChanged(
                                    Offset(headerBounds.left + position.x, headerBounds.top + position.y),
                                    Offset.Zero,
                                    true
                                )
                            }
                        )
                    }
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = noteTextColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val parsedLines = parseNoteLines(note.text)
            val lines = if (parsedLines.firstOrNull()?.text == "# ${note.title}") {
                parsedLines.drop(1)
            } else {
                parsedLines
            }
            lines.take(10).forEach { line ->
                if (line.isTask) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = line.checked,
                            onCheckedChange = { _ -> onToggleTask(line.sourceIndex) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = noteTextColor,
                                uncheckedColor = noteMutedColor,
                                checkmarkColor = cardColor
                            )
                        )
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (line.checked) {
                                noteMutedColor.copy(alpha = 0.85f)
                            } else {
                                noteTextColor
                            },
                            textDecoration = if (line.checked) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = noteTextColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (lines.size > 10) {
                Text(
                    text = "more",
                    style = MaterialTheme.typography.labelSmall,
                    color = noteMutedColor,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteColorMenu(
                    selectedColor = note.color,
                    onColorChange = onColorChange
                )
            }
        }
    }
}

@Composable
private fun NoteDetail(
    note: NoteCardData,
    onToggleTask: (Int) -> Unit,
    onTextSave: (String) -> Unit,
    onColorChange: (String) -> Unit,
    onClose: (String) -> Unit
) {
    var isEditing by remember(note.path) { mutableStateOf(false) }
    var draft by remember(note.path) { mutableStateOf(note.text) }
    val backgroundColor = noteCardColor(note.color)
    val noteColorScheme = MaterialTheme.colorScheme.copy(
        primary = noteTextColor,
        onPrimary = noteTextColor,
        onSurface = noteTextColor,
        onSurfaceVariant = noteMutedColor,
        onBackground = noteTextColor
    )

    MaterialTheme(colorScheme = noteColorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onClose(draft) }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Back to notes")
                }
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = noteTextColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                NoteColorMenu(
                    selectedColor = note.color,
                    onColorChange = onColorChange
                )
                IconButton(
                    onClick = {
                        if (isEditing && draft != note.text) onTextSave(draft)
                        isEditing = !isEditing
                    }
                ) {
                    if (isEditing) {
                        Icon(Icons.Filled.Check, contentDescription = "Show note")
                    } else {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit note")
                    }
                }
                if (isEditing) {
                    IconButton(
                        enabled = draft != note.text,
                        onClick = {
                            onTextSave(draft)
                        }
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save note")
                    }
                }
            }

            if (isEditing) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = noteTextColor)
                )
            } else {
                SelectionContainer {
                    MarkdownDocumentPreview(
                        source = note.text,
                        documentPath = note.path,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        onToggleTask = onToggleTask
                    )
                }
            }
        }
    }
}}

@Composable
private fun NoteColorMenu(
    selectedColor: String,
    onColorChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.Palette, contentDescription = "Choose note color")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            noteColorKeys.forEach { color ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(noteCardColor(color))
                            )
                            Text(
                                text = color,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                            if (color == selectedColor) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.padding(start = 8.dp).size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onColorChange(color)
                    }
                )
            }
        }
    }
}

private val noteTextColor = Color(0xFF202124)
private val noteMutedColor = Color(0xFF5F6368)

private fun noteCardColor(color: String): Color = when (normalizeNoteColorKey(color)) {
    "red" -> Color(0xFFF8D7DA)
    "orange" -> Color(0xFFFFE0B2)
    "yellow" -> Color(0xFFFFF9C4)
    "green" -> Color(0xFFDCEDC8)
    "teal" -> Color(0xFFB2DFDB)
    "blue" -> Color(0xFFD0E4FC)
    "purple" -> Color(0xFFE1D5F0)
    "brown" -> Color(0xFFE4D7C8)
    "gray" -> Color(0xFFE8EAED)
    else -> Color(0xFFF9FAFB)
}
