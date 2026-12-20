package com.github.gavr123456789.katana

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.*
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.ui.components.DirectoryColumn
import com.github.gavr123456789.katana.ui.components.DirectoryColumnActions
import com.github.gavr123456789.katana.ui.components.DirectoryColumnState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class GraphCameraState(
    val offset: Offset = Offset.Zero,
    val zoom: Float = 1f
)


private fun rgbToHsv(color: Color): FloatArray {
    val red = color.red.coerceIn(0f, 1f)
    val green = color.green.coerceIn(0f, 1f)
    val blue = color.blue.coerceIn(0f, 1f)
    val maxValue = maxOf(red, green, blue)
    val minValue = minOf(red, green, blue)
    val delta = maxValue - minValue
    val hue = when {
        delta == 0f -> 0f
        maxValue == red -> 60f * (((green - blue) / delta) % 6f)
        maxValue == green -> 60f * (((blue - red) / delta) + 2f)
        else -> 60f * (((red - green) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (maxValue == 0f) 0f else delta / maxValue
    return floatArrayOf(hue, saturation, maxValue)
}

private fun hsvToColor(hue: Float, saturation: Float, value: Float): Color {
    val chroma = value * saturation
    val hp = ((hue % 360f) + 360f) % 360f / 60f
    val x = chroma * (1f - kotlin.math.abs(hp % 2f - 1f))
    val rgb = when (hp.toInt()) {
        0 -> Triple(chroma, x, 0f)
        1 -> Triple(x, chroma, 0f)
        2 -> Triple(0f, chroma, x)
        3 -> Triple(0f, x, chroma)
        4 -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    val minimum = value - chroma
    return Color(
        red = rgb.first + minimum,
        green = rgb.second + minimum,
        blue = rgb.third + minimum,
        alpha = 1f
    )
}

private fun navigationGraphEdgeColors(primary: Color): List<Color> {
    val hsv = rgbToHsv(primary)
    val hueOffsets = listOf(
        0f,
        18f,
        -18f,
        36f,
        -36f,
        60f,
        -60f,
        90f,
        -90f,
        120f
    )
    return hueOffsets.mapIndexed { index, offset ->
        if (index == 0) {
            primary
        } else {
            val saturation = (hsv[1].coerceIn(0.52f, 0.76f) + index * 0.012f).coerceAtMost(0.82f)
            val value = (hsv[2].coerceIn(0.62f, 0.80f) - index * 0.008f).coerceAtLeast(0.54f)
            hsvToColor(hsv[0] + offset, saturation, value)
        }
    }
}

private const val MIN_GRAPH_ZOOM = 0.5f
private const val MAX_GRAPH_ZOOM = 1.8f

internal fun navigationGraphEdgeControls(
    start: Offset,
    end: Offset,
    minimumDistance: Float
): Pair<Offset, Offset> {
    val distance = ((end.x - start.x).coerceAtLeast(0f) * 0.5f)
        .coerceAtLeast(minimumDistance)
    return Offset(start.x + distance, start.y) to Offset(end.x - distance, end.y)
}

internal fun navigationGraphCameraScrollDelta(
    eventType: PointerEventType,
    scrollDelta: Offset,
    panDelta: Offset,
    wheelScrollScalePx: Float
): Offset {
    if (eventType == PointerEventType.PanMove) return panDelta
    return Offset(
        x = if (scrollDelta.x == 0f) 0f else -scrollDelta.x * wheelScrollScalePx,
        y = if (scrollDelta.y == 0f) 0f else -scrollDelta.y * wheelScrollScalePx
    )
}

internal fun navigationGraphAnchorToContent(
    anchor: Offset,
    canvasOrigin: Offset,
    camera: GraphCameraState
): Offset = Offset(
    (anchor.x - canvasOrigin.x - camera.offset.x) / camera.zoom,
    (anchor.y - canvasOrigin.y - camera.offset.y) / camera.zoom
)

@Composable
fun GraphFinderView(
    state: FinderState,
    dimensions: UiDimensions,
    viewportWidth: Dp,
    fileSystemProvider: FileSystemProvider,
    cachedRecursiveDirectorySizes: Map<String, Long>,
    onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit,
    selectedFiles: Set<String>,
    fileShortcutsEnabled: Boolean,
    onFileShortcut: (FileKeyboardCommand) -> Unit,
    onTreeShortcut: (Int) -> Boolean,
    sortBarNode: Pair<Long, String>?,
    targetNode: Pair<Long, String>?,
    requestedFocusNode: Pair<Long, String>?,
    requestedFocusFirstItem: Boolean,
    focusedTreeId: Long?,
    collapsedGroupTitles: Map<String, Set<String>>,
    directoryPinnedItems: Map<String, List<String>> = emptyMap(),
    camera: MutableState<GraphCameraState>,
    onCameraChange: (GraphCameraState) -> Unit,
    onOpenChild: (Long, String, FileSystemItem, Boolean) -> Unit,
    onActivateNode: (Long, String) -> Unit,
    onCloseNode: (Long, String) -> Unit,
    onOpenTerminal: (Long, String) -> Unit,
    onOpenNativeTerminal: (String) -> Unit,
    onToggleSortBar: (Long, String) -> Unit,
    onSortChange: (Long, String, SortType) -> Unit,
    onKeyboardFocusGained: (Long, String, String) -> Unit,
    onKeyboardFocusRequestConsumed: () -> Unit,
    onSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit,
    onRightClick: (FileSystemItem) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onCollapsedGroupTitlesChange: (String, Set<String>) -> Unit,
    tailContent: @Composable (Long, String, ColumnType) -> Unit
) {
    val cardWidth = dimensions.columnWidth
    val cardHeight = if (dimensions.columnWidth.value < 220f) 340.dp else 420.dp
    val previewCardWidth = maxOf(360.dp, dimensions.columnWidth)
    val previewCardHeight = cardHeight
    val horizontalGap = 24.dp
    val verticalGap = 20.dp
    val rootGap = 48.dp
    val density = LocalDensity.current
    val graphWheelScrollScalePx = with(density) { 10.dp.toPx() }
    val pinnedPathsByDirectory = remember(directoryPinnedItems) {
        directoryPinnedItems.mapValues { (_, pins) -> pins.toSet() }
    }
    val layoutInput = remember(state) { navigationGraphLayoutInput(state) }
    val layout = remember(
        layoutInput,
        cardWidth,
        cardHeight,
        previewCardWidth,
        previewCardHeight,
        horizontalGap,
        verticalGap,
        rootGap
    ) {
        with(density) {
            calculateNavigationGraphLayout(
                forest = layoutInput,
                cardWidth = cardWidth.toPx(),
                cardHeight = cardHeight.toPx(),
                horizontalGap = horizontalGap.toPx(),
                verticalGap = verticalGap.toPx(),
                rootGap = rootGap.toPx(),
                margin = 24.dp.toPx(),
                previewCardWidth = previewCardWidth.toPx(),
                previewCardHeight = previewCardHeight.toPx()
            )
        }
    }
    val nodeByTreeAndKey = remember(layout) {
        layout.nodes.associateBy { it.treeId to it.nodeKey }
    }
    val rowAnchors = remember(layoutInput) { mutableStateMapOf<String, Offset>() }
    val hoveredNodes = remember { mutableStateMapOf<String, Boolean>() }
    var canvasOrigin by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(Offset.Zero) }
    val currentCamera = camera.value
    val contentWidthDp = with(density) { layout.contentWidth.toDp() }
    val contentHeightDp = with(density) { layout.contentHeight.toDp() }
    val edgeColors = navigationGraphEdgeColors(MaterialTheme.colorScheme.primary)
    val cardShape: Shape = MaterialTheme.shapes.medium

    fun anchorToContent(offset: Offset?): Offset? =
        offset?.let { navigationGraphAnchorToContent(it, canvasOrigin, currentCamera) }

    LaunchedEffect(requestedFocusNode, layout) {
        val target = requestedFocusNode ?: return@LaunchedEffect
        val node = nodeByTreeAndKey[target] ?: return@LaunchedEffect
        val left = node.x * currentCamera.zoom + currentCamera.offset.x
        val top = node.y * currentCamera.zoom + currentCamera.offset.y
        val right = left + node.width * currentCamera.zoom
        val bottom = top + node.height * currentCamera.zoom
        var nextOffset = currentCamera.offset
        if (left < 0f) nextOffset = Offset(nextOffset.x - left, nextOffset.y)
        if (top < 0f) nextOffset = Offset(nextOffset.x, nextOffset.y - top)
        if (canvasSize.x > 0f && right > canvasSize.x) {
            nextOffset = Offset(nextOffset.x + canvasSize.x - right, nextOffset.y)
        }
        if (canvasSize.y > 0f && bottom > canvasSize.y) {
            nextOffset = Offset(nextOffset.x, nextOffset.y + canvasSize.y - bottom)
        }
        if (nextOffset != currentCamera.offset) onCameraChange(currentCamera.copy(offset = nextOffset))
    }

    Row(modifier = Modifier.fillMaxHeight().width(viewportWidth)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .onGloballyPositioned { coordinates ->
                    canvasOrigin = coordinates.localToRoot(Offset.Zero)
                }
                .onSizeChanged { size ->
                    canvasSize = Offset(size.width.toFloat(), size.height.toFloat())
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        val liveCamera = camera.value
                        val isOverCard = hoveredNodes.values.any { it }
                        if (!isOverCard) {
                            onCameraChange(
                                liveCamera.copy(offset = liveCamera.offset + dragAmount)
                            )
                        }
                        change.consume()
                    }
                }
                .pointerInput(graphWheelScrollScalePx) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.changes.any { it.isConsumed }) continue
                            val scroll = event.changes.fold(Offset.Zero) { total, change ->
                                total + change.scrollDelta
                            }
                            val panDelta = event.changes.fold(Offset.Zero) { total, change ->
                                total + change.panOffset
                            }
                            val cameraScrollDelta = navigationGraphCameraScrollDelta(
                                eventType = event.type,
                                scrollDelta = scroll,
                                panDelta = panDelta,
                                wheelScrollScalePx = graphWheelScrollScalePx
                            )
                            if (abs(cameraScrollDelta.x) < 0.01f &&
                                abs(cameraScrollDelta.y) < 0.01f
                            ) continue
                            val isOverCard = hoveredNodes.values.any { it }
                            if (isOverCard) continue
                            val liveCamera = camera.value
                            if (event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed) {
                                val zoom = (liveCamera.zoom * (1f - scroll.y * 0.0015f))
                                    .coerceIn(MIN_GRAPH_ZOOM, MAX_GRAPH_ZOOM)
                                onCameraChange(liveCamera.copy(zoom = zoom))
                            } else {
                                onCameraChange(
                                    liveCamera.copy(offset = liveCamera.offset + cameraScrollDelta)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = currentCamera.offset.x
                        translationY = currentCamera.offset.y
                        scaleX = currentCamera.zoom
                        scaleY = currentCamera.zoom
                    }
                    .size(contentWidthDp, contentHeightDp)
            ) {
                Canvas(modifier = Modifier.size(contentWidthDp, contentHeightDp)) {
                    layout.edges.forEach { edge ->
                        val parent = nodeByTreeAndKey[edge.treeId to edge.parentKey]
                        val child = nodeByTreeAndKey[edge.treeId to edge.childKey]
                        if (parent == null || child == null) return@forEach
                        val parentTree = state.navigationTrees.firstOrNull { it.id == edge.treeId }
                        val childIndex = parentTree?.graph?.node(edge.parentKey)
                            ?.childKeys
                            ?.indexOf(edge.childKey)
                            ?: 0
                        val lineColor = edgeColors[childIndex.mod(edgeColors.size)]
                        val childPath = child.path
                        val anchor = rowAnchors["${parent.treeId}:${parent.nodeKey}:$childPath"]
                        val start = anchor ?: Offset(parent.right, parent.centerY)
                        val end = Offset(child.x, child.y + 28.dp.toPx())
                        val (startControl, endControl) = navigationGraphEdgeControls(
                            start = start,
                            end = end,
                            minimumDistance = 18.dp.toPx()
                        )
                        val edgePath = Path().apply {
                            moveTo(start.x, start.y)
                            cubicTo(
                                startControl.x,
                                startControl.y,
                                endControl.x,
                                endControl.y,
                                end.x,
                                end.y
                            )
                        }
                        drawPath(
                            path = edgePath,
                            color = lineColor,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                layout.nodes.forEach { layoutNode ->
                    val treeIndex = state.navigationTrees.indexOfFirst { it.id == layoutNode.treeId }
                    if (treeIndex < 0) return@forEach
                    val tree = state.navigationTrees[treeIndex]
                    val previewColumn = layoutNode.previewColumn
                    val directoryNode = tree.graph.node(layoutNode.nodeKey)
                    if (previewColumn == null && directoryNode == null) return@forEach
                    val scopeKey = "${layoutNode.treeId}:${layoutNode.nodeKey}"
                    DisposableEffect(scopeKey) {
                        onDispose { hoveredNodes.remove(scopeKey) }
                    }
                    Box(
                        modifier = Modifier
                            .absoluteOffset(
                                x = with(density) { layoutNode.x.toDp() },
                                y = with(density) { layoutNode.y.toDp() }
                            )
                            .size(
                                width = with(density) { layoutNode.width.toDp() },
                                height = with(density) { layoutNode.height.toDp() }
                            )
                            .pointerInput(scopeKey) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        when (event.type) {
                                            PointerEventType.Enter -> hoveredNodes[scopeKey] = true
                                            PointerEventType.Exit -> hoveredNodes.remove(scopeKey)
                                        }
                                    }
                                }
                            }
                    ) {
                        if (previewColumn != null) {
                            tailContent(
                                layoutNode.treeId,
                                layoutNode.parentKey ?: layoutNode.nodeKey,
                                previewColumn
                            )
                        } else if (directoryNode != null) {
                            DirectoryColumn(
                                state = DirectoryColumnState(
                                    columnData = directoryNode.columnData,
                                    fileSystemProvider = fileSystemProvider,
                                    cachedRecursiveDirectorySizes = cachedRecursiveDirectorySizes,
                                    columnTitle = fileSystemProvider.displayNameWithHomeAlias(directoryNode.path),
                                    selectedIndex = directoryNode.selectedIndex,
                                    selectedFiles = selectedFiles,
                                    isSelectionSuppressed = false,
                                    isSortBarVisible = sortBarNode == layoutNode.treeId to layoutNode.nodeKey,
                                    isTargetSelected = targetNode == layoutNode.treeId to layoutNode.nodeKey,
                                    dimensions = dimensions,
                                    shape = cardShape,
                                    shouldRequestKeyboardFocus = requestedFocusNode == layoutNode.treeId to layoutNode.nodeKey,
                                    requestFirstItemKeyboardFocus = requestedFocusFirstItem,
                                    fileShortcutsEnabled = fileShortcutsEnabled,
                                    treeIndex = treeIndex,
                                    isTreeRoot = directoryNode.parentKey == null,
                                    canCloseTree = directoryNode.parentKey != null || state.navigationTrees.size > 1,
                                    collapsedGroupTitles = collapsedGroupTitles[directoryNode.path].orEmpty(),
                                    pinnedItemPaths = pinnedPathsByDirectory[directoryNode.path].orEmpty(),
                                    graphChildPaths = directoryNode.childKeys.mapNotNull { childKey ->
                                    tree.graph.node(childKey)?.path
                                }.toSet(),
                                    graphChildColors = directoryNode.childKeys.mapIndexedNotNull { index, childKey ->
                                    tree.graph.node(childKey)?.let { child ->
                                        child.path to edgeColors[index.mod(edgeColors.size)]
                                    }
                                }.toMap(),
                                    rowAnchorScopeKey = scopeKey,
                                    isTreeDragEnabled = false
                                ),
                                actions = object : DirectoryColumnActions {
                                    override val onRecursiveDirectorySizesCalculated: (Map<String, Long>) -> Unit = onRecursiveDirectorySizesCalculated
                                    override val onKeyboardFocusRequestConsumed: () -> Unit = onKeyboardFocusRequestConsumed
                                    override val onKeyboardFocusGained: () -> Unit = onKeyboardFocusGained@{
                                    onKeyboardFocusGained(layoutNode.treeId, layoutNode.nodeKey, directoryNode.path)
                                }
                                    override val onKeyboardFocusLeft: () -> Unit = onKeyboardFocusLeft@{}
                                    override val onKeyboardFocusedItemChanged: (FileSystemItem?) -> Unit = onKeyboardFocusedItemChanged@{}
                                    override val onKeyboardNavigateRight: (FileSystemItem) -> Boolean = onKeyboardNavigateRight@{ false }
                                    override val onFileShortcut: (FileKeyboardCommand) -> Unit = onFileShortcut
                                    override val onTreeShortcut: (Int) -> Boolean = onTreeShortcut
                                    override val onItemClick: (Int, FileSystemItem, Boolean) -> Unit = onItemClick@{ _, item, fromKeyboard ->
                                    onOpenChild(layoutNode.treeId, layoutNode.nodeKey, item, fromKeyboard)
                                }
                                    override val onItemSelectionClick: (FileSystemItem, Boolean, Boolean) -> Unit = onSelectionClick
                                    override val onItemRightClick: (FileSystemItem) -> Unit = onRightClick
                                    override val onItemMiddleClick: (FileSystemItem) -> Unit = onItemMiddleClick@{ item ->
                                    if (item.isDirectory) {
                                        onOpenChild(layoutNode.treeId, layoutNode.nodeKey, item, false)
                                    }
                                }
                                    override val onItemDoubleClick: (FileSystemItem) -> Unit = onItemDoubleClick@{}
                                    override val onActivateDirectory: () -> Unit = onActivateDirectory@{ onActivateNode(layoutNode.treeId, layoutNode.nodeKey) }
                                    override val onSelectAllItems: (List<String>) -> Unit = onSelectAll
                                    override val onClearSelection: () -> Unit = onClearSelection
                                    override val onHeaderClick: () -> Unit = onHeaderClick@{ onActivateNode(layoutNode.treeId, layoutNode.nodeKey) }
                                    override val onHeaderRightClick: () -> Unit = onHeaderRightClick@{
                                    onToggleSortBar(layoutNode.treeId, layoutNode.nodeKey)
                                }
                                    override val onTreeColumnCenter: (Int, Float) -> Unit = onTreeColumnCenter@{ _, _ -> }
                                    override val onTreeDragChanged: (Int, Float, Boolean) -> Unit = onTreeDragChanged@{ _, _, _ -> }
                                    override val onCopyColumn: (NavigationTreeDuplicatePlacement) -> Unit = onCopyColumn@{}
                                    override val onOpenTerminal: () -> Unit = onOpenTerminal@{ onOpenTerminal(layoutNode.treeId, layoutNode.nodeKey) }
                                    override val onOpenNativeTerminal: () -> Unit = onOpenNativeTerminal@{ onOpenNativeTerminal(directoryNode.path) }
                                    override val onCloseColumn: () -> Unit = onCloseColumn@{ onCloseNode(layoutNode.treeId, layoutNode.nodeKey) }
                                    override val onSortChange: (SortType) -> Unit = onSortChange@{ sortType ->
                                    onSortChange(layoutNode.treeId, layoutNode.nodeKey, sortType)
                                }
                                    override val onCollapsedGroupTitlesChange: (Set<String>) -> Unit = onCollapsedGroupTitlesChange@{ titles ->
                                    onCollapsedGroupTitlesChange(directoryNode.path, titles)
                                }
                                    override val onScrollHorizontally: (Float) -> Unit = onScrollHorizontally@{}
                                    override val onOpenGraphChild: ((FileSystemItem) -> Unit)? = onOpenGraphChild@{ item ->
                                    onOpenChild(layoutNode.treeId, layoutNode.nodeKey, item, false)
                                }
                                    override val onGraphRowAnchorChange: ((String, String, Offset) -> Unit)? = onGraphRowAnchorChange@{ scope, itemPath, offset ->
                                    if (scope == scopeKey) {
                                        anchorToContent(offset)?.let { anchor ->
                                            rowAnchors["$scope:$itemPath"] = anchor
                                        }
                                    }
                                }
                                    override val onColumnHoverChange: ((Boolean) -> Unit)? = onColumnHoverChange@{ hovered ->
                                    if (hovered) hoveredNodes[scopeKey] = true else hoveredNodes.remove(scopeKey)
                                }
                                }
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 4.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        onCameraChange(
                            currentCamera.copy(
                                zoom = max(MIN_GRAPH_ZOOM, currentCamera.zoom - 0.1f)
                            )
                        )
                    }) {
                        Icon(Icons.Filled.Remove, contentDescription = "Zoom out graph")
                    }
                    IconButton(onClick = {
                        onCameraChange(
                            currentCamera.copy(
                                zoom = min(MAX_GRAPH_ZOOM, currentCamera.zoom + 0.1f)
                            )
                        )
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = "Zoom in graph")
                    }
                }
            }
        }

    }
}
