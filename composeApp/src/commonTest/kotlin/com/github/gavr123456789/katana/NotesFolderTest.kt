package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesFolderTest {
    private fun item(name: String, isDirectory: Boolean = false): FileSystemItem = object : FileSystemItem {
        override val name: String = name
        override val path: String = "/tmp/notes/$name"
        override val isDirectory: Boolean = isDirectory
        override val size: Long = 1L
        override val lastModified: Long = 0L
    }

    @Test
    fun markdownOnlyFolderIsANotesFolder() {
        assertTrue(isNotesFolder(listOf(item("one.md"), item("two.markdown"))))
    }

    @Test
    fun otherContentIsNotANotesFolder() {
        assertFalse(isNotesFolder(emptyList()))
        assertFalse(isNotesFolder(listOf(item("one.md"), item("image.png"))))
        assertFalse(isNotesFolder(listOf(item("nested", isDirectory = true), item("one.md"))))
    }

    @Test
    fun hiddenFilesAreIgnored() {
        assertTrue(isNotesFolder(listOf(item("one.md"), item(".katana-notes-colors.json"))))
    }

    @Test
    fun colorsRoundTrip() {
        val settings = buildNotesColorSettings(
            colors = mapOf("one.md" to "blue", "bad.md" to "pink"),
            updatedAt = 1_234L
        )
        assertEquals("blue", settings.colors["one.md"])
        assertEquals("default", settings.colors["bad.md"])
        assertEquals(settings, decodeNotesColorSettings(encodeNotesColorSettings(settings)))
    }

    @Test
    fun noteOrderRoundTripsAndDropsDuplicates() {
        val settings = buildNotesColorSettings(
            colors = emptyMap(),
            updatedAt = 2_000L,
            order = listOf("b.md", "a.md", "b.md", "")
        )
        assertEquals(listOf("b.md", "a.md"), settings.order)
        assertEquals(settings, decodeNotesColorSettings(encodeNotesColorSettings(settings)))
    }

    @Test
    fun decodeRejectsBadData() {
        assertNull(decodeNotesColorSettings("not json"))
        assertNull(decodeNotesColorSettings(""))
    }

    @Test
    fun colorsFileSitsInsideFolder() {
        assertEquals(
            "/some/path/notes/.katana-notes-colors.json",
            notesColorsFilePath("/some/path/notes")
        )
    }

    @Test
    fun noteLinesKeepTaskIndexes() {
        val lines = parseNoteLines("# shopping\n\nmilk\n\n- [ ] bread\n- [x] eggs")
        assertEquals("# shopping", lines.first().text)
        val bread = lines.first { it.text == "bread" }
        val eggs = lines.first { it.text == "eggs" }
        assertEquals(4, bread.sourceIndex)
        assertEquals(5, eggs.sourceIndex)
        assertTrue(eggs.checked)
        assertFalse(bread.checked)
    }

    @Test
    fun noteTitleUsesHeadingOrFileName() {
        assertEquals("shopping", noteTitle("# shopping\nmilk", "file.md"))
        assertEquals("file", noteTitle("milk", "file.md"))
    }
}
