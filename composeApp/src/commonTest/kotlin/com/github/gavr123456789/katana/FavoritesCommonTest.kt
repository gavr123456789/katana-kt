package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.normalizeFavoritePaths
import com.github.gavr123456789.katana.data.remapFavoritePaths
import com.github.gavr123456789.katana.data.reorderFavoritePaths
import com.github.gavr123456789.katana.data.toggleFavoritePaths
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.favoriteDragAutoScrollDelta
import com.github.gavr123456789.katana.models.replaceLastNavigationTreeRoot
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoritesCommonTest {
    @Test
    fun normalizesAbsolutePathsAndKeepsTheirFirstSeenOrder() {
        assertEquals(
            listOf("/work/a", "C:/work/b", "/"),
            normalizeFavoritePaths(listOf("/work/a/", "relative", "C:\\work\\b", "/work/./a", "/"))
        )
    }

    @Test
    fun folderToggleAddsMissingPathsInSelectionOrderAndPreservesExistingOrder() {
        assertEquals(
            listOf("/saved", "/new-b", "/new-a"),
            toggleFavoritePaths(listOf("/saved"), listOf("/new-b", "/new-a", "/saved"))
        )
    }

    @Test
    fun folderToggleRemovesAllWhenEverySelectedPathIsFavorite() {
        assertEquals(
            listOf("/keep"),
            toggleFavoritePaths(listOf("/a", "/keep", "/b"), listOf("/a", "/b"))
        )
    }

    @Test
    fun reorderingMovesOnePathAndKeepsTheRemainingRelativeOrder() {
        assertEquals(
            listOf("/b", "/c", "/a"),
            reorderFavoritePaths(listOf("/a", "/b", "/c"), "/a", 2)
        )
        assertEquals(
            listOf("/b", "/a", "/c"),
            reorderFavoritePaths(listOf("/b", "/a", "/c"), "/a", 1)
        )
    }

    @Test
    fun pathMappingsKeepFavoriteOrderAndDeduplicateRemappedFolders() {
        assertEquals(
            listOf("/new/a", "/new", "/keep"),
            remapFavoritePaths(
                listOf("/old/a", "/old", "/temporary/a", "/keep"),
                mapOf("/old" to "/new", "/old/a" to "/new/a", "/temporary/a" to "/new/a")
            )
        )
    }

    @Test
    fun draggingFavoritesScrollsNearViewportEdgesWithBoundedSpeed() {
        assertEquals(-12f, favoriteDragAutoScrollDelta(20f, 0f, 200f, 40f, 24f))
        assertEquals(0f, favoriteDragAutoScrollDelta(100f, 0f, 200f, 40f, 24f))
        assertEquals(12f, favoriteDragAutoScrollDelta(180f, 0f, 200f, 40f, 24f))
        assertEquals(-24f, favoriteDragAutoScrollDelta(-20f, 0f, 200f, 40f, 24f))
        assertEquals(0f, favoriteDragAutoScrollDelta(10f, 0f, 0f, 40f, 24f))
    }

    @Test
    fun favoriteOpeningReplacesOnlyTheLastPinnedTreeAndPreservesOtherTrees() {
        val firstRoot = ColumnType.Directory(ColumnData("/first", emptyList()))
        val firstChild = ColumnType.Directory(ColumnData("/first/child", emptyList()))
        val secondRoot = ColumnType.Directory(ColumnData("/second", emptyList()), isPinned = true)
        val secondChild = ColumnType.TextEditor("/second/file.txt", "file.txt")
        val state = FinderState(
            columns = listOf(firstRoot, firstChild, secondRoot, secondChild),
            selectedIndices = listOf(0, -1, 1, -1)
        )

        val changed = replaceLastNavigationTreeRoot(
            state,
            ColumnType.Directory(ColumnData("/favorite", emptyList()))
        )

        assertEquals(listOf("/first", "/first/child", "/favorite"), changed.columns.map { it.path })
        assertEquals(listOf(0, -1, -1), changed.selectedIndices)
        assertEquals(true, (changed.columns.last() as ColumnType.Directory).isPinned)
    }
}
