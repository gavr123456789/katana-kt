package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.openNavigationItemTransition
import com.github.gavr123456789.katana.models.TerminalData
import com.github.gavr123456789.katana.models.restoredActiveNavigationTreeId
import com.github.gavr123456789.katana.models.replaceNavigationTreeFromColumn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NavigationTreeTransitionTest {
    @Test
    fun replacingColumnAndDependentsChangesOnlyItsTreeAndKeepsTreeIds() {
        val initial = FinderState(
            columns = listOf(
                directory("/first"), directory("/first/child"),
                directory("/second", pinned = true), directory("/second/child")
            ),
            selectedIndices = listOf(3, 1, 7, 2),
            treeIds = listOf(41, null, 73, null)
        )
        val replacement = ColumnType.Terminal("/first/child")

        val next = replaceNavigationTreeFromColumn(
            state = initial,
            columnIndex = 1,
            replacementColumns = listOf(replacement),
            replacementSelectedIndices = listOf(-1),
            terminalStates = mapOf("/first/child" to TerminalData(listOf("ready")))
        )!!

        assertEquals(listOf("/first", "/first/child", "/second", "/second/child"), next.columns.map { it.path })
        assertEquals(listOf(3, -1, 7, 2), next.selectedIndices)
        assertEquals(listOf(41L, 73L), next.navigationTrees.map { it.id })
        assertEquals(true, next.columns[2].isPinned)
        assertEquals(mapOf("/first/child" to TerminalData(listOf("ready"))), next.terminalStates)
    }

    @Test
    fun mismatchedReplacementSelectionIsRejected() {
        val initial = FinderState(listOf(directory("/root")), listOf(-1))

        assertNull(
            replaceNavigationTreeFromColumn(
                state = initial,
                columnIndex = 0,
                replacementColumns = listOf(directory("/next")),
                replacementSelectedIndices = emptyList()
            )
        )
    }

    @Test
    fun removingLeadingTreePromotesNextRootWithoutChangingItsId() {
        val initial = FinderState(
            columns = listOf(directory("/first"), directory("/second", pinned = true)),
            selectedIndices = listOf(-1, 2),
            treeIds = listOf(11, 29)
        )

        val next = initial.copyWithNavigationTrees(initial.navigationTrees.drop(1))

        assertEquals(listOf(29L), next.navigationTrees.map { it.id })
        assertEquals(false, next.columns.single().isPinned)
        assertEquals(listOf(2), next.selectedIndices)
    }

    @Test
    fun activeTreeRestorePrefersStableIdThenFallsBackToOrdinalAndPath() {
        val initial = FinderState(
            columns = listOf(directory("/same"), directory("/same", pinned = true)),
            selectedIndices = listOf(-1, -1),
            treeIds = listOf(11, 29)
        )

        assertEquals(29L, restoredActiveNavigationTreeId(initial, 29, 0, "/same"))
        assertEquals(29L, restoredActiveNavigationTreeId(initial, 999, 1, "/same"))
        assertEquals(11L, restoredActiveNavigationTreeId(initial, null, 99, "/same"))
    }

    @Test
    fun textFilesOpenInTheTextEditor() {
        val item = file("notes.txt")
        val initial = FinderState(
            columns = listOf(ColumnType.Directory(ColumnData("/root", listOf(item)))),
            selectedIndices = listOf(0)
        )

        val transition = openNavigationItemTransition(
            state = initial,
            sourceIdentity = navigationColumnIdentityForColumn(initial, 0)!!,
            itemPath = item.path,
            fromKeyboard = false,
            loadDirectory = { ColumnData(it, emptyList()) }
        )!!

        assertEquals(ColumnType.TextEditor(item.path, item.name), transition.state.columns.last())
    }

    @Test
    fun markdownOnlyFolderOpensNotesPreview() {
        val noteFolder = item("notes", isDirectory = true)
        val initial = FinderState(
            columns = listOf(ColumnType.Directory(ColumnData("/root", listOf(noteFolder)))),
            selectedIndices = listOf(0)
        )

        val transition = openNavigationItemTransition(
            state = initial,
            sourceIdentity = navigationColumnIdentityForColumn(initial, 0)!!,
            itemPath = noteFolder.path,
            fromKeyboard = false,
            loadDirectory = { ColumnData(it, listOf(file("one.md"))) }
        )!!

        assertEquals(
            ColumnType.NotesPreview("/root/notes", "notes"),
            transition.state.columns.last()
        )
    }

    private fun directory(path: String, pinned: Boolean = false) =
        ColumnType.Directory(ColumnData(path, emptyList()), isPinned = pinned)

    private fun file(name: String): FileSystemItem = item(name)

    private fun item(name: String, isDirectory: Boolean = false): FileSystemItem = object : FileSystemItem {
        override val name = name
        override val path = "/root/$name"
        override val isDirectory = isDirectory
        override val size = 0L
        override val lastModified = 0L
    }
}
