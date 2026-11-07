package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun PreviewHeaderSurface(
    path: String,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    focusRequester: FocusRequester?,
    onHeaderClick: (() -> Unit)?,
    onHeaderRightClick: () -> Unit,
    titleIcon: ImageVector? = null,
    titleText: String? = null,
    title: (@Composable () -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val resolvedTitle: @Composable () -> Unit = title ?: {
        Row(
            modifier = Modifier.padding(
                horizontal = dimensions.rowHorizontalPadding,
                vertical = dimensions.rowVerticalPadding
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (titleIcon != null) {
                Icon(
                    imageVector = titleIcon,
                    contentDescription = null,
                    modifier = Modifier.size(dimensions.headerIconSize)
                )
            }
            Text(
                text = titleText.orEmpty(),
                modifier = Modifier.padding(start = if (titleIcon == null) 0.dp else 8.dp),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                maxLines = 1
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().treeHeaderReorderDrag(treeIndex, onTreeDragChanged),
        color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = dimensions.scrollbarClearance),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leading?.invoke(this)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(path) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press) {
                                    focusRequester?.requestFocus()
                                    if (event.buttons.isSecondaryPressed) {
                                        onHeaderRightClick()
                                    } else if (event.buttons.isPrimaryPressed) {
                                        onHeaderClick?.invoke()
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                resolvedTitle()
            }
            content()
        }
    }
}

@Composable
internal fun PreviewNavHeaderSurface(
    path: String,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    focusRequester: FocusRequester,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    titleIcon: ImageVector? = null,
    titleText: String? = null,
    title: (@Composable () -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    isExpanded: Boolean? = null,
    onExpandClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    PreviewHeaderSurface(
        path = path,
        treeIndex = treeIndex,
        onTreeDragChanged = onTreeDragChanged,
        isTargetSelected = isTargetSelected,
        dimensions = dimensions,
        focusRequester = focusRequester,
        onHeaderClick = onHeaderClick,
        onHeaderRightClick = onHeaderRightClick,
        titleIcon = titleIcon,
        titleText = titleText,
        title = title,
        leading = leading
    ) {
        PreviewNavigationButtons(
            canNavigatePrevious = canNavigatePrevious,
            canNavigateNext = canNavigateNext,
            onNavigatePrevious = onNavigatePrevious,
            onNavigateNext = onNavigateNext,
            dimensions = dimensions
        )
        content()
        if (isExpanded != null && onExpandClick != null) {
            PreviewExpandButton(
                isExpanded = isExpanded,
                onExpandClick = onExpandClick,
                dimensions = dimensions
            )
        }
    }
}
