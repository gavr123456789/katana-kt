package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.isMacOS

@Composable
fun ActionBar(
    selectedCount: Int,
    visible: Boolean,
    onCopy: () -> Unit,
    allSelectedPinned: Boolean = false,
    onTogglePinned: () -> Unit = {},
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShowSelectedFiles: () -> Unit,
    showCreateFolderFromSelection: Boolean,
    onCreateFolderFromSelection: () -> Unit,
    onDelete: () -> Unit,
    showArchive: Boolean,
    onArchive: () -> Unit,
    showExtract: Boolean,
    onExtract: () -> Unit,
    onDismiss: () -> Unit
) {
    val targetHeight = if (visible) 44.dp else 0.dp
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = tween(250)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(animatedHeight)
            .clip(RectangleShape),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 3.dp,
            shape = MaterialTheme.shapes.medium
        ) {
            Row(
                modifier = Modifier.height(40.dp).padding(horizontal = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // count pill opens the list of selected files
                Surface(
                    modifier = Modifier.height(28.dp).clickable(onClick = onShowSelectedFiles),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Checklist,
                            contentDescription = "Show selected files",
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = selectedCount.toString(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                ActionBarButton(
                    if (allSelectedPinned) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (allSelectedPinned) "Unpin from top" else "Pin to top",
                    shortcut("P"),
                    onTogglePinned
                )
                VerticalDivider(modifier = Modifier.height(20.dp))
                ActionBarButton(Icons.Filled.ContentCopy, "Copy", shortcut("C"), onCopy)
                VerticalDivider(modifier = Modifier.height(20.dp))
                ActionBarButton(Icons.Filled.Edit, "Rename", "F2", onRename)
                VerticalDivider(modifier = Modifier.height(20.dp))
                ActionBarButton(Icons.Filled.DriveFileMove, "Move", shortcut("X"), onMove)
                VerticalDivider(modifier = Modifier.height(20.dp))
                if (showCreateFolderFromSelection) {
                    ActionBarButton(
                        Icons.Filled.CreateNewFolder,
                        "Create folder from selection",
                        shortcut("⇧N"),
                        onCreateFolderFromSelection
                    )
                    VerticalDivider(modifier = Modifier.height(20.dp))
                }
                if (showArchive) {
                    ActionBarButton(Icons.Filled.Archive, "Archive files", shortcut("⇧A"), onArchive)
                    VerticalDivider(modifier = Modifier.height(20.dp))
                }
                if (showExtract) {
                    ActionBarButton(Icons.Filled.Unarchive, "Extract ZIP", shortcut("⇧U"), onExtract)
                    VerticalDivider(modifier = Modifier.height(20.dp))
                }
                ActionBarButton(Icons.Filled.Delete, "Delete", if (isMacOS()) "⌫" else "Delete", onDelete)
                VerticalDivider(modifier = Modifier.height(20.dp))
                ActionBarButton(Icons.Filled.Close, "Close", "Esc", onDismiss)
            }
        }
    }
}

@Composable
private fun ActionBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    shortcut: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    WithTooltip("$description ($shortcut)") {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

private fun shortcut(key: String): String = if (isMacOS()) "⌘$key" else "Ctrl+$key"
