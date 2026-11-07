package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.PreviewEntry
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
            StructuredPreviewHeader(
                hasEntries = hasEntries,
                allowEntryPaneCollapse = allowEntryPaneCollapse,
                isEntryPaneCollapsed = isEntryPaneCollapsed,
                onEntryPaneCollapseToggle = { isEntryPaneCollapsed = !isEntryPaneCollapsed },
                selectedEntry = selectedEntry,
                onBackToEntries = onBackToEntries,
                title = title,
                path = path,
                dimensions = dimensions,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                viewModeLabel = viewModeLabel,
                viewModeTooltip = viewModeTooltip,
                onViewModeClick = onViewModeClick,
                extraHeaderButtons = extraHeaderButtons,
                onExtraHeaderButton = onExtraHeaderButton,
                themeLabel = themeLabel,
                themeTooltip = themeTooltip,
                onThemeClick = onThemeClick,
                isExpanded = isExpanded,
                treeIndex = treeIndex,
                isTargetSelected = isTargetSelected,
                onTreeDragChanged = onTreeDragChanged,
                onExpandClick = onExpandClick,
                onCloseRequest = onCloseRequest
            )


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
