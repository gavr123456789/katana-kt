package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun DirectoryGroupHeader(
    title: String,
    isCollapsed: Boolean,
    isKeyboardFocused: Boolean,
    dimensions: UiDimensions,
    focusRequester: FocusRequester,
    onPointerPress: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onToggle: () -> Unit,
    onHeightChanged: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isKeyboardFocused) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .pointerInput(title) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press &&
                            (event.buttons.isPrimaryPressed || event.buttons.isSecondaryPressed)
                        ) {
                            onPointerPress()
                        }
                    }
                }
            }
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    onFocusChanged(true)
                } else {
                    onFocusChanged(false)
                }
            }
            .focusRequester(focusRequester)
            .clickable(
                role = Role.Button,
                onClickLabel = if (isCollapsed) {
                    "Expand $title group"
                } else {
                    "Collapse $title group"
                }
            ) { onToggle() }
            .semantics {
                stateDescription = if (isCollapsed) "Collapsed" else "Expanded"
            }
            .onSizeChanged { size ->
                onHeightChanged(size.height)
            }
            .padding(horizontal = dimensions.rowHorizontalPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isCollapsed) Icons.Filled.ChevronRight else Icons.Filled.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (isKeyboardFocused) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.secondary
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = dimensions.labelTextSize),
            color = if (isKeyboardFocused) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.secondary
        )
    }
}
