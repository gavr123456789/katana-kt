package com.github.gavr123456789.katana.models

data class NavigationGraphNodeState(
    val key: String,
    val path: String,
    val columnData: ColumnData,
    val parentKey: String?,
    val childKeys: List<String>,
    val selectedIndex: Int = -1,
    val tailColumns: List<ColumnType> = emptyList()
)

data class NavigationGraphState(
    val nodes: List<NavigationGraphNodeState>,
    val activeKey: String?
) {
    fun node(key: String?): NavigationGraphNodeState? =
        key?.let { target -> nodes.firstOrNull { it.key == target } }

    fun children(key: String): List<NavigationGraphNodeState> =
        node(key)?.childKeys?.mapNotNull(::node).orEmpty()
}

fun navigationGraphKey(path: String): String = "dir_$path"

fun navigationGraphFromColumns(
    columns: List<ColumnType>,
    selectedIndices: List<Int>
): NavigationGraphState {
    val nodes = mutableListOf<NavigationGraphNodeState>()
    var parentKey: String? = null
    var lastDirectoryKey: String? = null
    var lastDirectoryIndex = -1
    columns.forEachIndexed { index, column ->
        if (column is ColumnType.Directory) {
            val key = navigationGraphKey(column.path)
            val existing = nodes.firstOrNull { it.key == key }
            if (existing == null) {
                nodes += NavigationGraphNodeState(
                    key = key,
                    path = column.path,
                    columnData = column.data,
                    parentKey = parentKey,
                    childKeys = emptyList(),
                    selectedIndex = selectedIndices.getOrElse(index) { -1 }
                )
                parentKey?.let { parent ->
                    val parentIndex = nodes.indexOfFirst { it.key == parent }
                    if (parentIndex >= 0) {
                        nodes[parentIndex] = nodes[parentIndex].copy(
                            childKeys = nodes[parentIndex].childKeys + key
                        )
                    }
                }
            } else {
                val existingIndex = nodes.indexOf(existing)
                nodes[existingIndex] = existing.copy(
                    columnData = column.data,
                    parentKey = parentKey ?: existing.parentKey,
                    selectedIndex = selectedIndices.getOrElse(index) { existing.selectedIndex }
                )
            }
            parentKey = key
            lastDirectoryKey = key
            lastDirectoryIndex = index
        }
    }
    if (lastDirectoryKey != null && lastDirectoryIndex >= 0) {
        val tail = columns.drop(lastDirectoryIndex + 1)
        val nodeIndex = nodes.indexOfFirst { it.key == lastDirectoryKey }
        if (nodeIndex >= 0) {
            nodes[nodeIndex] = nodes[nodeIndex].copy(tailColumns = tail)
        }
    }
    return NavigationGraphState(nodes, lastDirectoryKey)
}

fun mergeNavigationGraphState(
    graph: NavigationGraphState,
    columns: List<ColumnType>,
    selectedIndices: List<Int>
): NavigationGraphState {
    val linear = navigationGraphFromColumns(columns, selectedIndices)
    if (linear.nodes.isEmpty()) return NavigationGraphState(emptyList(), null)
    val merged = mutableListOf<NavigationGraphNodeState>()
    val seen = mutableSetOf<String>()

    fun addNode(node: NavigationGraphNodeState) {
        if (node.key in seen) return
        seen += node.key
        merged += node
    }

    linear.nodes.forEach { node ->
        val old = graph.node(node.key)
        addNode(
            old?.copy(
                columnData = node.columnData,
                parentKey = node.parentKey ?: old.parentKey,
                selectedIndex = node.selectedIndex
            ) ?: node
        )
    }
    graph.nodes.forEach(::addNode)

    val byKey = merged.associateBy { it.key }
    merged.forEachIndexed { index, node ->
        val childKeys = node.childKeys.filter { it in byKey && it != node.key }
        val linearChildKeys = linear.node(node.key)?.childKeys.orEmpty()
        val orderedChildren = (childKeys + linearChildKeys).distinct()
        val tail = if (node.key == linear.activeKey) {
            linear.node(node.key)?.tailColumns.orEmpty()
        } else {
            node.tailColumns
        }
        merged[index] = node.copy(
            childKeys = orderedChildren.filter { it in byKey },
            tailColumns = tail.orEmpty()
        )
    }

    val activeKey = linear.activeKey ?: graph.activeKey?.takeIf { it in byKey } ?: merged.first().key
    return NavigationGraphState(merged, activeKey)
}

fun navigationGraphAncestry(graph: NavigationGraphState, key: String?): List<NavigationGraphNodeState> {
    val target = graph.node(key) ?: return emptyList()
    val chain = ArrayDeque<NavigationGraphNodeState>()
    var current: NavigationGraphNodeState? = target
    while (current != null) {
        chain.addFirst(current)
        current = current.parentKey?.let(graph::node)
    }
    return chain.toList()
}

fun projectNavigationTreeColumns(
    treeIndex: Int,
    graph: NavigationGraphState,
    activeKey: String?
): Pair<List<ColumnType>, List<Int>> {
    val chain = navigationGraphAncestry(graph, activeKey).ifEmpty {
        listOfNotNull(graph.nodes.firstOrNull { it.parentKey == null })
    }
    if (chain.isEmpty()) return emptyList<ColumnType>() to emptyList<Int>()

    val columns = mutableListOf<ColumnType>()
    val selectedIndices = mutableListOf<Int>()
    chain.forEachIndexed { index, node ->
        columns += ColumnType.Directory(
            data = node.columnData,
            isPinned = treeIndex > 0 && index == 0
        )
        selectedIndices += node.selectedIndex
    }
    columns += chain.last().tailColumns
    repeat(chain.last().tailColumns.size) { selectedIndices += -1 }
    return columns to selectedIndices
}

fun navigationGraphDescendantKeys(graph: NavigationGraphState, key: String): Set<String> {
    val result = mutableSetOf<String>()
    val pending = ArrayDeque(listOf(key))
    while (pending.isNotEmpty()) {
        val current = pending.removeFirst()
        if (!result.add(current)) continue
        graph.node(current)?.childKeys?.forEach(pending::addLast)
    }
    return result
}

fun removeNavigationGraphSubtree(
    graph: NavigationGraphState,
    key: String
): NavigationGraphState {
    val removed = navigationGraphDescendantKeys(graph, key)
    val nodes = graph.nodes
        .filterNot { it.key in removed }
        .map { node ->
            if (node.key == graph.node(key)?.parentKey) {
                node.copy(childKeys = node.childKeys.filterNot { it in removed })
            } else {
                node
            }
        }
    val activeKey = graph.activeKey
        val parentKey = graph.node(key)?.parentKey
    val nextActive = when {
        graph.activeKey !in removed -> graph.activeKey
        parentKey in nodes.map { it.key } -> parentKey
        else -> nodes.firstOrNull()?.key
    }
    return NavigationGraphState(nodes, nextActive)
}
