package com.github.gavr123456789.katana.models

data class NavigationGraphLayoutNode(
    val treeId: Long,
    val nodeKey: String,
    val path: String,
    val parentKey: String?,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val isPreview: Boolean = false,
    val previewColumn: ColumnType? = null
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
    val children: List<NavigationGraphLayoutNodeInput> = emptyList(),
    val isPreview: Boolean = false,
    val previewColumn: ColumnType? = null
)

data class NavigationGraphLayoutTreeInput(
    val treeId: Long,
    val root: NavigationGraphLayoutNodeInput
)

private fun navigationGraphPreviewKey(
    nodeKey: String,
    index: Int,
    column: ColumnType
): String = "preview_${nodeKey}_${index}_${columnStableKey(column)}"

fun navigationGraphLayoutInput(state: FinderState): List<NavigationGraphLayoutTreeInput> =
    state.navigationTrees.map { tree ->
        fun convert(node: NavigationGraphNodeState): NavigationGraphLayoutNodeInput =
            NavigationGraphLayoutNodeInput(
                key = node.key,
                path = node.path,
                parentKey = node.parentKey,
                children = node.childKeys.mapNotNull { childKey ->
                    tree.graph.node(childKey)?.let(::convert)
                } + node.tailColumns.mapIndexed { index, column ->
                    NavigationGraphLayoutNodeInput(
                        key = navigationGraphPreviewKey(node.key, index, column),
                        path = column.path,
                        parentKey = node.key,
                        isPreview = true,
                        previewColumn = column
                    )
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
    margin: Float = 24f,
    previewCardWidth: Float = cardWidth,
    previewCardHeight: Float = cardHeight
): NavigationGraphLayout {
    if (forest.isEmpty() ||
        cardWidth <= 0f ||
        cardHeight <= 0f ||
        previewCardWidth <= 0f ||
        previewCardHeight <= 0f
    ) {
        return NavigationGraphLayout(emptyList(), emptyList(), margin * 2f, margin * 2f)
    }

    data class Prepared(
        val treeId: Long,
        val node: NavigationGraphLayoutNodeInput,
        val children: List<Prepared>,
        val rangeHeight: Float,
        val width: Float,
        val height: Float
    )

    fun prepare(treeId: Long, node: NavigationGraphLayoutNodeInput): Prepared {
        val children = node.children.map { prepare(treeId, it) }
        val childrenHeight = children.fold(0f) { total, child -> total + child.rangeHeight } +
            verticalGap * (children.size - 1).coerceAtLeast(0)
        val nodeWidth = if (node.isPreview) previewCardWidth else cardWidth
        val nodeHeight = if (node.isPreview) previewCardHeight else cardHeight
        val rangeHeight = maxOf(nodeHeight, childrenHeight)
        return Prepared(treeId, node, children, rangeHeight, nodeWidth, nodeHeight)
    }

    val preparedForest = forest.map { tree -> prepare(tree.treeId, tree.root) }
    val widestCard = maxOf(cardWidth, previewCardWidth)
    val nodes = mutableListOf<NavigationGraphLayoutNode>()
    val edges = mutableListOf<NavigationGraphLayoutEdge>()
    var rootY = margin

    fun place(node: Prepared, depth: Int, top: Float) {
        val x = margin + depth * (widestCard + horizontalGap)
        val y = top
        nodes += NavigationGraphLayoutNode(
            treeId = node.treeId,
            nodeKey = node.node.key,
            path = node.node.path,
            parentKey = node.node.parentKey,
            x = x,
            y = y,
            width = node.width,
            height = node.height,
            isPreview = node.node.isPreview,
            previewColumn = node.node.previewColumn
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
