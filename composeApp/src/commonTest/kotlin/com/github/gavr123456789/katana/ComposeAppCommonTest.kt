package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.sortItems
import com.github.gavr123456789.katana.utils.isSameOrDescendantPath
import com.github.gavr123456789.katana.models.dirtyEditorPathsRemoved
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComposeAppCommonTest {

    private data class TestFileItem(
        override val name: String,
        override val isDirectory: Boolean,
        override val lastModified: Long,
        override val path: String = "",
        override val size: Long = 0
    ) : FileSystemItem

    @Test
    fun testSortItemsByDate() {
        val items = listOf(
            TestFileItem("FileOld", false, 1000),
            TestFileItem("DirNew", true, 2000),
            TestFileItem("FileNew", false, 3000),
            TestFileItem("DirOld", true, 500)
        )

        // Date Ascending (Oldest First)
        // Expected: DirOld(500), FileOld(1000), DirNew(2000), FileNew(3000)
        val sortedAsc = sortItems(items, SortType.DATE, SortOrder.ASCENDING)
        assertEquals(4, sortedAsc.size)
        assertEquals("DirOld", sortedAsc[0].name)
        assertEquals("FileOld", sortedAsc[1].name)
        assertEquals("DirNew", sortedAsc[2].name)
        assertEquals("FileNew", sortedAsc[3].name)

        // Date Descending (Newest First)
        // Expected: FileNew(3000), DirNew(2000), FileOld(1000), DirOld(500)
        val sortedDesc = sortItems(items, SortType.DATE, SortOrder.DESCENDING)
        assertEquals("FileNew", sortedDesc[0].name)
        assertEquals("DirNew", sortedDesc[1].name)
        assertEquals("FileOld", sortedDesc[2].name)
        assertEquals("DirOld", sortedDesc[3].name)
    }

    @Test
    fun testSortItemsByName() {
        val items = listOf(
            TestFileItem("b_file", false, 0),
            TestFileItem("a_dir", true, 0),
            TestFileItem("a_file", false, 0),
            TestFileItem("b_dir", true, 0)
        )

        // Name Ascending (Dirs First, A-Z)
        // Expected: a_dir, b_dir, a_file, b_file
        val sortedAsc = sortItems(items, SortType.NAME, SortOrder.ASCENDING)
        assertEquals("a_dir", sortedAsc[0].name)
        assertEquals("b_dir", sortedAsc[1].name)
        assertEquals("a_file", sortedAsc[2].name)
        assertEquals("b_file", sortedAsc[3].name)

        // Name Descending (Dirs First, Z-A)
        // Expected: b_dir, a_dir, b_file, a_file
        val sortedDesc = sortItems(items, SortType.NAME, SortOrder.DESCENDING)
        assertEquals("b_dir", sortedDesc[0].name)
        assertEquals("a_dir", sortedDesc[1].name)
        assertEquals("b_file", sortedDesc[2].name)
        assertEquals("a_file", sortedDesc[3].name)
    }

    @Test
    fun typeSortKeepsDirectoriesFirstForBothDirectionsAndUnsortedOrder() {
        val items = listOf(
            TestFileItem("photo.png", false, 0),
            TestFileItem("z-folder", true, 0),
            TestFileItem("note.txt", false, 0),
            TestFileItem("a-folder", true, 0)
        )

        val ascending = sortItems(items, SortType.TYPE, SortOrder.ASCENDING)
        val descending = sortItems(items, SortType.TYPE, SortOrder.DESCENDING)
        val unsorted = sortItems(items, SortType.TYPE, SortOrder.NONE)

        assertEquals(listOf("a-folder", "z-folder"), ascending.take(2).map { it.name })
        assertEquals(listOf("z-folder", "a-folder"), descending.take(2).map { it.name })
        assertTrue(ascending.take(2).all { it.isDirectory })
        assertTrue(descending.take(2).all { it.isDirectory })
        assertTrue(unsorted.take(2).all { it.isDirectory })
    }

    @Test
    fun dirtyEditorPathsRemovedOnlyReturnsDirtyEditorsThatWillClose() {
        val removed = dirtyEditorPathsRemoved(
            currentEditorPaths = listOf("/work/dirty.txt", "/work/clean.txt", "/work/kept.txt"),
            nextEditorPaths = listOf("/work/kept.txt"),
            dirtyEditorPaths = setOf("/work/dirty.txt", "/work/kept.txt")
        )

        assertEquals(listOf("/work/dirty.txt"), removed)
    }

    @Test
    fun sameOrDescendantPathUsesPathBoundariesAndAcceptsWindowsSeparators() {
        assertTrue(isSameOrDescendantPath("/work/tree", "/work/tree"))
        assertTrue(isSameOrDescendantPath("/work/tree", "/work/tree/file.txt"))
        assertTrue(isSameOrDescendantPath("C:\\work\\tree", "C:\\work\\tree\\file.txt"))
        assertTrue(!isSameOrDescendantPath("/work/tree", "/work/tree-sibling/file.txt"))
    }
}
