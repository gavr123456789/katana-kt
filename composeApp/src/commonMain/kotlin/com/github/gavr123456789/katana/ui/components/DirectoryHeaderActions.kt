package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun DirectoryHeaderActions(
    canCloseTree: Boolean,
    dimensions: UiDimensions,
    onCloseColumn: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenNativeTerminal: () -> Unit,
    onCopyColumn: () -> Unit
) {
                    if (canCloseTree) {
                        WithTooltip("Close column") {
                            IconButton(
                                onClick = onCloseColumn,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Column",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    } else {
                        WithTooltip("Open terminal here") {
                            IconButton(
                                onClick = onOpenTerminal,
                                modifier = Modifier
                                    .size(dimensions.headerButtonSize)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.buttons.isSecondaryPressed) {
                                                    event.changes.forEach { it.consume() }
                                                    onOpenNativeTerminal()
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = "Open Terminal",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                        WithTooltip("Duplicate tree from this column") {
                            IconButton(
                                onClick = onCopyColumn,
                                modifier = Modifier.size(dimensions.headerButtonSize)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy Column",
                                    modifier = Modifier.size(dimensions.headerIconSize)
                                )
                            }
                        }
                    }
}
