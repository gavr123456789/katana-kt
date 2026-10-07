package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.remapCollapsedDirectoryGroups
import com.github.gavr123456789.katana.data.updateCollapsedDirectoryGroups
import kotlin.test.Test
import kotlin.test.assertEquals

class DirectoryGroupSettingsTest {
    @Test
    fun collapseStateIsScopedByDirectoryAndSortTypeAndCanBeCleared() {
        val typeCollapsed = updateCollapsedDirectoryGroups(
            emptyMap(),
            "/work",
            "TYPE",
            setOf("Images")
        )
        val bothModes = updateCollapsedDirectoryGroups(
            typeCollapsed,
            "/work",
            "DATE",
            setOf("Older")
        )
        val otherDirectory = updateCollapsedDirectoryGroups(
            bothModes,
            "/archive",
            "TYPE",
            setOf("Documents")
        )

        assertEquals(
            mapOf(
                "/work" to mapOf("TYPE" to listOf("Images"), "DATE" to listOf("Older")),
                "/archive" to mapOf("TYPE" to listOf("Documents"))
            ),
            otherDirectory
        )
        assertEquals(
            mapOf(
                "/work" to mapOf("DATE" to listOf("Older")),
                "/archive" to mapOf("TYPE" to listOf("Documents"))
            ),
            updateCollapsedDirectoryGroups(otherDirectory, "/work", "TYPE", emptySet())
        )
    }

    @Test
    fun remappingFoldersPreservesDescendantsAndMergesDestinationState() {
        val state = mapOf(
            "/old" to mapOf("TYPE" to listOf("Images")),
            "/old/nested" to mapOf("DATE" to listOf("Older")),
            "/new" to mapOf("TYPE" to listOf("Documents"))
        )

        assertEquals(
            mapOf(
                "/new" to mapOf("TYPE" to listOf("Documents", "Images")),
                "/new/nested" to mapOf("DATE" to listOf("Older"))
            ),
            remapCollapsedDirectoryGroups(state, mapOf("/old" to "/new"))
        )
    }
}
