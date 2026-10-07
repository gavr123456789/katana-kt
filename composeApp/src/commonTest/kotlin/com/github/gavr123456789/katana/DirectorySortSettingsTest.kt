package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.data.applyDirectorySortPreference
import com.github.gavr123456789.katana.data.remapDirectorySortPreferences
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import kotlin.test.Test
import kotlin.test.assertEquals

class DirectorySortSettingsTest {
    private data class Item(
        override val name: String,
        override val path: String,
        override val isDirectory: Boolean = false,
        override val size: Long = 0,
        override val lastModified: Long = 0
    ) : FileSystemItem

    @Test
    fun savedSortPreferenceRestoresTypeDirectionAndItemOrder() {
        val column = ColumnData(
            path = "/media",
            items = listOf(Item("alpha", "/media/alpha"), Item("zeta", "/media/zeta"))
        )

        val restored = applyDirectorySortPreference(
            column,
            DirectorySortPreference(SortType.NAME, SortOrder.DESCENDING)
        )

        assertEquals(SortType.NAME, restored.sortType)
        assertEquals(SortOrder.DESCENDING, restored.sortOrder)
        assertEquals(listOf("zeta", "alpha"), restored.items.map { it.name })
    }

    @Test
    fun movedDirectoryKeepsItsSortAndDescendantPreferences() {
        val movedPreference = DirectorySortPreference(SortType.SIZE, SortOrder.DESCENDING)
        val destinationPreference = DirectorySortPreference(SortType.NAME, SortOrder.ASCENDING)
        val nestedPreference = DirectorySortPreference(SortType.DATE, SortOrder.ASCENDING)

        assertEquals(
            mapOf(
                "/new" to movedPreference,
                "/new/nested" to nestedPreference
            ),
            remapDirectorySortPreferences(
                mapOf(
                    "/old" to movedPreference,
                    "/old/nested" to nestedPreference,
                    "/new" to destinationPreference
                ),
                mapOf("/old" to "/new")
            )
        )
    }
}
