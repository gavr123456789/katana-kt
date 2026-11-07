package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.models.flattenPreviewEntries
import com.github.gavr123456789.katana.ui.UiDimensions

private val entryIndent = 14.dp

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

internal fun entryDepth(entries: List<PreviewEntry>, id: String): Int {
    fun visit(entry: PreviewEntry, depth: Int): Int? {
        if (entry.id == id) return depth
        return entry.children.firstNotNullOfOrNull { visit(it, depth + 1) }
    }
    return entries.firstNotNullOfOrNull { visit(it, 0) } ?: 0
}

@Composable
internal fun EntryRow(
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
