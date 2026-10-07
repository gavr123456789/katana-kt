package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.remapNavigationColumnIdentity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NavigationColumnIdentityTest {
    @Test
    fun remapUpdatesColumnKeyAndTreePositionTogether() {
        val oldState = FinderState(
            columns = listOf(
                ColumnType.Directory(ColumnData("/source", emptyList())),
                ColumnType.ImagePreview("/source/old.png", "old.png"),
                ColumnType.Directory(ColumnData("/archive", emptyList()), isPinned = true),
                ColumnType.Terminal("/archive")
            ),
            selectedIndices = listOf(-1, -1, -1, -1),
            treeIds = listOf(17, null, 29, null)
        )
        val newState = FinderState(
            columns = listOf(
                ColumnType.Directory(ColumnData("/archive", emptyList())),
                ColumnType.Terminal("/archive"),
                ColumnType.Directory(ColumnData("/source", emptyList()), isPinned = true),
                ColumnType.ImagePreview("/source/new.png", "new.png")
            ),
            selectedIndices = listOf(-1, -1, -1, -1),
            treeIds = listOf(29, null, 17, null)
        )

        assertEquals(
            NavigationColumnIdentity(17, "img_/source/new.png"),
            remapNavigationColumnIdentity(
                oldState = oldState,
                newState = newState,
                identity = NavigationColumnIdentity(17, "img_/source/old.png"),
                oldToNewColumnIndices = listOf(2, 3, 0, 1)
            )
        )
        assertNull(
            remapNavigationColumnIdentity(
                oldState = oldState,
                newState = newState,
                identity = NavigationColumnIdentity(17, "img_/source/old.png"),
                oldToNewColumnIndices = listOf(2, -1, 0, 1)
            )
        )
    }
}
