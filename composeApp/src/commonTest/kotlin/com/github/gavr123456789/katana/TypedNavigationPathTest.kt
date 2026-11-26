package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.MountedVolume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TypedNavigationPathTest {
    @Test
    fun resolvesHomeAliasAndAbsolutePaths() {
        val home = "/Users/test"
        assertEquals(home, resolveTypedNavigationPath("Home", home))
        assertEquals(home, resolveTypedNavigationPath("~", home))
        assertEquals("$home/My Files", resolveTypedNavigationPath("Home/My Files", home))
        assertEquals("$home/My Files", resolveTypedNavigationPath("~/My Files/\n", home))
        assertEquals("/Volumes/Disk/file.pdf", resolveTypedNavigationPath("/Volumes/Disk/file.pdf", home))
        assertEquals("/", typedNavigationParent("/file.pdf"))
    }

    @Test
    fun resolvesWindowsPathsAndTheirParents() {
        val home = "C:\\Users\\test"
        assertEquals("C:/Users/test/Documents", resolveTypedNavigationPath("Home/Documents", home))
        assertEquals("D:/file.pdf", resolveTypedNavigationPath("D:\\file.pdf", home))
        assertEquals("D:/", typedNavigationParent("D:/file.pdf"))
        assertEquals("//server/share/file.pdf", resolveTypedNavigationPath("\\\\server\\share\\file.pdf", home))
    }

    @Test
    fun handlesDotSegmentsAndRejectsInvalidInput() {
        val home = "/Users/test"
        assertEquals("/Users/Documents", resolveTypedNavigationPath("~/../Documents/./", home))
        assertNull(resolveTypedNavigationPath("Documents", home))
        assertNull(resolveTypedNavigationPath("/path/one\n/path/two", home))
        assertNull(resolveTypedNavigationPath("  ", home))
    }

    @Test
    fun completesOnlyMatchingFoldersAndPreservesTheTypedAlias() {
        val completion = assertNotNull(navigationPathCompletion("Home/do", "/Users/test", emptyList()))
        assertEquals("/Users/test", completion.directory)
        assertEquals(
            listOf(NavigationPathSuggestion("Documents", "Home/Documents/")),
            completion.suggestions(
                listOf(item("Documents", true), item("downloads.txt", false), item("Pictures", true)),
                emptyList()
            )
        )
    }

    @Test
    fun continuesFromAnAcceptedFolderAndKeepsWindowsSeparators() {
        val home = "C:\\Users\\test"
        val completion = assertNotNull(navigationPathCompletion("C:\\Users\\", home, emptyList()))
        assertEquals("C:/Users", completion.directory)
        assertEquals(
            listOf(NavigationPathSuggestion("test", "C:\\Users\\test\\")),
            completion.suggestions(listOf(item("test", true)), emptyList())
        )
    }

    @Test
    fun completesUnderAnAvailableMountedFolder() {
        val volumes = listOf(MountedVolume("Shared Files", "saf:root", "Shared Files"))
        val completion = assertNotNull(navigationPathCompletion("Shared Files/Re", "/files", volumes))
        assertEquals("saf:root", completion.directory)
        val suggestion = completion.suggestions(listOf(item("Reports", true)), emptyList()).single()
        assertEquals("Shared Files/Reports/", suggestion.path)
        assertEquals("saf:root/Reports", resolveNavigationLocation(suggestion.path, "/files", volumes))
    }

    private fun item(name: String, isDirectory: Boolean): FileSystemItem = object : FileSystemItem {
        override val name = name
        override val path = "/$name"
        override val isDirectory = isDirectory
        override val size = 0L
        override val lastModified = 0L
    }
}
