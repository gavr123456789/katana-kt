package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.restoredDirectorySelectedIndex
import kotlin.test.Test
import kotlin.test.assertEquals

class RestoredSelectionIndexTest {
    private val items = listOf(item("/dir/a"), item("/dir/b"), item("/dir/c"))

    @Test
    fun persistedSelectionWinsWhenItStillExists() {
        assertEquals(2, restoredDirectorySelectedIndex(items, "/dir/c", "/dir/a"))
    }

    @Test
    fun missingPersistedSelectionFallsBackToTheNextOpenColumn() {
        assertEquals(1, restoredDirectorySelectedIndex(items, "/dir/missing", "/dir/b"))
    }

    @Test
    fun missingSavedAndChildPathsLeaveTheDirectoryUnselected() {
        assertEquals(-1, restoredDirectorySelectedIndex(items, null, null))
        assertEquals(-1, restoredDirectorySelectedIndex(items, "/dir/missing", "/dir/also-missing"))
    }

    private fun item(path: String) = object : FileSystemItem {
        override val name = path.substringAfterLast('/')
        override val path = path
        override val isDirectory = false
        override val size = 0L
        override val lastModified = 0L
    }
}
