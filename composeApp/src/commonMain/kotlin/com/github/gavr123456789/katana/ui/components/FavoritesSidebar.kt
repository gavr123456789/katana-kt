package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.data.FinderNavigationMode
import com.github.gavr123456789.katana.data.WorkspaceState
import com.github.gavr123456789.katana.models.MountedVolume
import com.github.gavr123456789.katana.models.favoriteDragAutoScrollDelta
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
    navigationMode: FinderNavigationMode = FinderNavigationMode.COLUMNS,
    onNavigationModeChange: (FinderNavigationMode) -> Unit = {},
    isAvailable: (String) -> Boolean,
    onOpen: (String) -> Unit,
    onOpenAsNewTree: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (String, Int) -> Unit,
    onOpenWorkspace: (String) -> Unit,
    onRenameWorkspace: (String, String) -> Unit,
    onAddWorkspace: () -> Unit,
    onRemoveWorkspace: (String) -> Unit,
    onReorderWorkspace: (String, Int) -> Unit,
    onToggleActiveFavorite: () -> Unit,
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

                val listState = rememberLazyListState()
                var draggingWorkspaceId by remember { mutableStateOf<String?>(null) }
                var workspaceDragStartRowOffset by remember { mutableFloatStateOf(0f) }
                var workspaceDragOffset by remember { mutableFloatStateOf(0f) }
                var workspaceDragPointerY by remember { mutableFloatStateOf(0f) }
                var draggingPath by remember { mutableStateOf<String?>(null) }
                var dragStartRowOffset by remember { mutableFloatStateOf(0f) }
                var dragOffset by remember { mutableFloatStateOf(0f) }
                var dragPointerY by remember { mutableFloatStateOf(0f) }
                val latestWorkspaces by rememberUpdatedState(workspaces)
                val latestOnReorderWorkspace by rememberUpdatedState(onReorderWorkspace)
                val latestPaths by rememberUpdatedState(favoritePaths)
                val latestOnReorder by rememberUpdatedState(onReorder)
                val density = LocalDensity.current
                val workspaceEdgeThresholdPx = with(density) { 48.dp.toPx() }
                val workspaceMaxScrollStepPx = with(density) { 20.dp.toPx() }
                val edgeThresholdPx = with(density) { 56.dp.toPx() }
                val maxScrollStepPx = with(density) { 24.dp.toPx() }

                fun workspaceItemInfo() = listState.layoutInfo.visibleItemsInfo.filter {
                    it.key.toString().startsWith("workspace:")
                }

                fun favoriteItemInfo() = listState.layoutInfo.visibleItemsInfo.filter {
                    it.key.toString().startsWith("favorite:")
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    contentPadding = PaddingValues(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "workspaces_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Workspaces",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = { onNavigationModeChange(FinderNavigationMode.COLUMNS) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text(
                                            "Cols",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (navigationMode == FinderNavigationMode.COLUMNS) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    TextButton(
                                        onClick = { onNavigationModeChange(FinderNavigationMode.GRAPH) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text(
                                            "Graph",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (navigationMode == FinderNavigationMode.GRAPH) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                            WithTooltip("Add workspace") {
                                IconButton(onClick = onAddWorkspace, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add workspace", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (workspaces.isEmpty()) {
                        item(key = "workspaces_empty") {
                            Text(
                                "No workspaces",
                                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        itemsIndexed(workspaces, key = { _, workspace -> "workspace:${workspace.id}" }) { _, workspace ->
                            var editing by remember(workspace.id) { mutableStateOf(false) }
                            var draft by remember(workspace.id) { mutableStateOf(workspace.name) }
                            var hadFocus by remember(workspace.id) { mutableStateOf(false) }
                            val focusRequester = remember { FocusRequester() }
                            fun save() {
                                if (!editing) return
                                editing = false
                                hadFocus = false
                                onRenameWorkspace(workspace.id, draft.trim().ifEmpty { "Workspace" })
                            }
                            LaunchedEffect(editing) {
                                if (editing) focusRequester.requestFocus()
                            }
                            val itemKey = "workspace:${workspace.id}"
                            val isActive = workspace.id == activeWorkspaceId
                            val rowOffset = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == itemKey }
                                ?.offset
                                ?.toFloat() ?: 0f
                            val isDragging = draggingWorkspaceId == workspace.id

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationY = workspaceDragStartRowOffset + workspaceDragOffset - rowOffset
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
                                                workspaceDragStartRowOffset = listState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.key == itemKey }
                                                    ?.offset
                                                    ?.toFloat() ?: 0f
                                                workspaceDragPointerY = workspaceDragStartRowOffset + pointerOffsetY
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                workspaceDragOffset += amount.y
                                                workspaceDragPointerY = workspaceDragStartRowOffset + pointerOffsetY + workspaceDragOffset
                                                val target = workspaceItemInfo().firstOrNull {
                                                    workspaceDragPointerY < it.offset + it.size / 2f
                                                } ?: workspaceItemInfo().lastOrNull()
                                                val targetId = target?.key?.toString()?.removePrefix("workspace:")
                                                val targetIndex = targetId?.let { id -> latestWorkspaces.indexOfFirst { it.id == id } }
                                                if (targetIndex != null && targetIndex >= 0 && latestWorkspaces.getOrNull(targetIndex)?.id != workspace.id) {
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
                                    },
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable { if (!editing) onOpenWorkspace(workspace.id) }
                                        .padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Workspaces, contentDescription = "Workspace", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    if (editing) {
                                        BasicTextField(
                                            value = draft,
                                            onValueChange = { draft = it },
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(start = 7.dp, end = 2.dp)
                                                .focusRequester(focusRequester)
                                                .onFocusChanged { state ->
                                                    hadFocus = state.isFocused || hadFocus
                                                    if (hadFocus && !state.isFocused) save()
                                                }
                                                .onPreviewKeyEvent { event ->
                                                    if (event.type == KeyEventType.KeyDown &&
                                                        (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                                    ) {
                                                        save()
                                                        true
                                                    } else false
                                                },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { save() }),
                                            textStyle = MaterialTheme.typography.labelLarge.copy(
                                                color = if (isActive) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        )
                                    } else {
                                        Text(
                                            text = workspace.name,
                                            modifier = Modifier.weight(1f).padding(start = 7.dp, end = 2.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    IconButton(onClick = { editing = true; draft = workspace.name }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Rename ${workspace.name}", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (workspaces.size > 1) {
                                        IconButton(onClick = { onRemoveWorkspace(workspace.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Filled.Close, contentDescription = "Remove ${workspace.name}", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.Filled.DragIndicator, contentDescription = "Hold and drag to reorder workspace", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    item(key = "favorites_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Favorites",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WithTooltip(
                                if (activePath in favoritePaths) "Remove active folder from favorites"
                                else "Add active folder to favorites"
                            ) {
                                IconButton(onClick = onToggleActiveFavorite, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        imageVector = if (activePath in favoritePaths) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = if (activePath in favoritePaths) "Remove active folder from favorites" else "Add active folder to favorites",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (favoritePaths.isEmpty()) {
                        item(key = "favorites_empty") {
                            Text(
                                "No favorite folders",
                                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        itemsIndexed(favoritePaths, key = { _, path -> "favorite:$path" }) { _, path ->
                            val itemKey = "favorite:$path"
                            val available = isAvailable(path)
                            val isActive = path == activePath
                            val rowOffset = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == itemKey }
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
                                        contentDescription = if (available) "Favorite folder $path. Hold and drag to reorder" else "Unavailable favorite folder $path. Hold and drag to reorder"
                                    }
                                    .pointerInput(path) {
                                        var pointerOffsetY = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { offset ->
                                                draggingPath = path
                                                dragOffset = 0f
                                                pointerOffsetY = offset.y
                                                dragStartRowOffset = listState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.key == itemKey }
                                                    ?.offset
                                                    ?.toFloat() ?: 0f
                                                dragPointerY = dragStartRowOffset + pointerOffsetY
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount.y
                                                dragPointerY = dragStartRowOffset + pointerOffsetY + dragOffset
                                                val target = favoriteItemInfo().firstOrNull {
                                                    dragPointerY < it.offset + it.size / 2f
                                                } ?: favoriteItemInfo().lastOrNull()
                                                val targetPath = target?.key?.toString()?.removePrefix("favorite:")
                                                val targetIndex = targetPath?.let { favorite -> latestPaths.indexOf(favorite) }
                                                if (targetIndex != null && targetIndex >= 0 && latestPaths.getOrNull(targetIndex) != path) {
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
                                        Text(getFileName(path), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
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

                    if (mountedVolumes.isNotEmpty()) {
                        item(key = "locations_header") {
                            Text(
                                "Locations",
                                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp, bottom = 2.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        itemsIndexed(mountedVolumes, key = { _, volume -> "location:${volume.path}" }) { _, volume ->
                            val available = isAvailable(volume.path)
                            val isActive = isPathInsideVolume(activePath, volume.path)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable(enabled = available) { onOpen(volume.path) }
                                        .then(openOnMiddleClick(volume.path, onOpenAsNewTree))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (available) Icons.Filled.Storage else Icons.Filled.WarningAmber,
                                        contentDescription = if (available) "Storage location" else "Unavailable storage location",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                    Column(Modifier.weight(1f).padding(start = 7.dp, end = 2.dp)) {
                                        Text(volume.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                        if (volume.displayPath != volume.name) {
                                            Text(volume.displayPath, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "locations_divider") {
                            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }

                LaunchedEffect(draggingWorkspaceId) {
                    val workspaceId = draggingWorkspaceId ?: return@LaunchedEffect
                    while (draggingWorkspaceId == workspaceId) {
                        val layout = listState.layoutInfo
                        val scrollDelta = favoriteDragAutoScrollDelta(
                            pointerY = workspaceDragPointerY,
                            viewportStart = layout.viewportStartOffset.toFloat(),
                            viewportEnd = layout.viewportEndOffset.toFloat(),
                            edgeSize = workspaceEdgeThresholdPx,
                            maxStep = workspaceMaxScrollStepPx
                        )
                        if (scrollDelta != 0f) {
                            listState.scrollBy(scrollDelta)
                            val target = workspaceItemInfo().firstOrNull {
                                workspaceDragPointerY < it.offset + it.size / 2f
                            } ?: workspaceItemInfo().lastOrNull()
                            val targetId = target?.key?.toString()?.removePrefix("workspace:")
                            val targetIndex = targetId?.let { id -> latestWorkspaces.indexOfFirst { it.id == id } }
                            if (targetIndex != null && targetIndex >= 0 && latestWorkspaces.getOrNull(targetIndex)?.id != workspaceId) {
                                latestOnReorderWorkspace(workspaceId, targetIndex)
                            }
                        }
                        delay(16)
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
                            val target = favoriteItemInfo().firstOrNull {
                                dragPointerY < it.offset + it.size / 2f
                            } ?: favoriteItemInfo().lastOrNull()
                            val targetPath = target?.key?.toString()?.removePrefix("favorite:")
                            val targetIndex = targetPath?.let { favorite -> latestPaths.indexOf(favorite) }
                            if (targetIndex != null && targetIndex >= 0 && latestPaths.getOrNull(targetIndex) != path) {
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
