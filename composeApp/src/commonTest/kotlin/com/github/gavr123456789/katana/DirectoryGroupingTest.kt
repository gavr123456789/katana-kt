package com.github.gavr123456789.katana

import androidx.compose.ui.input.key.Key
import com.github.gavr123456789.katana.models.DirectoryGroupingLayout
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.pinnedDirectoryGroupTitle
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.models.directoryGroupingLayout
import com.github.gavr123456789.katana.models.firstFocusableDirectoryItemIndex
import com.github.gavr123456789.katana.models.nextVisibleDirectoryItemIndex
import com.github.gavr123456789.katana.models.nextVisibleDirectoryItemIndexFromGroupHeader
import com.github.gavr123456789.katana.models.toggleCollapsedDirectoryGroup
import com.github.gavr123456789.katana.models.isToggleAllDirectoryGroupsShortcut
import com.github.gavr123456789.katana.models.toggleAllCollapsedDirectoryGroups
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DirectoryGroupingTest {
    private data class Item(
        override val name: String,
        override val path: String,
        override val isDirectory: Boolean = false,
        override val size: Long = 1,
        override val lastModified: Long = 0
    ) : FileSystemItem

    private val items = listOf(
        Item("archive.zip", "/tmp/katana-grouping-test/archive.zip", lastModified = 172_800_000),
        Item("notes.txt", "/tmp/katana-grouping-test/notes.txt", lastModified = 0),
        Item("readme.md", "/tmp/katana-grouping-test/readme.md", lastModified = 172_800_000),
        Item("first.png", "/tmp/katana-grouping-test/first.png", lastModified = 0),
        Item("second.jpg", "/tmp/katana-grouping-test/second.jpg", lastModified = 86_400_000)
    )

    @Test
    fun commandGRecognizesTypeAndDateGroupingWithControlOrCommand() {
        assertTrue(isToggleAllDirectoryGroupsShortcut(Key.G, ctrlPressed = true, metaPressed = false, sortType = SortType.TYPE))
        assertTrue(isToggleAllDirectoryGroupsShortcut(Key.G, ctrlPressed = false, metaPressed = true, sortType = SortType.DATE))
        assertTrue(!isToggleAllDirectoryGroupsShortcut(Key.G, ctrlPressed = false, metaPressed = false, sortType = SortType.TYPE))
        assertTrue(!isToggleAllDirectoryGroupsShortcut(Key.G, ctrlPressed = true, metaPressed = false, sortType = SortType.NAME))
    }

    @Test
    fun toggleAllGroupsCollapsesEverythingThenExpandsEverything() {
        val titles = listOf("Archives", "Documents", "Images")
        assertEquals(titles.toSet(), toggleAllCollapsedDirectoryGroups(titles, emptySet()))
        assertEquals(emptySet(), toggleAllCollapsedDirectoryGroups(titles, titles.toSet()))
        assertEquals(titles.toSet(), toggleAllCollapsedDirectoryGroups(titles, setOf("Images")))
    }

    @Test
    fun pinnedItemsFormTheFirstGroupInGroupedSorts() {
        val pinnedPaths = setOf(items[1].path, items[3].path)

        val layout = directoryGroupingLayout(items, SortType.TYPE, emptySet(), pinnedPaths)

        val pinnedGroup = layout.groups.first()
        assertEquals(pinnedDirectoryGroupTitle, pinnedGroup.title)
        assertEquals(listOf(1, 3), pinnedGroup.itemIndices)
        val otherIndices = layout.groups.drop(1).flatMap { it.itemIndices }
        assertTrue(otherIndices.none { it == 1 || it == 3 })
        assertEquals(items.indices.toList().sorted(), layout.groups.flatMap { it.itemIndices }.sorted())
    }

    @Test
    fun collapsingPinnedGroupHidesOnlyItsRows() {
        val pinnedPaths = setOf(items[1].path, items[3].path)
        val expanded = directoryGroupingLayout(items, SortType.TYPE, emptySet(), pinnedPaths)

        val collapsed = directoryGroupingLayout(
            items,
            SortType.TYPE,
            setOf(pinnedDirectoryGroupTitle),
            pinnedPaths
        )

        assertEquals(expanded.groups, collapsed.groups)
        assertEquals(
            expanded.visibleItemIndices.filterNot { it == 1 || it == 3 },
            collapsed.visibleItemIndices
        )
    }

    @Test
    fun collapsingTypeGroupHidesOnlyItsRowsAndKeepsItsHeader() {
        val expanded = directoryGroupingLayout(items, SortType.TYPE)
        val imageGroup = expanded.groups.single { it.title == "Images" }
        val collapsedTitles = toggleCollapsedDirectoryGroup(emptySet(), imageGroup.title)
        val collapsed = directoryGroupingLayout(items, SortType.TYPE, collapsedTitles)

        assertEquals(expanded.groups, collapsed.groups)
        assertEquals(
            expanded.visibleItemIndices.filterNot { it in imageGroup.itemIndices },
            collapsed.visibleItemIndices
        )
        assertTrue(imageGroup.itemIndices.all { it in collapsed.lazyIndexByItemIndex })
        assertNotNull(collapsed.headerLazyIndexByTitle[imageGroup.title])
        assertTrue(collapsed.groups.any { it.title == imageGroup.title })
    }

    @Test
    fun togglingTheSameGroupReopensItWithoutChangingOtherGroups() {
        val expanded = directoryGroupingLayout(items, SortType.TYPE)
        val images = expanded.groups.single { it.title == "Images" }
        val documents = expanded.groups.single { it.title == "Documents" }
        val collapsedTitles = toggleCollapsedDirectoryGroup(emptySet(), images.title)
        val collapsedLayout = directoryGroupingLayout(items, SortType.TYPE, collapsedTitles)
        val reopenedTitles = toggleCollapsedDirectoryGroup(collapsedTitles, images.title)
        val reopenedLayout = directoryGroupingLayout(items, SortType.TYPE, reopenedTitles)

        assertTrue(documents.itemIndices.all { it in collapsedLayout.visibleItemIndices })
        assertEquals(emptySet(), reopenedTitles)
        assertEquals(expanded.visibleItemIndices, reopenedLayout.visibleItemIndices)
    }

    @Test
    fun dateGroupsUseTheSameIndependentCollapseBehavior() {
        val now = getCurrentTimeMillis()
        val dateItems = items.mapIndexed { index, item ->
            item.copy(lastModified = now - when (index) {
                0 -> 0
                1 -> 40L * 24 * 60 * 60 * 1000
                2 -> 400L * 24 * 60 * 60 * 1000
                else -> 2L * 24 * 60 * 60 * 1000
            })
        }
        val expanded = directoryGroupingLayout(dateItems, SortType.DATE)
        assertTrue(expanded.groups.size > 1)

        expanded.groups.forEach { group ->
            val collapsed = directoryGroupingLayout(
                dateItems,
                SortType.DATE,
                toggleCollapsedDirectoryGroup(emptySet(), group.title)
            )
            assertEquals(expanded.groups, collapsed.groups)
            assertTrue(group.itemIndices.none { it in collapsed.visibleItemIndices })
            assertTrue(collapsed.headerLazyIndexByTitle.containsKey(group.title))
            assertEquals(
                expanded.visibleItemIndices.filterNot { it in group.itemIndices },
                collapsed.visibleItemIndices
            )
        }
    }

    @Test
    fun keyboardMovementSkipsCollapsedRowsAndRetainsAnimationIndices() {
        val layout = directoryGroupingLayout(
            items,
            SortType.TYPE,
            setOf("Documents")
        )

        assertEquals(listOf(0, 3, 4), layout.visibleItemIndices)
        assertEquals(0, nextVisibleDirectoryItemIndex(1, -1, layout.visibleItemIndices))
        assertEquals(3, nextVisibleDirectoryItemIndex(2, 1, layout.visibleItemIndices))
        assertEquals(4, nextVisibleDirectoryItemIndex(3, 1, layout.visibleItemIndices))
        assertNull(nextVisibleDirectoryItemIndex(4, 1, layout.visibleItemIndices))
        assertFalse(0 in layout.lazyIndexByItemIndex.values)
        assertEquals(3, layout.lazyIndexByItemIndex[1])
        assertEquals(4, layout.lazyIndexByItemIndex[2])
        assertEquals(2, layout.headerLazyIndexByTitle["Documents"])
    }

    @Test
    fun firstKeyboardFocusSkipsCollapsedGroupRowsAndIsAbsentForEmptyDirectories() {
        val expanded = directoryGroupingLayout(items, SortType.TYPE)
        val firstGroup = expanded.groups.first()
        val collapsed = directoryGroupingLayout(items, SortType.TYPE, setOf(firstGroup.title))
        val expectedFirstVisibleItem = expanded.visibleItemIndices.first { it !in firstGroup.itemIndices }

        assertEquals(expectedFirstVisibleItem, firstFocusableDirectoryItemIndex(collapsed))
        assertNull(firstFocusableDirectoryItemIndex(directoryGroupingLayout(emptyList(), SortType.NAME)))
    }

    @Test
    fun keyboardMovementUsesDisplayedGroupOrderWhenSortingIsDisabled() {
        val interleavedItems = listOf(
            Item("first.png", "/tmp/katana-grouping-test/interleaved-first.png"),
            Item("notes.txt", "/tmp/katana-grouping-test/interleaved-notes.txt"),
            Item("second.jpg", "/tmp/katana-grouping-test/interleaved-second.jpg"),
            Item("archive.zip", "/tmp/katana-grouping-test/interleaved-archive.zip")
        )
        val collapsed = directoryGroupingLayout(interleavedItems, SortType.TYPE, setOf("Documents"))

        assertEquals(listOf(0, 2, 1, 3), collapsed.itemIndicesInDisplayOrder)
        assertEquals(3, nextVisibleDirectoryItemIndex(
            currentItemIndex = 1,
            direction = 1,
            visibleItemIndices = collapsed.visibleItemIndices,
            itemIndicesInDisplayOrder = collapsed.itemIndicesInDisplayOrder
        ))
        assertEquals(2, nextVisibleDirectoryItemIndex(
            currentItemIndex = 1,
            direction = -1,
            visibleItemIndices = collapsed.visibleItemIndices,
            itemIndicesInDisplayOrder = collapsed.itemIndicesInDisplayOrder
        ))
    }

    @Test
    fun keyboardMovementFromGroupHeaderEntersThatGroupOrSkipsItWhenCollapsed() {
        val expanded = directoryGroupingLayout(items, SortType.TYPE)
        assertEquals(1, nextVisibleDirectoryItemIndexFromGroupHeader(expanded, "Documents", 1))
        assertEquals(0, nextVisibleDirectoryItemIndexFromGroupHeader(expanded, "Documents", -1))

        val collapsed = directoryGroupingLayout(items, SortType.TYPE, setOf("Documents"))
        assertEquals(3, nextVisibleDirectoryItemIndexFromGroupHeader(collapsed, "Documents", 1))
        assertEquals(0, nextVisibleDirectoryItemIndexFromGroupHeader(collapsed, "Documents", -1))
    }

    @Test
    fun ungroupedSortingKeepsEveryFileVisibleInOriginalOrder() {
        val layout: DirectoryGroupingLayout = directoryGroupingLayout(items, SortType.NAME, setOf("Images"))

        assertTrue(layout.groups.isEmpty())
        assertEquals(items.indices.toList(), layout.visibleItemIndices)
        assertEquals(items.indices.associateWith { it }, layout.lazyIndexByItemIndex)
    }
}
