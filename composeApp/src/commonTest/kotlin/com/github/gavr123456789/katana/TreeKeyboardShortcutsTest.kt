package com.github.gavr123456789.katana

import androidx.compose.ui.input.key.Key
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.navigationTreeIndexForKey
import com.github.gavr123456789.katana.models.navigationTreeRootColumnIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TreeKeyboardShortcutsTest {
    @Test
    fun numberRowKeysMapToZeroBasedTreeOrdinals() {
        assertEquals((0..8).toList(), listOf(
            Key.One, Key.Two, Key.Three, Key.Four, Key.Five,
            Key.Six, Key.Seven, Key.Eight, Key.Nine
        ).map { navigationTreeIndexForKey(it) })
        assertNull(navigationTreeIndexForKey(Key.Zero))
        assertNull(navigationTreeIndexForKey(Key.A))
    }

    @Test
    fun rootOrdinalsFollowTheExistingPinnedColumnGroups() {
        val columns = listOf(
            directory("/first"),
            directory("/first/child"),
            directory("/second", isPinned = true),
            ColumnType.TextEditor("/second/readme.txt", "readme.txt"),
            directory("/third", isPinned = true)
        )

        assertEquals(0, navigationTreeRootColumnIndex(columns, 0))
        assertEquals(2, navigationTreeRootColumnIndex(columns, 1))
        assertEquals(4, navigationTreeRootColumnIndex(columns, 2))
        assertNull(navigationTreeRootColumnIndex(columns, -1))
        assertNull(navigationTreeRootColumnIndex(columns, 3))
    }

    private fun directory(path: String, isPinned: Boolean = false): ColumnType.Directory =
        ColumnType.Directory(
            ColumnData(path, listOf(item("$path/item.txt"))),
            isPinned = isPinned
        )

    private fun item(path: String): FileSystemItem = object : FileSystemItem {
        override val name: String = path.substringAfterLast('/')
        override val path: String = path
        override val isDirectory: Boolean = false
        override val size: Long = 0L
        override val lastModified: Long = 0L
    }
}
