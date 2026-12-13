package com.github.gavr123456789.katana.models

data class NavigationGraphLayoutNode(
    val treeId: Long,
    val nodeKey: String,
    val path: String,
    val parentKey: String?,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = x + width
    val centerY: Float get() = y + height / 2f
}

data class NavigationGraphLayoutEdge(
    val treeId: Long,
    val parentKey: String,
    val childKey: String
)

data class NavigationGraphLayout(
    val nodes: List<NavigationGraphLayoutNode>,
    val edges: List<NavigationGraphLayoutEdge>,
    val contentWidth: Float,
    val contentHeight: Float
)

private data class LayoutNode(
    val treeId: Long,
    val nodeKey: String,
    val path: String,
    val parentKey: String?,
    val children: List<NavigationGraphLayoutNodeInput>
)

data class NavigationGraphLayoutNodeInput(
    val key: String,
    val path: String,
    val parentKey: String?,
    val children: List<NavigationGraphLayoutNodeInput> = emptyList()
)

data class NavigationGraphLayoutTreeInput(
    val treeId: Long,
    val root: NavigationGraphLayoutNodeInput
)

fun navigationGraphLayoutInput(state: FinderState): List<NavigationGraphLayoutTreeInput> =
    state.navigationTrees.map { tree ->
        fun convert(node: NavigationGraphNodeState): NavigationGraphLayoutNodeInput =
            NavigationGraphLayoutNodeInput(
                key = node.key,
                path = node.path,
                parentKey = node.parentKey,
                children = node.childKeys.mapNotNull { childKey ->
                    tree.graph.node(childKey)?.let(::convert)
                }
            )
        tree.graph.nodes
            .firstOrNull { it.parentKey == null }
            ?.let { root -> NavigationGraphLayoutTreeInput(tree.id, convert(root)) }
    }.filterNotNull()

fun calculateNavigationGraphLayout(
    forest: List<NavigationGraphLayoutTreeInput>,
    cardWidth: Float,
    cardHeight: Float,
    horizontalGap: Float,
    verticalGap: Float,
    rootGap: Float,
    margin: Float = 24f
): NavigationGraphLayout {
    if (forest.isEmpty() || cardWidth <= 0f || cardHeight <= 0f) {
        return NavigationGraphLayout(emptyList(), emptyList(), margin * 2f, margin * 2f)
    }

    data class Prepared(
        val treeId: Long,
        val node: NavigationGraphLayoutNodeInput,
        val children: List<Prepared>,
        val rangeHeight: Float
    )

    fun prepare(treeId: Long, node: NavigationGraphLayoutNodeInput): Prepared {
        val children = node.children.map { prepare(treeId, it) }
        val childrenHeight = children.fold(0f) { total, child -> total + child.rangeHeight } +
            verticalGap * (children.size - 1).coerceAtLeast(0)
        val rangeHeight = maxOf(cardHeight, childrenHeight)
        return Prepared(treeId, node, children, rangeHeight)
    }

    val preparedForest = forest.map { tree -> prepare(tree.treeId, tree.root) }
    val nodes = mutableListOf<NavigationGraphLayoutNode>()
    val edges = mutableListOf<NavigationGraphLayoutEdge>()
    var rootY = margin

    fun place(node: Prepared, depth: Int, top: Float) {
        val x = margin + depth * (cardWidth + horizontalGap)
        val y = top
        nodes += NavigationGraphLayoutNode(
            treeId = node.treeId,
            nodeKey = node.node.key,
            path = node.node.path,
            parentKey = node.node.parentKey,
            x = x,
            y = y,
            width = cardWidth,
            height = cardHeight
        )
        var childTop = top
        node.children.forEach { child ->
            edges += NavigationGraphLayoutEdge(node.treeId, node.node.key, child.node.key)
            place(child, depth + 1, childTop)
            childTop += child.rangeHeight + verticalGap
        }
    }

    preparedForest.forEach { root ->
        place(root, 0, rootY)
        rootY += root.rangeHeight + rootGap
    }

    val width = nodes.maxOf { it.right } + margin
    val height = nodes.maxOf { it.y + it.height } + margin
    return NavigationGraphLayout(nodes, edges, width, height)
}
