package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.models.flattenPreviewEntries
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.ReaderFocusStage
import com.github.gavr123456789.katana.ui.UiDimensions

private val entryPaneWidth = 260.dp
private val entryIndent = 14.dp

/** a generic preview column that first shows selectable entries and then their content */
@Composable
fun StructuredPreviewColumn(
    path: String,
    title: String,
    entries: List<PreviewEntry>,
    selectedEntryId: String?,
    showContentWithoutSelection: Boolean,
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
    onKeyboardFocusStageChanged: (ReaderFocusStage) -> Unit = {},
    onKeyboardFocusedEntryChanged: (String?) -> Unit = {},
    onKeyboardEntryActivated: (String) -> Unit = {},
    onKeyboardContentLeft: () -> Unit = {},
    onKeyboardOutlineLeft: () -> Unit = {},
    allowEntryPaneCollapse: Boolean = false,
    showContentBesideEntries: Boolean = false,
    activeEntryId: String? = null,
    isTextInputFocused: Boolean = false,
    onEntryClick: (PreviewEntry) -> Unit,
    onBackToEntries: () -> Unit,
    viewModeLabel: String? = null,
    viewModeTooltip: String? = null,
    onViewModeClick: () -> Unit = {},
    extraHeaderButtons: List<Pair<String, Pair<String, Boolean>>> = emptyList(),
    onExtraHeaderButton: (String) -> Unit = {},
    themeLabel: String? = null,
    themeTooltip: String? = null,
    onThemeClick: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val focusRequester = remember(path) { FocusRequester() }
    val outlineFocusRequester = remember(path) { FocusRequester() }
    var focusStage by remember(path) { mutableStateOf(ReaderFocusStage.FILES) }
    var awaitingOutlineFocus by remember(path) { mutableStateOf(false) }
    var collapsedEntryIds by remember(path, entries) { mutableStateOf(emptySet<String>()) }
    // controls the whole list pane not individual groups
    var isEntryPaneCollapsed by remember(path) { mutableStateOf(false) }
    val selectedEntry = selectedEntryId?.let { id ->
        entries.firstNotNullOfOrNull { it.find(id) }
    }
    val hasEntries = entries.isNotEmpty()
    val showEntryPane = hasEntries &&
        !isEntryPaneCollapsed &&
        !(showContentWithoutSelection && selectedEntry == null)
    val hasSelection = selectedEntry != null || showContentWithoutSelection

    androidx.compose.runtime.LaunchedEffect(path, shouldRequestKeyboardFocus, keyboardFocusStage) {
        if (shouldRequestKeyboardFocus && (hasSelection || keyboardFocusStage != null)) {
            focusStage = when {
                keyboardFocusStage == ReaderFocusStage.CONTENT -> ReaderFocusStage.CONTENT
                hasEntries -> ReaderFocusStage.OUTLINE
                else -> {
                    awaitingOutlineFocus = true
                    ReaderFocusStage.CONTENT
                }
            }
            onKeyboardFocusRequestConsumed()
        }
    }

    androidx.compose.runtime.LaunchedEffect(hasEntries, awaitingOutlineFocus) {
        if (awaitingOutlineFocus && hasEntries) {
            focusStage = ReaderFocusStage.OUTLINE
            awaitingOutlineFocus = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(focusStage, hasEntries) {
        when (focusStage) {
            ReaderFocusStage.OUTLINE -> if (hasEntries) outlineFocusRequester.requestFocus()
            ReaderFocusStage.CONTENT -> focusRequester.requestFocus()
            ReaderFocusStage.FILES -> Unit
        }
    }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else if ((event.key == Key.Delete || event.key == Key.Backspace) && !isTextInputFocused) {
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
                Row(
                    modifier = Modifier.padding(end = dimensions.scrollbarClearance),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasEntries && allowEntryPaneCollapse) {
                        WithTooltip(if (isEntryPaneCollapsed) "Show outline" else "Hide outline") {
                            IconButton(
                                onClick = { isEntryPaneCollapsed = !isEntryPaneCollapsed },
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = if (isEntryPaneCollapsed) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                    contentDescription = if (isEntryPaneCollapsed) "Show outline" else "Hide outline",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    }
                    if (selectedEntry != null) {
                        WithTooltip("Back to entries") {
                            IconButton(
                                onClick = onBackToEntries,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to entries",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    }
                    Text(
                        text = title,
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
                    if (viewModeLabel != null) {
                        WithTooltip(viewModeTooltip ?: "Switch view mode") {
                            IconButton(
                                onClick = onViewModeClick,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Text(
                                    text = viewModeLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                                )
                            }
                        }
                    }
                    extraHeaderButtons.forEach { (label, details) ->
                        val (tooltip, active) = details
                        WithTooltip(if (active) "Hide $tooltip" else "Show $tooltip") {
                            IconButton(
                                onClick = { onExtraHeaderButton(label) },
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = dimensions.headerTextSize,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                    if (themeLabel != null) {
                        WithTooltip(themeTooltip ?: "Switch reading theme") {
                            IconButton(
                                onClick = onThemeClick,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Text(
                                    text = themeLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                                )
                            }
                        }
                    }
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
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused && focusStage != ReaderFocusStage.OUTLINE) {
                        focusStage = ReaderFocusStage.CONTENT
                        onKeyboardFocusStageChanged(ReaderFocusStage.CONTENT)
                    } }
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (!keyboardShortcutsEnabled) return@onPreviewKeyEvent false
                        // these arrows belong to content only while the content pane is focused
                        if (focusStage != ReaderFocusStage.CONTENT) return@onPreviewKeyEvent false
                        if (isTextInputFocused) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    focusStage = ReaderFocusStage.OUTLINE
                                    onKeyboardContentLeft()
                                }
                                true
                            }
                            Key.DirectionRight -> true
                            else -> false
                        }
                    }
            ) {
                if (showEntryPane) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        EntryPane(
                            entries = entries,
                            collapsedEntryIds = collapsedEntryIds,
                            selectedEntryId = selectedEntryId,
                            activeEntryId = activeEntryId,
                            isKeyboardTarget = focusStage == ReaderFocusStage.OUTLINE,
                            focusRequester = outlineFocusRequester,
                            onStageFocused = { onKeyboardFocusStageChanged(ReaderFocusStage.OUTLINE) },
                            onFocusedEntryChanged = onKeyboardFocusedEntryChanged,
                            onEntryActivated = { id ->
                                onKeyboardEntryActivated(id)
                            },
                            onNavigateLeft = {
                                focusStage = ReaderFocusStage.FILES
                                onKeyboardOutlineLeft()
                            },
                            width = if (isExpanded) entryPaneWidth else (entryPaneWidth.value * 0.72f).dp,
                            dimensions = dimensions,
                            onToggleCollapsed = { id ->
                                collapsedEntryIds = if (id in collapsedEntryIds) {
                                    collapsedEntryIds - id
                                } else {
                                    collapsedEntryIds + id
                                }
                            },
                            onEntryClick = onEntryClick
                        )
                        if (selectedEntry != null || showContentBesideEntries) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .onFocusChanged { if (it.hasFocus && focusStage != ReaderFocusStage.CONTENT) {
                                        focusStage = ReaderFocusStage.CONTENT
                                        onKeyboardFocusStageChanged(ReaderFocusStage.CONTENT)
                                    } }
                            ) {
                                content()
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                } else {
                    content()
                }
            }
        }
    }
}

@Composable
fun EntryPane(
    entries: List<PreviewEntry>,
    collapsedEntryIds: Set<String>,
    selectedEntryId: String?,
    activeEntryId: String?,
    isKeyboardTarget: Boolean,
    focusRequester: FocusRequester,
    onStageFocused: () -> Unit,
    onFocusedEntryChanged: (String?) -> Unit,
    onEntryActivated: (String) -> Unit,
    onNavigateLeft: () -> Unit,
    width: Dp,
    dimensions: UiDimensions,
    onToggleCollapsed: (String) -> Unit,
    onEntryClick: (PreviewEntry) -> Unit
) {
    val listState = rememberLazyListState()
    val visibleEntries = remember(entries, collapsedEntryIds) {
        flattenPreviewEntries(entries, collapsedEntryIds)
    }

    androidx.compose.runtime.LaunchedEffect(isKeyboardTarget, visibleEntries) {
        if (isKeyboardTarget) focusRequester.requestFocus()
    }

    val keyboardScope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(activeEntryId, visibleEntries) {
        val index = visibleEntries.indexOfFirst { it.id == activeEntryId }
        if (index >= 0) {
            keyboardScope.keepKeyboardItemVisible(
                listState = listState,
                targetIndex = index,
                sourceIndex = (index - 1).takeIf { it >= 0 },
                direction = 1,
                canCountItem = { true }
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .onFocusChanged { if (it.isFocused) onStageFocused() }
            .focusRequester(focusRequester)
            .focusable()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .onPreviewKeyEvent { event ->
                if (!isKeyboardTarget) return@onPreviewKeyEvent false
                val index = visibleEntries.indexOfFirst { it.id == activeEntryId }.takeIf { it >= 0 } ?: 0
                when (event.key) {
                    Key.DirectionUp -> {
                        if (event.type == KeyEventType.KeyDown && visibleEntries.isNotEmpty()) {
                            onFocusedEntryChanged(visibleEntries[(index - 1).coerceAtLeast(0)].id)
                        }
                        true
                    }
                    Key.DirectionDown -> {
                        if (event.type == KeyEventType.KeyDown && visibleEntries.isNotEmpty()) {
                            onFocusedEntryChanged(visibleEntries[(index + 1).coerceAtMost(visibleEntries.lastIndex)].id)
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        if (event.type == KeyEventType.KeyDown) {
                            val target = activeEntryId ?: visibleEntries.firstOrNull()?.id
                            if (target != null) {
                                onEntryActivated(target)
                            }
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        if (event.type == KeyEventType.KeyDown) onNavigateLeft()
                        true
                    }
                    else -> false
                }
            }
    ) {
        if (visibleEntries.isEmpty()) {
            item(key = "preview_entry_empty") {
                Text(
                    text = "No entries",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            items(
                items = visibleEntries,
                key = { it.id }
            ) { entry ->
                val depth = entryDepth(entries, entry.id)
                EntryRow(
                    entry = entry,
                    depth = depth,
                    isCollapsed = entry.isGroup && entry.id in collapsedEntryIds,
                    isSelected = entry.id == (selectedEntryId ?: activeEntryId),
                    dimensions = dimensions,
                    onClick = {
                        if (entry.isGroup) {
                            onToggleCollapsed(entry.id)
                        }
                        onEntryClick(entry)
                    }
                )
            }
        }
    }
}

private fun entryDepth(entries: List<PreviewEntry>, id: String): Int {
    fun visit(entry: PreviewEntry, depth: Int): Int? {
        if (entry.id == id) return depth
        return entry.children.firstNotNullOfOrNull { visit(it, depth + 1) }
    }
    return entries.firstNotNullOfOrNull { visit(it, 0) } ?: 0
}

@Composable
private fun EntryRow(
    entry: PreviewEntry,
    depth: Int,
    isCollapsed: Boolean,
    isSelected: Boolean,
    dimensions: UiDimensions,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * entryIndent.value).dp, bottom = 3.dp)
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface.copy(alpha = 0.02f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 8.dp,
                vertical = dimensions.rowVerticalPadding
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    entry.isGroup -> Icons.Filled.Folder
                    else -> Icons.Filled.TableChart
                },
                contentDescription = null,
                modifier = Modifier.size(dimensions.iconSize),
                tint = if (entry.isGroup) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = dimensions.contentTextSize,
                        fontWeight = if (entry.isGroup) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                entry.subtitle?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = dimensions.labelTextSize),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (entry.isGroup) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Filled.Close else Icons.Filled.Visibility,
                    contentDescription = if (isCollapsed) "Expand entry" else "Collapse entry",
                    modifier = Modifier.size(dimensions.iconSize),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(1.dp))
        }
    }
}
