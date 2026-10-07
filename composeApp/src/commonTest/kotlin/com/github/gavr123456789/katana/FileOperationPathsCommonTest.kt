package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.topLevelFilePaths
import kotlin.test.Test
import kotlin.test.assertEquals

class FileOperationPathsCommonTest {
    @Test
    fun topLevelPathsDropDuplicatesAndNestedSelections() {
        assertEquals(
            listOf("/workspace/folder", "/workspace/other.txt"),
            topLevelFilePaths(
                listOf(
                    "/workspace/folder",
                    "/workspace/folder/child.txt",
                    "/workspace/other.txt",
                    "/workspace/folder"
                )
            )
        )
    }

    @Test
    fun topLevelPathMatchingRespectsDirectoryBoundariesAndWindowsSeparators() {
        assertEquals(
            listOf("C:\\data\\folder", "C:\\data\\folder2"),
            topLevelFilePaths(listOf("C:\\data\\folder\\child.txt", "C:\\data\\folder", "C:\\data\\folder2"))
        )
    }
}
