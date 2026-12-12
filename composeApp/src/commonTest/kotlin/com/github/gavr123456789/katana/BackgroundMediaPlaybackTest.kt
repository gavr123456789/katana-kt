package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.appendNavigationTreeRoot
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.openNavigationItemTransition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class BackgroundMediaPlaybackTest {
    private val files = listOf(Item("track.mp3"), Item("movie.mp4"))
    private val music = ColumnType.Directory(ColumnData("/media", files))
    private val other = ColumnType.Directory(ColumnData("/elsewhere", emptyList()))
    private val startingState = FinderState(listOf(music), listOf(-1))

    @Test
    fun leavingPreviewAndOpeningNewTreeKeepsTheSameSession() {
        for (file in files) {
            val playback = FinderMediaPlayback({ _, _ -> }, { _, _ -> })
            val opened = openFile(startingState, 0, file)
            playback.updatePreviews("workspace", opened.state)
            val session = assertNotNull(playback.preview("workspace", opened.openedColumnIdentity))

            val browsedAway = FinderState(listOf(other), listOf(-1))
            playback.updatePreviews("workspace", browsedAway)
            assertSame(session, playback.background)
            assertEquals("/media", session.source.directoryPath)

            val appended = appendNavigationTreeRoot(browsedAway, music)
            val expanded = openFile(appended, 1, file)
            playback.updatePreviews("workspace", expanded.state)
            assertNull(playback.background)
            assertSame(session, playback.preview("workspace", expanded.openedColumnIdentity))
            assertEquals(listOf(session), playback.sessions)
            assertEquals(browsedAway.navigationTrees.first(), expanded.state.navigationTrees.first())
        }
    }

    @Test
    fun explicitlyClosingPreviewDoesNotMoveItToBackground() {
        val playback = FinderMediaPlayback({ _, _ -> }, { _, _ -> })
        val opened = openFile(startingState, 0, files.first())
        playback.updatePreviews("workspace", opened.state)

        playback.discardPreview("workspace", assertNotNull(opened.openedColumnIdentity))
        playback.updatePreviews("workspace", startingState)

        assertNull(playback.background)
        assertEquals(emptyList(), playback.sessions)
    }

    @Test
    fun playingAnotherFileReplacesDetachedPlayback() {
        val playback = FinderMediaPlayback({ _, _ -> }, { _, _ -> })
        val opened = openFile(startingState, 0, files.first())
        playback.updatePreviews("workspace", opened.state)
        playback.updatePreviews("workspace", startingState)
        val detached = assertNotNull(playback.background)

        val replacement = openFile(startingState, 0, files.last())
        playback.updatePreviews("workspace", replacement.state)

        assertNull(playback.background)
        val active = assertNotNull(playback.preview("workspace", replacement.openedColumnIdentity))
        assertNotSame(detached, active)
        assertEquals(listOf(active), playback.sessions)
    }

    private fun openFile(state: FinderState, directoryIndex: Int, file: Item) =
        assertNotNull(
            openNavigationItemTransition(
                state,
                assertNotNull(navigationColumnIdentityForColumn(state, directoryIndex)),
                file.path,
                fromKeyboard = false,
                loadDirectory = { error("Expected a file preview") }
            )
        )

    private data class Item(override val name: String) : FileSystemItem {
        override val path = "/media/$name"
        override val isDirectory = false
        override val size = 0L
        override val lastModified = 0L
    }
}
