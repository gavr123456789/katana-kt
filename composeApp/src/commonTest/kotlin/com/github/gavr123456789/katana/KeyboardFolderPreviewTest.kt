package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.KeyboardFolderPreviewTarget
import com.github.gavr123456789.katana.models.KeyboardFilePreviewTarget
import com.github.gavr123456789.katana.models.KeyboardFolderPreviewContent
import com.github.gavr123456789.katana.models.applyKeyboardFolderPreviewLoad
import com.github.gavr123456789.katana.models.finderColumnPresentations
import com.github.gavr123456789.katana.models.minimalScrollOffsetToRevealRange
import com.github.gavr123456789.katana.models.reorderNavigationTree
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyboardFolderPreviewTest {
    @Test
    fun keyboardFolderPreviewReplacesOnlyItsTreesDependentColumns() {
        val columns = listOf(
            ColumnType.Directory(ColumnData("/work", listOf(item("/work/src", isDirectory = true)))),
            ColumnType.Directory(ColumnData("/work/old-selection", emptyList())),
            ColumnType.TextEditor("/work/old-selection/readme.txt", "readme.txt"),
            ColumnType.Directory(ColumnData("/archive", emptyList()), isPinned = true),
            ColumnType.ImagePreview("/archive/cover.png", "cover.png")
        )

        val displayed = finderColumnPresentations(
            columns,
            KeyboardFolderPreviewTarget(sourceColumnIndex = 0, folderPath = "/work/src")
        )

        assertEquals(
            listOf("/work", "/work/src", "/archive", "/archive/cover.png"),
            displayed.map { it.column.path }
        )
        assertTrue(displayed[1].isFolderPreview)
        assertEquals(0, displayed[1].stateColumnIndex)
        assertFalse(displayed.last().isFolderPreview)
    }

    @Test
    fun keyboardFolderPreviewSourceFollowsItsTreeWhenRootsAreReordered() {
        val state = FinderState(
            columns = listOf(
                ColumnType.Directory(
                    ColumnData("/work", listOf(item("/work/src", isDirectory = true)))
                ),
                ColumnType.Directory(
                    ColumnData("/archive", listOf(item("/archive/docs", isDirectory = true))),
                    isPinned = true
                )
            ),
            selectedIndices = listOf(-1, -1),
            treeIds = listOf(17, 29)
        )
        val target = KeyboardFolderPreviewTarget(
            folderPath = "/archive/docs",
            sourceColumnIdentity = NavigationColumnIdentity(29, "dir_/archive")
        )
        val reordered = reorderNavigationTree(state, sourceTreeIndex = 1, targetTreeIndex = 0)!!.state

        val displayed = finderColumnPresentations(reordered, target)

        assertTrue(displayed[1].isFolderPreview)
        assertEquals(0, displayed[1].stateColumnIndex)
        assertEquals("/archive/docs", displayed[1].column.path)
    }

    @Test
    fun keyboardFilePreviewReplacesOnlyCurrentTreeDependentsWithoutChangingNavigationState() {
        val root = ColumnType.Directory(
            ColumnData("/work", listOf(item("/work/readme.txt", isDirectory = false)))
        )
        val columns = listOf(
            root,
            ColumnType.Directory(ColumnData("/work/old", emptyList())),
            ColumnType.Directory(ColumnData("/archive", emptyList()), isPinned = true),
            ColumnType.ImagePreview("/archive/cover.png", "cover.png")
        )

        val displayed = finderColumnPresentations(
            columns = columns,
            folderPreview = null,
            filePreview = KeyboardFilePreviewTarget(0, "/work/readme.txt")
        )

        assertEquals(listOf("/work", "/work/readme.txt", "/archive", "/archive/cover.png"), displayed.map { it.column.path })
        assertTrue(displayed[1].isFilePreview)
        assertFalse(displayed[1].isFolderPreview)
        assertEquals("/work/readme.txt", displayed[1].filePreviewItem?.path)
        assertEquals("/work/old", columns[1].path)
        assertEquals(
            columns.mapIndexed { index, column -> index to column.path },
            finderColumnPresentations(
                columns = columns,
                folderPreview = null,
                filePreview = KeyboardFilePreviewTarget(0, "/work/missing.txt")
            ).map { it.stateColumnIndex to it.column.path }
        )
    }

    @Test
    fun staleOrNonDirectoryPreviewTargetsLeaveNavigationColumnsUnchanged() {
        val columns = listOf(
            ColumnType.Directory(
                ColumnData("/work", listOf(item("/work/readme.txt", isDirectory = false)))
            ),
            ColumnType.Directory(ColumnData("/work/child", emptyList()))
        )

        assertEquals(
            columns.mapIndexed { index, column -> index to column.path },
            finderColumnPresentations(
                columns,
                KeyboardFolderPreviewTarget(sourceColumnIndex = 0, folderPath = "/work/readme.txt")
            ).map { it.stateColumnIndex to it.column.path }
        )
        assertEquals(
            columns.mapIndexed { index, column -> index to column.path },
            finderColumnPresentations(
                columns,
                KeyboardFolderPreviewTarget(sourceColumnIndex = 4, folderPath = "/work/child")
            ).map { it.stateColumnIndex to it.column.path }
        )
    }

    @Test
    fun completedFolderPreviewReplacesRetainedContentsOnlyForTheActiveTarget() {
        val previousTarget = KeyboardFolderPreviewTarget(0, "/work/previous")
        val activeTarget = KeyboardFolderPreviewTarget(0, "/work/next")
        val previousContents = KeyboardFolderPreviewContent(
            target = previousTarget,
            columnData = ColumnData("/work/previous", listOf(item("/work/previous/old.txt", false)))
        )

        // Retargeting starts a load without clearing the last ready contents.
        var displayed: KeyboardFolderPreviewContent? = previousContents
        assertEquals("/work/previous", displayed?.columnData?.path)
        assertEquals(listOf("/work/previous/old.txt"), displayed?.columnData?.items?.map { it.path })

        // A slower request for the old target cannot replace the current preview.
        displayed = applyKeyboardFolderPreviewLoad(
            previous = displayed,
            activeTarget = activeTarget,
            completedTarget = previousTarget,
            loadedData = ColumnData("/work/previous", emptyList())
        )
        assertEquals(previousContents, displayed)

        displayed = applyKeyboardFolderPreviewLoad(
            previous = displayed,
            activeTarget = activeTarget,
            completedTarget = activeTarget,
            loadedData = ColumnData("/work/next", listOf(item("/work/next/new.txt", false)))
        )
        assertEquals("/work/next", displayed?.columnData?.path)
        assertEquals(listOf("/work/next/new.txt"), displayed?.columnData?.items?.map { it.path })
    }

    @Test
    fun folderPreviewScrollingKeepsVisibleRangeStableAndRevealsClippedEdges() {
        assertEquals(
            50,
            minimalScrollOffsetToRevealRange(
                currentScrollOffset = 50,
                viewportWidth = 500,
                rangeStart = 100,
                rangeEnd = 400
            )
        )
        assertEquals(
            100,
            minimalScrollOffsetToRevealRange(
                currentScrollOffset = 300,
                viewportWidth = 400,
                rangeStart = 100,
                rangeEnd = 350
            )
        )
        assertEquals(
            600,
            minimalScrollOffsetToRevealRange(
                currentScrollOffset = 500,
                viewportWidth = 300,
                rangeStart = 500,
                rangeEnd = 900
            )
        )
        assertEquals(
            250,
            minimalScrollOffsetToRevealRange(
                currentScrollOffset = 0,
                viewportWidth = 250,
                rangeStart = 100,
                rangeEnd = 500
            )
        )
    }

    private fun item(path: String, isDirectory: Boolean) = object : FileSystemItem {
        override val name = path.substringAfterLast('/')
        override val path = path
        override val isDirectory = isDirectory
        override val size = 0L
        override val lastModified = 0L
    }
}
