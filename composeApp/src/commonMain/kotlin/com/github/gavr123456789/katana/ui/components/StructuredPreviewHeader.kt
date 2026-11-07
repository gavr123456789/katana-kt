package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun StructuredPreviewHeader(
    hasEntries: Boolean,
    allowEntryPaneCollapse: Boolean,
    isEntryPaneCollapsed: Boolean,
    onEntryPaneCollapseToggle: () -> Unit,
    selectedEntry: PreviewEntry?,
    onBackToEntries: () -> Unit,
    title: String,
    path: String,
    dimensions: UiDimensions,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    viewModeLabel: String?,
    viewModeTooltip: String?,
    onViewModeClick: () -> Unit,
    extraHeaderButtons: List<Pair<String, Pair<String, Boolean>>>,
    onExtraHeaderButton: (String) -> Unit,
    themeLabel: String?,
    themeTooltip: String?,
    onThemeClick: () -> Unit,
    isExpanded: Boolean,
    treeIndex: Int,
    isTargetSelected: Boolean,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit
) {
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
                                onClick = onEntryPaneCollapseToggle,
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
                    PreviewExpandButton(
                            isExpanded = isExpanded,
                            onExpandClick = onExpandClick,
                            dimensions = dimensions
                        )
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
}
