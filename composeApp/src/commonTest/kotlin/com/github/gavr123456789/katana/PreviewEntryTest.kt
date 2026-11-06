package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.PreviewEntry
import com.github.gavr123456789.katana.models.flattenPreviewEntries
import kotlin.test.Test
import kotlin.test.assertEquals

class PreviewEntryTest {
    @Test
    fun flattenedEntriesHonorCollapsedGroups() {
        val tree = listOf(
            PreviewEntry(
                id = "group one",
                title = "Group one",
                isGroup = true,
                children = listOf(
                    PreviewEntry(id = "one", title = "One"),
                    PreviewEntry(id = "two", title = "Two")
                )
            ),
            PreviewEntry(id = "group two", title = "Group two", isGroup = true)
        )
        assertEquals(4, flattenPreviewEntries(tree, emptySet()).size)
        assertEquals(listOf("group one", "group two"), flattenPreviewEntries(tree, setOf("group one")).map { it.id })
    }

    @Test
    fun findReturnsNestedEntry() {
        val entry = PreviewEntry(
            id = "root",
            title = "Root",
            children = listOf(PreviewEntry(id = "child", title = "Child"))
        )
        assertEquals("child", entry.find("child")?.id)
        assertEquals(null, entry.find("missing"))
    }
}
