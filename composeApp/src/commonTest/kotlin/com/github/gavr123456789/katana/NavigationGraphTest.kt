package com.github.gavr123456789.katana

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationGraphLayoutNodeInput
import com.github.gavr123456789.katana.models.NavigationGraphLayoutTreeInput
import com.github.gavr123456789.katana.data.FinderNavigationMode
import com.github.gavr123456789.katana.data.SavedNavigationGraph
import com.github.gavr123456789.katana.data.SessionState
import com.github.gavr123456789.katana.models.activateNavigationGraphNode
import com.github.gavr123456789.katana.models.calculateNavigationGraphLayout
import com.github.gavr123456789.katana.models.closeColumnAndFollowingDependents
import com.github.gavr123456789.katana.models.closeNavigationGraphNode
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.navigationGraphKey
import com.github.gavr123456789.katana.models.navigationGraphLayoutInput
import com.github.gavr123456789.katana.models.openNavigationGraphChild
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class NavigationGraphTest {
    @Test
    fun branchLayoutPlacesEachSubtreeInItsOwnVerticalBand() {
        val b1 = node("b1")
        val b2 = node("b2")
        val b = node("b", listOf(b1, b2))
        val c = node("c")
        val a = node("a", listOf(b, c))

        val layout = calculateNavigationGraphLayout(
            forest = listOf(NavigationGraphLayoutTreeInput(1L, a)),
            cardWidth = 100f,
            cardHeight = 50f,
            horizontalGap = 10f,
            verticalGap = 10f,
            rootGap = 30f,
            margin = 20f
        )

        val byKey = layout.nodes.associateBy { it.path }
        assertEquals(20f, byKey.getValue("a").y)
        assertEquals(20f, byKey.getValue("b").y)
        assertEquals(20f, byKey.getValue("b1").y)
        assertEquals(80f, byKey.getValue("b2").y)
        assertEquals(140f, byKey.getValue("c").y)
        assertTrue(byKey.getValue("a").x < byKey.getValue("b").x)
        assertTrue(byKey.getValue("b").x < byKey.getValue("b1").x)
        assertEquals(210f, layout.contentHeight)
    }


    @Test
    fun rootBlocksKeepTheirWorkspaceOrderWithoutOverlaps() {
        val first = node("first")
        val second = node("second")
        val layout = calculateNavigationGraphLayout(
            forest = listOf(
                NavigationGraphLayoutTreeInput(11L, first),
                NavigationGraphLayoutTreeInput(29L, second)
            ),
            cardWidth = 100f,
            cardHeight = 50f,
            horizontalGap = 10f,
            verticalGap = 10f,
            rootGap = 30f,
            margin = 20f
        )

        assertEquals(20f, layout.nodes.first { it.path == "first" }.y)
        assertEquals(100f, layout.nodes.first { it.path == "second" }.y)
        layout.nodes.forEach { left ->
            layout.nodes.forEach { right ->
                if (left !== right) {
                    val overlapsHorizontally = left.x < right.x + right.width && right.x < left.x + left.width
                    val overlapsVertically = left.y < right.y + right.height && right.y < left.y + left.height
                    assertEquals(false, overlapsHorizontally && overlapsVertically)
                }
            }
        }
    }

    @Test
    fun siblingBranchesStayIndependentAndCloseRemovesOnlyTheirSubtree() {
        val initial = FinderState(
            columns = listOf(directory("/a", listOf(item("b"), item("c")))),
            selectedIndices = listOf(-1)
        )

        val withB = openGraphChild(initial, "b")!!
        val withC = openGraphChild(withB, "c")!!
        val tree = withC.navigationTrees.single()
        assertEquals(
            listOf("/a/b", "/a/c"),
            tree.graph.node(navigationGraphKey("/a"))?.childKeys?.map { key ->
                tree.graph.node(key)?.path
            }
        )

        val withB1 = openGraphChild(withC, "b1", parent = "/a/b")!!
        val withB2 = openGraphChild(withB1, "b2", parent = "/a/b")!!
        val reopenedC = openGraphChild(withB2, "c")!!
        val reopenedTree = reopenedC.navigationTrees.single()
        assertEquals(1, reopenedTree.graph.nodes.count { it.path == "/a/c" })
        assertEquals(navigationGraphKey("/a/c"), reopenedTree.graph.activeKey)

        val closedB = closeNavigationGraphNode(
            state = withB2,
            treeId = withB2.navigationTrees.single().id,
            nodeKey = navigationGraphKey("/a/b")
        )!!
        val closedTree = closedB.navigationTrees.single()
        assertEquals(setOf("/a", "/a/c"), closedTree.graph.nodes.map { it.path }.toSet())
        assertEquals("/a", closedTree.columns.last().path)

        val activatedC = activateNavigationGraphNode(
            state = closedB,
            treeId = closedTree.id,
            nodeKey = navigationGraphKey("/a/c")
        )!!
        assertEquals(listOf("/a", "/a/c"), activatedC.columns.map { it.path })

        val activatedRoot = activateNavigationGraphNode(
            state = closedB,
            treeId = closedTree.id,
            nodeKey = navigationGraphKey("/a")
        )!!
        assertEquals(listOf("/a"), activatedRoot.columns.map { it.path })
        assertEquals("/a/c", activatedRoot.navigationTrees.single().graph.node(navigationGraphKey("/a/c"))?.path)
    }


    @Test
    fun savedGraphsRoundTripAndOldSessionsUseColumnMode() {
        val initial = FinderState(
            columns = listOf(directory("/a", listOf(item("b"), item("c")))),
            selectedIndices = listOf(-1)
        )
        val withB = openGraphChild(initial, "b")!!
        val withC = openGraphChild(withB, "c")!!
        val saved = savedNavigationGraphsFromFinderState(withC)

        assertEquals(1, saved.size)
        assertEquals(setOf("/a", "/a/b", "/a/c"), saved.single().nodes.map { it.path }.toSet())
        assertEquals("/a/c", saved.single().activePath)

        val json = Json { ignoreUnknownKeys = true }
        val newSession = SessionState(
            id = "session",
            currentPath = "/a",
            lastActive = 1L,
            navigationMode = FinderNavigationMode.GRAPH,
            navigationGraphs = saved
        )
        val restoredSession = json.decodeFromString<SessionState>(json.encodeToString(newSession))
        assertEquals(FinderNavigationMode.GRAPH, restoredSession.navigationMode)
        assertEquals(saved, restoredSession.navigationGraphs)

        val oldJson = """
            {"id":"old","currentPath":"/a","lastActive":1}
        """.trimIndent()
        val oldSession = json.decodeFromString<SessionState>(oldJson)
        assertEquals(FinderNavigationMode.COLUMNS, oldSession.navigationMode)
        assertEquals(emptyList<SavedNavigationGraph>(), oldSession.navigationGraphs)
    }


    @Test
    fun graphAnchorStaysInContentCoordinates() {
        val camera = GraphCameraState(offset = Offset(40f, 20f), zoom = 2f)
        val anchor = navigationGraphAnchorToContent(
            anchor = Offset(250f, 130f),
            canvasOrigin = Offset(50f, 30f),
            camera = camera
        )

        assertEquals(Offset(80f, 40f), anchor)
    }

    @Test
    fun graphWheelScrollUsesWheelScale() {
        val delta = navigationGraphCameraScrollDelta(
            eventType = PointerEventType.Scroll,
            scrollDelta = Offset(0f, 1f),
            panDelta = Offset.Zero,
            wheelScrollScalePx = 20f
        )

        assertEquals(Offset(0f, -20f), delta)
    }

    @Test
    fun graphPanScrollKeepsPixelDistance() {
        val delta = navigationGraphCameraScrollDelta(
            eventType = PointerEventType.PanMove,
            scrollDelta = Offset.Zero,
            panDelta = Offset(12f, -8f),
            wheelScrollScalePx = 20f
        )

        assertEquals(Offset(12f, -8f), delta)
    }

    @Test
    fun graphEdgeControlsUseHorizontalCubicCurve() {
        val start = Offset(20f, 100f)
        val end = Offset(120f, 240f)
        val controls = navigationGraphEdgeControls(start, end, 18f)

        assertEquals(Offset(70f, 100f), controls.first)
        assertEquals(Offset(70f, 240f), controls.second)
    }

    @Test
    fun previewTailBecomesOwnGraphNode() {
        val preview = ColumnType.ImagePreview("/a/file.png", "file.png")
        val initial = FinderState(
            columns = listOf(directory("/a", listOf()), preview),
            selectedIndices = listOf(-1, -1)
        )

        val root = navigationGraphLayoutInput(initial).single().root
        val previewChild = root.children.single()
        assertEquals(root.key, previewChild.parentKey)
        assertTrue(previewChild.isPreview)
        assertEquals(preview, previewChild.previewColumn)

        val layout = calculateNavigationGraphLayout(
            forest = listOf(NavigationGraphLayoutTreeInput(initial.navigationTrees.single().id, root)),
            cardWidth = 210f,
            cardHeight = 420f,
            horizontalGap = 24f,
            verticalGap = 20f,
            rootGap = 48f,
            margin = 24f,
            previewCardWidth = 360f,
            previewCardHeight = 420f
        )
        val rootNode = layout.nodes.first { !it.isPreview }
        val previewNode = layout.nodes.single { it.isPreview }
        assertEquals(360f, previewNode.width)
        assertTrue(rootNode.right <= previewNode.x)
        assertEquals(1, layout.edges.count { it.parentKey == root.key })
    }

    @Test
    fun closingActivePreviewClearsOnlyItsGraphTail() {
        val preview = ColumnType.TextEditor("/a/file.txt", "file.txt")
        val initial = FinderState(
            columns = listOf(directory("/a", listOf()), preview),
            selectedIndices = listOf(-1, -1)
        )
        val rootKey = navigationGraphKey("/a")
        assertEquals(listOf(preview), initial.navigationTrees.single().graph.node(rootKey)?.tailColumns)

        val closed = closeColumnAndFollowingDependents(initial, navigationColumnIdentityForColumn(initial, 1)!!)!!
        assertEquals(emptyList(), closed.state.navigationTrees.single().graph.node(rootKey)?.tailColumns)
    }

    private fun openGraphChild(
        state: FinderState,
        childName: String,
        parent: String = "/a"
    ): FinderState? {
        val tree = state.navigationTrees.single()
        val parentNode = tree.graph.node(navigationGraphKey(parent)) ?: return null
        return openNavigationGraphChild(
            state = state,
            treeId = tree.id,
            sourceNodeKey = parentNode.key,
            itemPath = "$parent/$childName",
            fromKeyboard = false,
            loadDirectory = { path ->
                ColumnData(path, listOf(item("b1", "$path/b1"), item("b2", "$path/b2")))
            }
        )?.state
    }

    private fun node(
        path: String,
        children: List<NavigationGraphLayoutNodeInput> = emptyList()
    ) = NavigationGraphLayoutNodeInput(path, path, null, children)

    private fun directory(path: String, items: List<FileSystemItem>) =
        ColumnType.Directory(ColumnData(path, items))

    private fun item(name: String, path: String = "/a/$name"): FileSystemItem = object : FileSystemItem {
        override val name = name
        override val path = path
        override val isDirectory = true
        override val size = 0L
        override val lastModified = 0L
    }
}
