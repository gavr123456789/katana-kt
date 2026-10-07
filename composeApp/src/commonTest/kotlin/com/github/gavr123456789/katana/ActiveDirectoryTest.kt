package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.utils.activeDirectoryPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActiveDirectoryTest {
    @Test
    fun focusedEarlierDirectoryRemainsTheActiveContext() {
        val columns = listOf(
            directory("/photos"),
            directory("/photos/2026"),
            ColumnType.ImagePreview("/photos/2026/summer.jpg", "summer.jpg")
        )

        assertEquals("/photos", activeDirectoryPath(columns, "/photos"))
    }

    @Test
    fun removedFocusedDirectoryFallsBackToTheLastColumnContext() {
        val columns = listOf(directory("/photos/2026"), directory("/photos/2026/trips"))

        assertEquals("/photos/2026/trips", activeDirectoryPath(columns, "/photos"))
    }

    @Test
    fun previewFallbackUsesItsParentDirectoryAndEmptyColumnsHaveNoContext() {
        assertEquals(
            "/photos/2026",
            activeDirectoryPath(
                listOf(ColumnType.ImagePreview("/photos/2026/summer.jpg", "summer.jpg")),
                null
            )
        )
        assertNull(activeDirectoryPath(emptyList(), null))
    }

    private fun directory(path: String): ColumnType.Directory =
        ColumnType.Directory(ColumnData(path, emptyList()))
}
