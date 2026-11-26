package com.github.gavr123456789.katana.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    onCloseRequest: () -> Unit,
    onPrintRequest: (() -> Unit)? = null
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
                titleText = title,
                leading = {
                    if (hasEntries && allowEntryPaneCollapse) {
                        PreviewHeaderIconButton(
                            tooltip = if (isEntryPaneCollapsed) "Show outline" else "Hide outline",
                            icon = if (isEntryPaneCollapsed) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (isEntryPaneCollapsed) "Show outline" else "Hide outline",
                            dimensions = dimensions,
                            onClick = onEntryPaneCollapseToggle
                        )
                    }
                    if (selectedEntry != null) {
                        PreviewHeaderIconButton(
                            tooltip = "Back to entries",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to entries",
                            dimensions = dimensions,
                            onClick = onBackToEntries
                        )
                    }
                }
            ) {
                if (viewModeLabel != null) {
                    PreviewHeaderTextButton(
                        label = viewModeLabel,
                        tooltip = viewModeTooltip ?: "Switch view mode",
                        dimensions = dimensions,
                        onClick = onViewModeClick
                    )
                }
                extraHeaderButtons.forEach { (label, details) ->
                    val (tooltip, active) = details
                    PreviewHeaderTextButton(
                        label = label,
                        tooltip = if (active) "Hide $tooltip" else "Show $tooltip",
                        dimensions = dimensions,
                        active = active,
                        onClick = { onExtraHeaderButton(label) }
                    )
                }
                if (themeLabel != null) {
                    PreviewHeaderTextButton(
                        label = themeLabel,
                        tooltip = themeTooltip ?: "Switch reading theme",
                        dimensions = dimensions,
                        onClick = onThemeClick
                    )
                }
                if (onPrintRequest != null) {
                    PreviewHeaderIconButton(
                        tooltip = "Print",
                        icon = Icons.Filled.Print,
                        contentDescription = "Print",
                        dimensions = dimensions,
                        onClick = onPrintRequest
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
