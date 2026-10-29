package com.github.gavr123456789.katana

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmptyDirectoryJvmTest {
    @Test
    fun detectsVisibleContentsAndUnknownPaths() {
        val directory = Files.createTempDirectory("katana-empty-directory-")
        try {
            val provider = FileSystemProvider()
            assertEquals(true, provider.isDirectoryEmpty(directory.toString()))
            val hidden = Files.createFile(directory.resolve(".hidden"))
            assertEquals(true, provider.isDirectoryEmpty(directory.toString()))
            val visible = Files.createFile(directory.resolve("visible.txt"))
            assertEquals(false, provider.isDirectoryEmpty(directory.toString()))
            Files.delete(visible)
            assertEquals(true, provider.isDirectoryEmpty(directory.toString()))
            assertNull(provider.isDirectoryEmpty(hidden.toString()))
            assertNull(provider.isDirectoryEmpty(directory.resolve("missing").toString()))
            Files.delete(hidden)
        } finally {
            Files.walk(directory).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }
    }
}
