package com.github.gavr123456789.katana.models

data class OpenNavigationGraphChildTransition(
    val state: FinderState,
    val openedColumnIdentity: NavigationColumnIdentity?,
    val childNodeKey: String?,
    val isDirectory: Boolean
)

fun navigationTreeForGraphKey(
    state: FinderState,
    treeId: Long,
    nodeKey: String
): Pair<Int, NavigationGraphNodeState>? {
    val treeIndex = state.navigationTrees.indexOfFirst { it.id == treeId }
    if (treeIndex < 0) return null
    val node = state.navigationTrees[treeIndex].graph.node(nodeKey) ?: return null
    return treeIndex to node
}

fun projectNavigationTreeToNode(
    state: FinderState,
    treeId: Long,
    nodeKey: String
): FinderState? {
    val (treeIndex, node) = navigationTreeForGraphKey(state, treeId, nodeKey) ?: return null
    val tree = state.navigationTrees[treeIndex]
    val projected = projectNavigationTreeColumns(treeIndex, tree.graph, node.key)
    val nextTree = tree.copy(
        columns = projected.first,
        selectedIndices = projected.second,
        graph = tree.graph.copy(activeKey = node.key)
    )
    val nextTrees = state.navigationTrees.toMutableList().apply { set(treeIndex, nextTree) }
    return state.copyWithNavigationTrees(nextTrees)
}

fun openNavigationGraphChild(
    state: FinderState,
    treeId: Long,
    sourceNodeKey: String,
    itemPath: String,
    fromKeyboard: Boolean,
    loadDirectory: (String) -> ColumnData
): OpenNavigationGraphChildTransition? {
    val sourceState = projectNavigationTreeToNode(state, treeId, sourceNodeKey) ?: return null
    val sourceTree = sourceState.navigationTrees.firstOrNull { it.id == treeId } ?: return null
    val sourceNode = sourceTree.graph.node(sourceNodeKey) ?: return null
    val sourceIdentity = NavigationColumnIdentity(
        treeId = treeId,
        columnKey = columnStableKey(ColumnType.Directory(sourceNode.columnData))
    )
    val transition = openNavigationItemTransition(
        state = sourceState,
        sourceIdentity = sourceIdentity,
        itemPath = itemPath,
        fromKeyboard = fromKeyboard,
        loadDirectory = loadDirectory
    ) ?: return null

    val item = transition.item
    val childKey = item.isDirectory.takeIf { it }?.let { navigationGraphKey(item.path) }
    val nextTrees = transition.state.navigationTrees.map { tree ->
        if (tree.id != treeId) tree else tree.copy(
            graph = tree.graph.copy(activeKey = childKey ?: sourceNodeKey)
        )
    }
    val nextState = transition.state.copyWithNavigationTrees(nextTrees)
    val openedIdentity = transition.openedColumnIdentity
        ?: childKey?.let { key ->
            val openedTree = nextState.navigationTrees.firstOrNull { it.id == treeId }
            openedTree?.graph?.node(key)?.let { node ->
                NavigationColumnIdentity(
                    treeId = treeId,
                    columnKey = columnStableKey(ColumnType.Directory(node.columnData))
                )
            }
        }
    return OpenNavigationGraphChildTransition(
        state = nextState,
        openedColumnIdentity = openedIdentity,
        childNodeKey = childKey,
        isDirectory = item.isDirectory
    )
}

fun activateNavigationGraphNode(
    state: FinderState,
    treeId: Long,
    nodeKey: String
): FinderState? = projectNavigationTreeToNode(state, treeId, nodeKey)

fun closeNavigationGraphNode(
    state: FinderState,
    treeId: Long,
    nodeKey: String
): FinderState? {
    val treeIndex = state.navigationTrees.indexOfFirst { it.id == treeId }
    if (treeIndex < 0) return null
    val tree = state.navigationTrees[treeIndex]
    val node = tree.graph.node(nodeKey) ?: return null
    val isRoot = node.parentKey == null
    if (isRoot && state.navigationTrees.size <= 1) return null

    if (isRoot) {
        return state.copyWithNavigationTrees(state.navigationTrees.filterIndexed { index, _ -> index != treeIndex })
    }

    val nextGraph = removeNavigationGraphSubtree(tree.graph, nodeKey)
    val projected = projectNavigationTreeColumns(treeIndex, nextGraph, nextGraph.activeKey)
    val nextTree = tree.copy(
        columns = projected.first,
        selectedIndices = projected.second,
        graph = nextGraph
    )
    val nextTrees = state.navigationTrees.toMutableList().apply { set(treeIndex, nextTree) }
    return state.copyWithNavigationTrees(nextTrees)
}

fun openNavigationGraphTerminal(
    state: FinderState,
    treeId: Long,
    nodeKey: String
): OpenTerminalNavigationTransition? {
    val projected = projectNavigationTreeToNode(state, treeId, nodeKey) ?: return null
    val tree = projected.navigationTrees.firstOrNull { it.id == treeId } ?: return null
    val node = tree.graph.node(nodeKey) ?: return null
    val identity = NavigationColumnIdentity(
        treeId = treeId,
        columnKey = columnStableKey(ColumnType.Directory(node.columnData))
    )
    return openTerminalNavigationTransition(projected, identity)
}

fun sortNavigationGraphNode(
    state: FinderState,
    treeId: Long,
    nodeKey: String,
    sortType: SortType,
    pinnedItems: Map<String, List<String>>,
    loadDirectory: (String) -> ColumnData
): SortDirectoryNavigationTransition? {
    val projected = projectNavigationTreeToNode(state, treeId, nodeKey) ?: return null
    val tree = projected.navigationTrees.firstOrNull { it.id == treeId } ?: return null
    val node = tree.graph.node(nodeKey) ?: return null
    val identity = NavigationColumnIdentity(
        treeId = treeId,
        columnKey = columnStableKey(ColumnType.Directory(node.columnData))
    )
    return sortDirectoryNavigationTransition(
        state = projected,
        identity = identity,
        sortType = sortType,
        pinnedItems = pinnedItems,
        loadDirectory = loadDirectory
    )
}
