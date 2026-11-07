package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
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
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    title: @Composable () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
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
                                        onHeaderClick()
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                title()
            }
            content()
        }
    }
}
