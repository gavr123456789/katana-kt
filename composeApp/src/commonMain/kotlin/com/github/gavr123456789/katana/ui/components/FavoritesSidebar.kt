package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.favoriteDragAutoScrollDelta
import com.github.gavr123456789.katana.data.WorkspaceState
import com.github.gavr123456789.katana.models.MountedVolume
import com.github.gavr123456789.katana.utils.getFileName
import kotlinx.coroutines.delay

@Composable
fun FavoritesSidebar(
    favoritePaths: List<String>,
    mountedVolumes: List<MountedVolume> = emptyList(),
    collapsed: Boolean,
    activePath: String,
    workspaces: List<WorkspaceState> = emptyList(),
    activeWorkspaceId: String? = null,
    isAvailable: (String) -> Boolean,
    onOpen: (String) -> Unit,
    onOpenAsNewTree: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (String, Int) -> Unit,
    onOpenWorkspace: (String) -> Unit,
    onRenameWorkspace: (String) -> Unit,
    onAddWorkspace: () -> Unit,
    onRemoveWorkspace: (String) -> Unit,
    onReorderWorkspace: (String, Int) -> Unit,
    onToggleCollapsed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val panelWidth = if (collapsed) 40.dp else 220.dp
    val animatedWidth by animateDpAsState(panelWidth)

    Surface(
        modifier = modifier
            .width(animatedWidth + 8.dp)
            .fillMaxHeight()
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium.copy(
            topEnd = CornerSize(0.dp),
            bottomEnd = CornerSize(0.dp)
        )
    ) {
        if (collapsed) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                WithTooltip("Expand favorites") {
                    IconButton(onClick = onToggleCollapsed, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Show favorites")
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp).padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Places", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    WithTooltip("Collapse favorites") {
                        IconButton(onClick = onToggleCollapsed, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Hide favorites")
                        }
                    }
                }
                HorizontalDivider()
                if (mountedVolumes.isNotEmpty()) {
                    Text(
                        "Locations",
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, end = 8.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    mountedVolumes.forEach { volume ->
                        key(volume.path) {
                            val available = isAvailable(volume.path)
                            val isActive = isPathInsideVolume(activePath, volume.path)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .clickable(enabled = available) { onOpen(volume.path) }
                                    .then(openOnMiddleClick(volume.path, onOpenAsNewTree)),
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (available) Icons.Filled.Storage else Icons.Filled.WarningAmber,
                                        contentDescription = if (available) "Storage location" else "Unavailable storage location",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    Column(Modifier.weight(1f).padding(start = 7.dp, end = 2.dp)) {
                                        Text(
                                            text = volume.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        if (volume.displayPath != volume.name) {
                                            Text(
                                                text = volume.displayPath,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                }
                Text(
                    "Workspaces",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 10.dp, end = 4.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    WithTooltip("Add workspace") {
                        IconButton(onClick = onAddWorkspace, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = "Add workspace", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (workspaces.isEmpty()) {
                    Text(
                        "No workspaces",
                        modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val workspaceListState = rememberLazyListState()
                    var draggingWorkspaceId by remember { mutableStateOf<String?>(null) }
                    var workspaceDragStartRowOffset by remember { mutableFloatStateOf(0f) }
                    var workspaceDragOffset by remember { mutableFloatStateOf(0f) }
                    var workspaceDragPointerY by remember { mutableFloatStateOf(0f) }
                    val latestWorkspaces by rememberUpdatedState(workspaces)
                    val latestOnReorderWorkspace by rememberUpdatedState(onReorderWorkspace)
                    val workspaceDensity = LocalDensity.current
                    val workspaceEdgeThresholdPx = with(workspaceDensity) { 48.dp.toPx() }
                    val workspaceMaxScrollStepPx = with(workspaceDensity) { 20.dp.toPx() }

                    LazyColumn(
                        state = workspaceListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .padding(horizontal = 6.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(workspaces, key = { _, workspace -> workspace.id }) { index, workspace ->
                            val isActive = workspace.id == activeWorkspaceId
                            val workspaceRowOffset = workspaceListState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == workspace.id }
                                ?.offset
                                ?.toFloat() ?: 0f
                            val isDraggingWorkspace = draggingWorkspaceId == workspace.id
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (isDraggingWorkspace) {
                                            translationY = workspaceDragStartRowOffset + workspaceDragOffset - workspaceRowOffset
                                            shadowElevation = 8f
                                            alpha = 0.92f
                                        }
                                    }
                                    .pointerInput(workspace.id) {
                                        var pointerOffsetY = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { offset ->
                                                draggingWorkspaceId = workspace.id
                                                workspaceDragOffset = 0f
                                                pointerOffsetY = offset.y
                                                workspaceDragStartRowOffset = workspaceListState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.key == workspace.id }
                                                    ?.offset
                                                    ?.toFloat() ?: 0f
                                                workspaceDragPointerY = workspaceDragStartRowOffset + pointerOffsetY
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                workspaceDragOffset += amount.y
                                                workspaceDragPointerY = workspaceDragStartRowOffset + pointerOffsetY + workspaceDragOffset
                                                val target = workspaceListState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { workspaceDragPointerY < it.offset + it.size / 2f }
                                                    ?: workspaceListState.layoutInfo.visibleItemsInfo.lastOrNull()
                                                val targetIndex = target?.index
                                                if (targetIndex != null && latestWorkspaces.getOrNull(targetIndex)?.id != workspace.id) {
                                                    latestOnReorderWorkspace(workspace.id, targetIndex)
                                                }
                                            },
                                            onDragEnd = {
                                                draggingWorkspaceId = null
                                                workspaceDragOffset = 0f
                                                workspaceDragPointerY = 0f
                                            },
                                            onDragCancel = {
                                                draggingWorkspaceId = null
                                                workspaceDragOffset = 0f
                                                workspaceDragPointerY = 0f
                                            }
                                        )
                                    }
                                    .clickable { onOpenWorkspace(workspace.id) },
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Workspaces,
                                        contentDescription = "Workspace",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = workspace.name,
                                        modifier = Modifier.weight(1f).padding(start = 7.dp, end = 2.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    IconButton(onClick = { onRenameWorkspace(workspace.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Rename ${workspace.name}",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (workspaces.size > 1) {
                                        IconButton(onClick = { onRemoveWorkspace(workspace.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove ${workspace.name}",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.DragIndicator,
                                        contentDescription = "Hold and drag to reorder workspace",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    LaunchedEffect(draggingWorkspaceId) {
                        val workspaceId = draggingWorkspaceId ?: return@LaunchedEffect
                        while (draggingWorkspaceId == workspaceId) {
                            val layout = workspaceListState.layoutInfo
                            val scrollDelta = favoriteDragAutoScrollDelta(
                                pointerY = workspaceDragPointerY,
                                viewportStart = layout.viewportStartOffset.toFloat(),
                                viewportEnd = layout.viewportEndOffset.toFloat(),
                                edgeSize = workspaceEdgeThresholdPx,
                                maxStep = workspaceMaxScrollStepPx
                            )
                            if (scrollDelta != 0f) {
                                workspaceListState.scrollBy(scrollDelta)
                                val targetIndex = layout.visibleItemsInfo
                                    .firstOrNull { workspaceDragPointerY < it.offset + it.size / 2f }
                                    ?.index
                                if (targetIndex != null && latestWorkspaces.getOrNull(targetIndex)?.id != workspaceId) {
                                    latestOnReorderWorkspace(workspaceId, targetIndex)
                                }
                            }
                            delay(16)
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                if (favoritePaths.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopStart) {
                        Text("No favorite folders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val listState = rememberLazyListState()
                    var draggingPath by remember { mutableStateOf<String?>(null) }
                    var dragStartRowOffset by remember { mutableFloatStateOf(0f) }
                    var dragOffset by remember { mutableFloatStateOf(0f) }
                    var dragPointerY by remember { mutableFloatStateOf(0f) }
                    val latestPaths by rememberUpdatedState(favoritePaths)
                    val latestOnReorder by rememberUpdatedState(onReorder)
                    val density = LocalDensity.current
                    val edgeThresholdPx = with(density) { 56.dp.toPx() }
                    val maxScrollStepPx = with(density) { 24.dp.toPx() }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(favoritePaths, key = { _, path -> path }) { index, path ->
                            val available = isAvailable(path)
                            val isActive = path == activePath
                            val rowOffset = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == path }
                                ?.offset
                                ?.toFloat() ?: 0f
                            val isDragging = draggingPath == path

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationY = dragStartRowOffset + dragOffset - rowOffset
                                            shadowElevation = 8f
                                            alpha = 0.92f
                                        }
                                    }
                                    .semantics {
                                        contentDescription = if (available) {
                                            "Favorite folder $path. Hold and drag to reorder"
                                        } else {
                                            "Unavailable favorite folder $path. Hold and drag to reorder"
                                        }
                                    }
                                    .pointerInput(path) {
                                        var pointerOffsetY = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { offset ->
                                                draggingPath = path
                                                dragOffset = 0f
                                                pointerOffsetY = offset.y
                                                dragStartRowOffset = listState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.key == path }
                                                    ?.offset
                                                    ?.toFloat() ?: 0f
                                                dragPointerY = dragStartRowOffset + pointerOffsetY
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount.y
                                                val pointerY = dragStartRowOffset + pointerOffsetY + dragOffset
                                                dragPointerY = pointerY
                                                val visibleItems = listState.layoutInfo.visibleItemsInfo
                                                val target = visibleItems.firstOrNull {
                                                    pointerY < it.offset + it.size / 2f
                                                } ?: visibleItems.lastOrNull()
                                                val targetIndex = target?.index
                                                if (targetIndex != null && latestPaths.getOrNull(targetIndex) != path) {
                                                    latestOnReorder(path, targetIndex)
                                                }
                                            },
                                            onDragEnd = {
                                                draggingPath = null
                                                dragOffset = 0f
                                                dragPointerY = 0f
                                            },
                                            onDragCancel = {
                                                draggingPath = null
                                                dragOffset = 0f
                                                dragPointerY = 0f
                                            }
                                        )
                                    },
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpen(path) }
                                        .then(openOnMiddleClick(path, onOpenAsNewTree))
                                        .padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (available) Icons.Filled.Folder else Icons.Filled.WarningAmber,
                                        contentDescription = if (available) "Folder" else "Unavailable folder",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    Column(Modifier.weight(1f).padding(start = 7.dp, end = 2.dp)) {
                                        Text(
                                            text = getFileName(path),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = if (available) path else "Unavailable · $path",
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (available) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Icon(Icons.Filled.DragIndicator, contentDescription = "Hold and drag to reorder", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    IconButton(onClick = { onRemove(path) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove ${getFileName(path)} from favorites", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    LaunchedEffect(draggingPath) {
                        val path = draggingPath ?: return@LaunchedEffect
                        while (draggingPath == path) {
                            val layout = listState.layoutInfo
                            val scrollDelta = favoriteDragAutoScrollDelta(
                                pointerY = dragPointerY,
                                viewportStart = layout.viewportStartOffset.toFloat(),
                                viewportEnd = layout.viewportEndOffset.toFloat(),
                                edgeSize = edgeThresholdPx,
                                maxStep = maxScrollStepPx
                            )
                            if (scrollDelta != 0f) {
                                listState.scrollBy(scrollDelta)
                                val pointerY = dragPointerY
                                val visibleItems = listState.layoutInfo.visibleItemsInfo
                                val targetIndex = visibleItems.firstOrNull {
                                    pointerY < it.offset + it.size / 2f
                                }?.index ?: visibleItems.lastOrNull()?.index
                                if (targetIndex != null && latestPaths.getOrNull(targetIndex) != path) {
                                    latestOnReorder(path, targetIndex)
                                }
                            }
                            delay(16)
                        }
                    }
                }
            }
        }
    }
}

private fun openOnMiddleClick(
    path: String,
    onOpenAsNewTree: (String) -> Unit
): Modifier = Modifier.pointerInput(path) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press && event.buttons.isTertiaryPressed) {
                event.changes.forEach { it.consume() }
                onOpenAsNewTree(path)
            }
        }
    }
}

private fun isPathInsideVolume(path: String, volumePath: String): Boolean {
    val normalizedPath = path.trimEnd('/', '\\')
    val normalizedRoot = volumePath.trimEnd('/', '\\')
    return normalizedPath.equals(normalizedRoot, ignoreCase = true) ||
        normalizedPath.startsWith("$normalizedRoot/", ignoreCase = true) ||
        normalizedPath.startsWith("$normalizedRoot\\", ignoreCase = true)
}
