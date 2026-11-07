package com.github.gavr123456789.katana.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.gavr123456789.katana.models.NavigationTreeDuplicatePlacement
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun DirectoryHeaderActions(
    canCloseTree: Boolean,
    dimensions: UiDimensions,
    onCloseColumn: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenNativeTerminal: () -> Unit,
    onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit
) {
                    if (canCloseTree) {
                        PreviewHeaderIconButton(
                            tooltip = "Close column",
                            icon = Icons.Filled.Close,
                            contentDescription = "Close Column",
                            dimensions = dimensions,
                            onClick = onCloseColumn
                        )
                    } else {
                        PreviewHeaderIconButton(
                            tooltip = "Open terminal here",
                            icon = Icons.Filled.Terminal,
                            contentDescription = "Open Terminal",
                            dimensions = dimensions,
                            onSecondaryClick = onOpenNativeTerminal,
                            onClick = onOpenTerminal
                        )
                        PreviewHeaderIconButton(
                            tooltip = "Duplicate tree from this column",
                            icon = Icons.Filled.ContentCopy,
                            contentDescription = "Copy Column",
                            dimensions = dimensions,
                            onSecondaryClick = {
                                onCopyColumn(NavigationTreeDuplicatePlacement.AtListEnd)
                            },
                            onClick = {
                                onCopyColumn(NavigationTreeDuplicatePlacement.AfterSourceTree)
                            }
                        )
                    }
}
