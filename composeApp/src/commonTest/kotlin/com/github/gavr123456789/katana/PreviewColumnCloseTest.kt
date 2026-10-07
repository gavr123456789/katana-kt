package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.closeColumnAndFollowingDependents
import com.github.gavr123456789.katana.models.dirtyEditorPathsRemoved
import com.github.gavr123456789.katana.utils.previewDirectoryColumnIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PreviewColumnCloseTest {
    private data class Item(
        override val name: String,
        override val path: String,
        override val isDirectory: Boolean = false,
        override val size: Long = 0,
        override val lastModified: Long = 0
    ) : FileSystemItem

    @Test
    fun closeRemovesPreviewAndItsDependentsButKeepsTheNextPinnedTreeAligned() {
        val firstRoot = ColumnType.Directory(
            ColumnData("/first", listOf(Item("image.png", "/first/image.png")))
        )
        val secondRoot = ColumnType.Directory(
            ColumnData("/second", listOf(Item("notes.md", "/second/notes.md"))),
            isPinned = true
        )
        val state = FinderState(
            columns = listOf(
                firstRoot,
                ColumnType.ImagePreview("/first/image.png", "image.png"),
                ColumnType.TextEditor("/first/draft.md", "draft.md"),
                secondRoot,
                ColumnType.TextEditor("/second/notes.md", "notes.md")
            ),
            selectedIndices = listOf(0, -1, -1, 0, -1)
        )

        val closed = closeColumnAndFollowingDependents(state, columnIndex = 1)!!

        assertEquals(listOf(firstRoot, secondRoot, state.columns[4]), closed.state.columns)
        assertEquals(listOf(0, 0, -1), closed.state.selectedIndices)
        assertEquals(listOf(0, -1, -1, 1, 2), closed.oldToNewColumnIndices)
        assertEquals(
            listOf("/first/draft.md"),
            dirtyEditorPathsRemoved(
                currentEditorPaths = listOf("/first/draft.md", "/second/notes.md"),
                nextEditorPaths = closed.state.columns.filterIsInstance<ColumnType.TextEditor>().map { it.path },
                dirtyEditorPaths = setOf("/first/draft.md", "/second/notes.md")
            )
        )
    }

    @Test
    fun previewFindsOnlyItsParentDirectoryInsideTheSamePinnedTree() {
        val firstRoot = ColumnType.Directory(ColumnData("/first", listOf(Item("image.png", "/first/image.png"))))
        val secondRoot = ColumnType.Directory(
            ColumnData("/second", listOf(Item("notes.md", "/second/notes.md"))),
            isPinned = true
        )
        val state = FinderState(
            columns = listOf(
                firstRoot,
                ColumnType.AudioPreview("/first/song.wav", "song.wav"),
                secondRoot,
                ColumnType.TextEditor("/second/notes.md", "notes.md")
            ),
            selectedIndices = listOf(0, -1, 0, -1)
        )

        assertEquals(0, previewDirectoryColumnIndex(state, 1))
        assertEquals(2, previewDirectoryColumnIndex(state, 3))
        assertNull(previewDirectoryColumnIndex(state, 0))
    }

    @Test
    fun invalidCloseIndicesAreIgnored() {
        val state = FinderState(
            columns = listOf(ColumnType.Directory(ColumnData("/home", emptyList()))),
            selectedIndices = listOf(-1)
        )

        assertNull(closeColumnAndFollowingDependents(state, -1))
        assertNull(closeColumnAndFollowingDependents(state, 1))
    }
}
