package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.reorderNavigationTree
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TreeReorderingTest {
    @Test
    fun movingTreeKeepsItsColumnsAndSelectionTogetherAndNormalizesRootPins() {
        val initial = FinderState(
            columns = listOf(
                directory("/a"), directory("/a/child"),
                directory("/b", pinned = true), ColumnType.TextEditor("/b/readme.md", "readme.md"),
                directory("/c", pinned = true)
            ),
            selectedIndices = listOf(1, 2, 3, -1, 4)
        )

        val result = reorderNavigationTree(initial, sourceTreeIndex = 0, targetTreeIndex = 2)!!

        assertEquals(listOf("/b", "/b/readme.md", "/c", "/a", "/a/child"), result.state.columns.map { it.path })
        assertEquals(listOf(3, -1, 4, 1, 2), result.state.selectedIndices)
        assertEquals(listOf(3, 4, 0, 1, 2), result.oldToNewColumnIndices)
        assertEquals(listOf(false, false, true, true, false), result.state.columns.map { it.isPinned })
    }

    @Test
    fun movingLaterTreeToFrontKeepsDuplicatePathsMappedByOriginalIndex() {
        val root = directory("/same")
        val initial = FinderState(
            columns = listOf(root, directory("/same", pinned = true)),
            selectedIndices = listOf(6, 7)
        )

        val result = reorderNavigationTree(initial, sourceTreeIndex = 1, targetTreeIndex = 0)!!

        assertEquals(listOf(7, 6), result.state.selectedIndices)
        assertEquals(listOf(1, 0), result.oldToNewColumnIndices)
        assertEquals(listOf(false, true), result.state.columns.map { it.isPinned })
    }

    @Test
    fun audioPreviewColumnsKeepTheirSelectionAndPinnedStateWhenTheirTreeMoves() {
        val initial = FinderState(
            columns = listOf(
                directory("/a"),
                directory("/b", pinned = true),
                ColumnType.AudioPreview("/b/song.wav", "song.wav")
            ),
            selectedIndices = listOf(-1, 2, -1)
        )

        val result = reorderNavigationTree(initial, sourceTreeIndex = 1, targetTreeIndex = 0)!!

        assertEquals(listOf("/b", "/b/song.wav", "/a"), result.state.columns.map { it.path })
        assertEquals(listOf(2, -1, -1), result.state.selectedIndices)
        assertEquals(listOf(false, false, true), result.state.columns.map { it.isPinned })
    }

    @Test
    fun invalidTreeOrdinalsAreIgnoredAndSameTreeIsAnIdentity() {
        val initial = FinderState(listOf(directory("/a")), listOf(-1))

        assertNull(reorderNavigationTree(initial, sourceTreeIndex = -1, targetTreeIndex = 0))
        assertNull(reorderNavigationTree(initial, sourceTreeIndex = 0, targetTreeIndex = 1))
        assertEquals(initial, reorderNavigationTree(initial, 0, 0)?.state)
        assertEquals(listOf(0), reorderNavigationTree(initial, 0, 0)?.oldToNewColumnIndices)
    }

    private fun directory(path: String, pinned: Boolean = false) =
        ColumnType.Directory(ColumnData(path, emptyList()), isPinned = pinned)
}
