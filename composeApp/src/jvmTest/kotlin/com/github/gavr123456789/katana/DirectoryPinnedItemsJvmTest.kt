package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.normalizeDirectoryPinnedItems
import com.github.gavr123456789.katana.data.remapDirectoryPinnedItems
import com.github.gavr123456789.katana.data.toggleDirectoryPinnedItems
import com.github.gavr123456789.katana.data.withPinnedItemsFirst
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.utils.sortItems
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DirectoryPinnedItemsJvmTest {
    private data class Item(
        override val name: String,
        override val path: String,
        override val isDirectory: Boolean = false,
        override val size: Long = 1,
        override val lastModified: Long = 0
    ) : FileSystemItem

    @Test
    fun normalizeDropsBlankKeysAndEmptyPinLists() {
        val normalized = normalizeDirectoryPinnedItems(
            mapOf(
                "  " to listOf("/work/a.txt"),
                "/work" to emptyList(),
                "/docs" to listOf("/docs/b.txt")
            )
        )

        assertEquals(mapOf("/docs" to listOf("/docs/b.txt")), normalized)
    }

    @Test
    fun normalizeDeduplicatesPinsAndKeepsTheirOrder() {
        val normalized = normalizeDirectoryPinnedItems(
            mapOf("/work" to listOf("/work/b.txt", "/work/a.txt", "/work/b.txt"))
        )

        assertEquals(mapOf("/work" to listOf("/work/b.txt", "/work/a.txt")), normalized)
    }

    @Test
    fun togglePinsMissingItemsAndKeepsExistingOrder() {
        val pins = mapOf("/work" to listOf("/work/old.txt"))

        val next = toggleDirectoryPinnedItems(
            pins,
            "/work",
            listOf("/work/new.txt", "/work/old.txt")
        )

        assertEquals(mapOf("/work" to listOf("/work/old.txt", "/work/new.txt")), next)
    }

    @Test
    fun toggleUnpinsEveryItemWhenAllArePinned() {
        val pins = mapOf(
            "/work" to listOf("/work/a.txt", "/work/b.txt"),
            "/docs" to listOf("/docs/c.txt")
        )

        val next = toggleDirectoryPinnedItems(
            pins,
            "/work",
            listOf("/work/b.txt", "/work/a.txt")
        )

        assertEquals(mapOf("/docs" to listOf("/docs/c.txt")), next)
    }

    @Test
    fun toggleLeavesOtherDirectoriesUntouched() {
        val next = toggleDirectoryPinnedItems(
            emptyMap(),
            "/work",
            listOf("/work/a.txt")
        )

        assertEquals(mapOf("/work" to listOf("/work/a.txt")), next)
        assertEquals(emptyMap(), next - "/work")
    }

    @Test
    fun remapMovesPinsWhenDirectoryIsRenamed() {
        val pins = mapOf("/old" to listOf("/old/a.txt", "/old/b.txt"))

        val next = remapDirectoryPinnedItems(pins, mapOf("/old" to "/new"))

        assertEquals(mapOf("/new" to listOf("/new/a.txt", "/new/b.txt")), next)
    }

    @Test
    fun remapSupportsMixedWindowsSeparators() {
        val pins = mapOf("C:\\work" to listOf("C:/work/a.txt"))

        val next = remapDirectoryPinnedItems(pins, mapOf("C:\\work" to "C:\\docs"))

        assertEquals(mapOf("C:\\docs" to listOf("C:/docs/a.txt")), next)
    }

    @Test
    fun remapKeepsPinWhenItemIsRenamed() {
        val pins = mapOf("/work" to listOf("/work/a.txt"))

        val next = remapDirectoryPinnedItems(pins, mapOf("/work/a.txt" to "/work/z.txt"))

        assertEquals(mapOf("/work" to listOf("/work/z.txt")), next)
    }

    @Test
    fun remapDropsPinWhenItemMovesToAnotherDirectory() {
        val pins = mapOf("/work" to listOf("/work/a.txt"))

        val next = remapDirectoryPinnedItems(pins, mapOf("/work/a.txt" to "/docs/a.txt"))

        assertEquals(emptyMap(), next)
    }

    @Test
    fun pinnedItemsMoveToTopAndKeepSortedOrderInsideBothParts() {
        val items = listOf(
            Item("a", "/work/a"),
            Item("b", "/work/b"),
            Item("c", "/work/c"),
            Item("d", "/work/d")
        )

        val ordered = withPinnedItemsFirst(items, listOf("/work/d", "/work/b"))

        assertEquals(listOf("/work/b", "/work/d", "/work/a", "/work/c"), ordered.map { it.path })
    }

    @Test
    fun unpinnedItemReturnsToSortedPositionAfterResort() {
        val items = listOf(
            Item("c", "/work/c"),
            Item("a", "/work/a"),
            Item("b", "/work/b")
        )

        val sortedThenPinned = withPinnedItemsFirst(
            sortItems(items, SortType.NAME, SortOrder.ASCENDING),
            listOf("/work/b")
        )
        assertEquals(listOf("/work/b", "/work/a", "/work/c"), sortedThenPinned.map { it.path })

        val sortedAfterUnpin = sortItems(sortedThenPinned, SortType.NAME, SortOrder.ASCENDING)
        assertEquals(listOf("/work/a", "/work/b", "/work/c"), sortedAfterUnpin.map { it.path })
    }

    @Test
    fun applyPinsToStateReordersColumnsAndKeepsSelectionByPath() {
        val data = ColumnData(
            path = "/work",
            items = listOf(
                Item("alpha", "/work/alpha"),
                Item("beta", "/work/beta"),
                Item("gamma", "/work/gamma")
            ),
            sortType = SortType.NAME,
            sortOrder = SortOrder.ASCENDING
        )
        val state = FinderState(
            columns = listOf(ColumnType.Directory(data)),
            selectedIndices = listOf(1)
        )

        val next = applyDirectoryPinsToState(state, mapOf("/work" to listOf("/work/gamma")))

        val column = next.columns.single() as ColumnType.Directory
        assertEquals(listOf("/work/gamma", "/work/alpha", "/work/beta"), column.data.items.map { it.path })
        assertEquals(2, next.selectedIndices.single())
    }

    @Test
    fun applyPinsToStateRestoresNaturalOrderWhenPinIsRemoved() {
        val data = ColumnData(
            path = "/work",
            items = listOf(
                Item("z", "/work/z"),
                Item("a", "/work/a"),
                Item("m", "/work/m")
            ),
            sortType = SortType.NAME,
            sortOrder = SortOrder.ASCENDING
        )
        val state = FinderState(
            columns = listOf(ColumnType.Directory(data)),
            selectedIndices = listOf(-1)
        )

        val next = applyDirectoryPinsToState(state, emptyMap())

        val column = next.columns.single() as ColumnType.Directory
        assertEquals(listOf("/work/a", "/work/m", "/work/z"), column.data.items.map { it.path })
    }

    @Test
    fun applyPinsToStateUpdatesGraphNodes() {
        val data = ColumnData(
            path = "/work",
            items = listOf(
                Item("alpha", "/work/alpha"),
                Item("beta", "/work/beta")
            ),
            sortType = SortType.NAME,
            sortOrder = SortOrder.ASCENDING
        )
        val state = FinderState(
            columns = listOf(ColumnType.Directory(data)),
            selectedIndices = listOf(-1)
        )

        val next = applyDirectoryPinsToState(state, mapOf("/work" to listOf("/work/beta")))

        val node = next.navigationTrees.single().graph.nodes.single()
        assertEquals(listOf("/work/beta", "/work/alpha"), node.columnData.items.map { it.path })
        assertTrue(next.navigationTrees.single().columns.single() is ColumnType.Directory)
    }
}
