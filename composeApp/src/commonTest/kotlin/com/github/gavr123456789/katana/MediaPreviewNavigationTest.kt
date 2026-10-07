package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.utils.mediaPreviewNavigation
import com.github.gavr123456789.katana.utils.mediaPreviewNeighbors
import com.github.gavr123456789.katana.utils.navigateMediaPreview
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaPreviewNavigationTest {
    private data class Item(
        override val name: String,
        override val path: String,
        override val isDirectory: Boolean = false,
        override val size: Long = 0,
        override val lastModified: Long = 0
    ) : FileSystemItem

    @Test
    fun navigationSkipsTextAndDirectoriesAndKeepsDirectoryOrder() {
        val items = listOf(
            Item("cover.png", "/music/cover.png"),
            Item("notes.md", "/music/notes.md"),
            Item("song.mp3", "/music/song.mp3"),
            Item("folder.wav", "/music/folder.wav", isDirectory = true),
            Item("last.ogg", "/music/last.ogg")
        )

        assertEquals(
            "/music/song.mp3",
            mediaPreviewNeighbors(items, "/music/cover.png").nextPath
        )
        assertEquals(
            "/music/cover.png",
            mediaPreviewNeighbors(items, "/music/song.mp3").previousPath
        )
        assertEquals(
            "/music/last.ogg",
            mediaPreviewNeighbors(items, "/music/song.mp3").nextPath
        )
    }

    @Test
    fun navigationReturnsNullAtEndsOrWhenCurrentPathIsNotPreviewable() {
        val items = listOf(
            Item("cover.png", "/music/cover.png"),
            Item("song.wav", "/music/song.wav")
        )

        assertEquals(null, mediaPreviewNeighbors(items, "/music/cover.png").previousPath)
        assertEquals(null, mediaPreviewNeighbors(items, "/music/song.wav").nextPath)
        assertEquals(
            null,
            mediaPreviewNeighbors(items, "/music/missing.png").nextPath
        )
    }

    @Test
    fun navigationUsesTheDirectoryInThePreviewTree() {
        val directory = ColumnType.Directory(
            ColumnData(
                "/music",
                listOf(
                    Item("cover.png", "/music/cover.png"),
                    Item("notes.md", "/music/notes.md"),
                    Item("song.mp3", "/music/song.mp3")
                )
            )
        )
        val state = FinderState(
            columns = listOf(directory, ColumnType.ImagePreview("/music/cover.png", "cover.png")),
            selectedIndices = listOf(0, -1)
        )

        assertEquals("/music/song.mp3", mediaPreviewNavigation(state, 1)?.nextPath)
        assertEquals(0, mediaPreviewNavigation(state, 1)?.directoryColumnIndex)
        assertEquals(null, mediaPreviewNavigation(state, 0))
    }

    @Test
    fun navigationSwitchesPreviewTypeAndMovesDirectorySelection() {
        val music = ColumnType.Directory(
            ColumnData(
                "/music",
                listOf(
                    Item("cover.png", "/music/cover.png"),
                    Item("notes.md", "/music/notes.md"),
                    Item("song.wav", "/music/song.wav"),
                    Item("last.ogg", "/music/last.ogg")
                )
            )
        )
        val anotherTree = ColumnType.Directory(
            ColumnData("/other", listOf(Item("outside.png", "/other/outside.png"))),
            isPinned = true
        )
        val state = FinderState(
            columns = listOf(
                music,
                ColumnType.ImagePreview("/music/cover.png", "cover.png"),
                anotherTree
            ),
            selectedIndices = listOf(0, -1, 0)
        )

        val moved = navigateMediaPreview(state, 1, "/music/song.wav")

        assertEquals("/music/song.wav", (moved?.columns?.get(1) as? ColumnType.AudioPreview)?.path)
        assertEquals(2, moved?.selectedIndices?.get(0))
        assertEquals(0, moved?.selectedIndices?.get(2))
        assertEquals(true, (moved?.columns?.get(2) as? ColumnType.Directory)?.isPinned)
        assertEquals(state.navigationTrees.map { it.id }, moved?.navigationTrees?.map { it.id })
        assertEquals(state.navigationTrees[1], moved?.navigationTrees?.get(1))
        assertEquals(null, navigateMediaPreview(state, 1, "/other/outside.png"))
        assertEquals("/music/cover.png", (state.columns[1] as ColumnType.ImagePreview).path)
    }
}
