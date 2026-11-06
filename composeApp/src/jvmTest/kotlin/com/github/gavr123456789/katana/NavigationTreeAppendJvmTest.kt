package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.appendNavigationTreeRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavigationTreeAppendJvmTest {
    private fun root(path: String, isPinned: Boolean = false) =
        ColumnType.Directory(ColumnData(path = path, items = emptyList()), isPinned)

    @Test
    fun appendsTreeAndKeepsExistingTrees() {
        val state = FinderState(
            columns = listOf(root("/old")),
            selectedIndices = listOf(0)
        )

        val nextState = appendNavigationTreeRoot(state, root("/new"))

        assertEquals(2, nextState.navigationTrees.size)
        assertEquals("/old", nextState.navigationTrees[0].columns.single().path)
        assertEquals(0, nextState.selectedIndices.first())
        assertEquals("/new", nextState.navigationTrees[1].columns.single().path)
        assertTrue(nextState.navigationTrees[1].columns.single().isPinned)
        assertEquals(-1, nextState.selectedIndices.last())
    }

    @Test
    fun appendsUnpinnedRootToEmptyState() {
        val state = FinderState(columns = emptyList(), selectedIndices = emptyList())

        val nextState = appendNavigationTreeRoot(state, root("/new"))

        assertEquals(1, nextState.navigationTrees.size)
        assertTrue(!nextState.navigationTrees.single().columns.single().isPinned)
    }
}
