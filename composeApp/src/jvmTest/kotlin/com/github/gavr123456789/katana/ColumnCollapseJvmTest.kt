package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.toggleColumnCollapseTransition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ColumnCollapseJvmTest {
    private fun root(path: String, isPinned: Boolean = false) =
        ColumnType.Directory(ColumnData(path = path, items = emptyList()), isPinned)

    private fun videoPreview(path: String) = ColumnType.VideoPreview(path = path, fileName = "video")

    @Test
    fun collapseKeepsClickedColumnAndSavesSnapshot() {
        val state = FinderState(
            columns = listOf(root("/a"), root("/a/b"), root("/a/b/c")),
            selectedIndices = listOf(-1, 1, -1)
        )
        val identity = navigationColumnIdentityForColumn(state, 1)

        val transition = toggleColumnCollapseTransition(state, identity, emptyMap())

        assertNotNull(transition)
        assertEquals(listOf("/a/b"), transition.state.navigationTrees.single().columns.map { it.path })
        assertEquals(1, transition.state.selectedIndices.single())
        val saved = transition.snapshots.values.single()
        assertEquals(listOf("/a", "/a/b", "/a/b/c"), saved.columns.map { it.path })
        assertEquals(listOf(-1, 1, -1), saved.selectedIndices)
    }

    @Test
    fun secondClickRestoresHiddenColumns() {
        val state = FinderState(
            columns = listOf(root("/a"), root("/a/b"), root("/a/b/c")),
            selectedIndices = listOf(-1, 1, -1)
        )
        val identity = navigationColumnIdentityForColumn(state, 1)
        val collapsed = toggleColumnCollapseTransition(state, identity, emptyMap())!!

        val restored = toggleColumnCollapseTransition(collapsed.state, identity, collapsed.snapshots)

        assertNotNull(restored)
        assertEquals(listOf("/a", "/a/b", "/a/b/c"), restored.state.columns.map { it.path })
        assertEquals(listOf(-1, 1, -1), restored.state.selectedIndices)
    }

    @Test
    fun collapseAndRestoreWorkForPreviewColumn() {
        val state = FinderState(
            columns = listOf(root("/a"), root("/a/b"), videoPreview("/a/b/film.mp4")),
            selectedIndices = listOf(-1, 1, -1)
        )
        val identity = navigationColumnIdentityForColumn(state, 2)
        val collapsed = toggleColumnCollapseTransition(state, identity, emptyMap())!!

        assertEquals(
            listOf("/a/b/film.mp4"),
            collapsed.state.navigationTrees.single().columns.map { it.path }
        )
        val restored = toggleColumnCollapseTransition(collapsed.state, identity, collapsed.snapshots)
        assertNotNull(restored)
        assertEquals(listOf("/a", "/a/b", "/a/b/film.mp4"), restored.state.columns.map { it.path })
    }

    @Test
    fun restoreIgnoresColumnReplacedByNavigation() {
        val state = FinderState(
            columns = listOf(root("/a"), root("/a/b"), root("/a/b/c")),
            selectedIndices = listOf(-1, 1, -1)
        )
        val identity = navigationColumnIdentityForColumn(state, 1)
        val collapsed = toggleColumnCollapseTransition(state, identity, emptyMap())!!
        val treeId = collapsed.state.navigationTrees.single().id
        val movedColumn = root("/other")
        val movedIdentity = NavigationColumnIdentity(treeId, columnStableKey(movedColumn))
        val movedState = FinderState(
            columns = listOf(movedColumn),
            selectedIndices = listOf(-1),
            treeIds = listOf(treeId)
        )

        val outcome = toggleColumnCollapseTransition(movedState, movedIdentity, collapsed.snapshots)

        assertNull(outcome)
        assertEquals(1, movedState.columns.size)
    }

    @Test
    fun singleColumnTreeWithoutSnapshotDoesNothing() {
        val state = FinderState(columns = listOf(root("/a")), selectedIndices = listOf(-1))
        val identity = navigationColumnIdentityForColumn(state, 0)

        val outcome = toggleColumnCollapseTransition(state, identity, emptyMap())

        assertNull(outcome)
    }
}
