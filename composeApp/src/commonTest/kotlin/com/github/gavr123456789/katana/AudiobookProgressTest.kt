package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.models.FileSystemItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudiobookProgressTest {
    private fun item(name: String, isDirectory: Boolean = false): FileSystemItem = object : FileSystemItem {
        override val name: String = name
        override val path: String = "/tmp/book/$name"
        override val isDirectory: Boolean = isDirectory
        override val size: Long = 1L
        override val lastModified: Long = 0L
    }

    @Test
    fun audioOnlyFolderIsABook() {
        val files = listOf(item("one.mp3"), item("two.m4a"))
        assertTrue(isAudiobookFolder(files))
    }

    @Test
    fun nonAudioContentIsNotABook() {
        assertFalse(isAudiobookFolder(listOf(item("chapter.txt"), item("audio.mp3"))))
        assertFalse(isAudiobookFolder(listOf(item("photo.jpg"))))
    }

    @Test
    fun hiddenFilesAreExcluded() {
        val files = listOf(item("visible.mp3"), item(".katana-audiobook-progress.json"))
        assertTrue(isAudiobookFolder(files))
    }

    @Test
    fun foldersAndEmptyFoldersAreNotBooks() {
        assertFalse(isAudiobookFolder(emptyList()))
        assertFalse(isAudiobookFolder(listOf(item("folder", isDirectory = true))))
    }

    @Test
    fun progressRoundTrips() {
        val progress = buildAudiobookProgress(
            positions = mapOf("a.mp3" to 12_000L, "b.m4a" to 3_400L),
            updatedAt = 1_234_567_891L
        )
        assertEquals(progress, decodeAudiobookProgress(encodeAudiobookProgress(progress)))
    }

    @Test
    fun zeroPositionsAreDropped() {
        val progress = buildAudiobookProgress(
            positions = mapOf("a.mp3" to 0L),
            updatedAt = 1_000L
        )
        assertEquals(emptyMap<String, Long>(), decodeAudiobookProgress(encodeAudiobookProgress(progress))?.positions)
    }

    @Test
    fun decodeRejectsBadData() {
        assertNull(decodeAudiobookProgress("not json"))
        assertNull(decodeAudiobookProgress(""))
    }

    @Test
    fun progressFilePathSitsInsideFolder() {
        assertEquals(
            "/some/path/book/.katana-audiobook-progress.json",
            audiobookProgressFilePath("/some/path/book")
        )
    }
}
