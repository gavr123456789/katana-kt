package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.data.AppSettings
import com.github.gavr123456789.katana.data.DirectorySortPreference
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.models.SelectionAnchor
import com.github.gavr123456789.katana.data.AppState
import com.github.gavr123456789.katana.data.KatanaDatabase
import com.github.gavr123456789.katana.data.SavedColumn
import com.github.gavr123456789.katana.data.SavedColumnType
import com.github.gavr123456789.katana.data.SessionState
import com.github.gavr123456789.katana.data.SettingsManager
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsManagerJvmTest {

    private lateinit var tempHome: Path
    private lateinit var originalHome: String

    @Before
    fun setup() {
        originalHome = System.getProperty("user.home")
        tempHome = Files.createTempDirectory("katana-settings-")
        System.setProperty("user.home", tempHome.toString())
    }

    @After
    fun tearDown() {
        System.setProperty("user.home", originalHome)
        Files.walk(tempHome).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
        }
    }

    @Test
    fun testSaveAndLoadSettings() {
        val provider = FileSystemProvider()
        val manager = SettingsManager(provider)

        // Initial load should be default
        val defaultSettings = manager.load()
        assertEquals(1, defaultSettings.size)

        // Save new settings
        val newSettings = AppSettings(size = 2)
        manager.save(newSettings)

        // Load again
        val loadedSettings = manager.load()
        assertEquals(2, loadedSettings.size)
    }

    @Test
    fun pinnedItemsAreNormalizedOnSaveAndLoad() {
        val manager = SettingsManager(FileSystemProvider())
        val settings = AppSettings(
            directoryPinnedItems = mapOf(
                "  " to listOf("/work/a.txt"),
                "/work" to emptyList(),
                "/docs" to listOf("/docs/b.txt", "/docs/b.txt")
            )
        )

        assertTrue(manager.save(settings))

        val loaded = manager.load()
        assertEquals(mapOf("/docs" to listOf("/docs/b.txt")), loaded.directoryPinnedItems)
    }

    @Test
    fun malformedSettingsAreNotOverwritten() {
        val settingsPath = tempHome.resolve(".katana/settings.json")
        Files.createDirectories(settingsPath.parent)
        Files.writeString(settingsPath, "{broken")
        val manager = SettingsManager(FileSystemProvider())

        assertEquals(AppSettings(), manager.load())
        assertFalse(manager.save(AppSettings(size = 3)))
        assertEquals("{broken", Files.readString(settingsPath))
    }

    @Test
    fun malformedDatabaseIsNotOverwritten() {
        val databasePath = tempHome.resolve(".katana/state.json")
        Files.createDirectories(databasePath.parent)
        Files.writeString(databasePath, "{broken")
        val database = KatanaDatabase(FileSystemProvider())

        assertEquals(AppState(), database.load())
        assertFalse(database.save(AppState()))
        assertEquals("{broken", Files.readString(databasePath))
    }

    @Test
    fun validPersistenceWritesAtomically() {
        val provider = FileSystemProvider()
        val manager = SettingsManager(provider)
        val database = KatanaDatabase(provider)

        assertTrue(manager.save(AppSettings(size = 4)))
        assertTrue(database.save(AppState()))
        val dataDirectory = tempHome.resolve(".katana")
        assertTrue(Files.list(dataDirectory).use { entries ->
            entries.noneMatch { it.fileName.toString().startsWith(".katana-write") }
        })
    }


    @Test
    fun favoriteOrderCollapseStateAndUnavailablePathsSurviveSettingsReload() {
        val manager = SettingsManager(FileSystemProvider())
        val settings = AppSettings(
            size = 2,
            favoritePaths = listOf(tempHome.resolve("missing-first").toString(), tempHome.resolve("missing-second").toString()),
            favoritesCollapsed = true,
            collapsedDirectoryGroups = mapOf(
                tempHome.toString() to mapOf(
                    "TYPE" to listOf("Images"),
                    "DATE" to listOf("Older")
                )
            ),
            directorySortPreferences = mapOf(
                tempHome.toString() to DirectorySortPreference(SortType.SIZE, SortOrder.DESCENDING)
            )
        )

        assertTrue(manager.save(settings))
        assertEquals(settings, SettingsManager(FileSystemProvider()).load())
    }

    @Test
    fun olderSettingsDefaultToNoFavoritesAndExpandedSidebar() {
        Files.createDirectories(tempHome.resolve(".katana"))
        Files.writeString(tempHome.resolve(".katana/settings.json"), """{"size":4}""")

        val settings = SettingsManager(FileSystemProvider()).load()

        assertEquals(4, settings.size)
        assertEquals(emptyList(), settings.favoritePaths)
        assertFalse(settings.favoritesCollapsed)
        assertEquals(emptyMap(), settings.collapsedDirectoryGroups)
        assertEquals(emptyMap(), settings.directorySortPreferences)
    }

    @Test
    fun updateSessionImmediatelyPersistsTheLatestDirtyDraft() {
        val database = KatanaDatabase(FileSystemProvider())
        val draftPath = tempHome.resolve("notes.txt").toString()
        val session = SessionState(
            id = "immediate-flush",
            currentPath = tempHome.toString(),
            textEditorDrafts = mapOf(draftPath to "latest draft"),
            lastActive = 1L
        )

        database.updateSession(session)

        assertEquals("latest draft", database.getMostRecentSession()?.textEditorDrafts?.get(draftPath))
    }

    @Test
    fun sessionPersistencePreservesPinnedRootsAndDefaultsOldSessionsToUnpinned() {
        val database = KatanaDatabase(FileSystemProvider())
        val expandedPreviewPath = tempHome.resolve("song.wav").toString()
        val session = SessionState(
            id = "pinned-session",
            currentPath = tempHome.toString(),
            expandedPreviewPath = expandedPreviewPath,
            expandedPreviewTreeId = 29L,
            selectedPaths = setOf(
                tempHome.resolve("notes.txt").toString(),
                tempHome.resolve("draft.txt").toString()
            ),
            selectionAnchor = SelectionAnchor(tempHome.toString(), tempHome.resolve("notes.txt").toString()),
            textEditorDrafts = mapOf(tempHome.resolve("notes.txt").toString() to "unsaved draft"),
            columns = listOf(
                SavedColumn(
                    SavedColumnType.DIRECTORY,
                    tempHome.toString(),
                    isPinned = true,
                    selectedItemPath = tempHome.resolve("notes.txt").toString()
                ),
                SavedColumn(
                    SavedColumnType.AUDIO,
                    tempHome.resolve("song.wav").toString(),
                    isPinned = true,
                    playbackPositionMs = 12_340L
                )
            ),
            lastActive = 1L
        )
        assertTrue(database.save(AppState(sessions = listOf(session))))
        val restoredSession = requireNotNull(database.getMostRecentSession())
        val restoredColumns = restoredSession.columns
        assertEquals(expandedPreviewPath, restoredSession.expandedPreviewPath)
        assertEquals(29L, restoredSession.expandedPreviewTreeId)
        assertEquals(session.selectedPaths, restoredSession.selectedPaths)
        assertEquals(session.selectionAnchor, restoredSession.selectionAnchor)
        assertEquals(
            mapOf(tempHome.resolve("notes.txt").toString() to "unsaved draft"),
            restoredSession.textEditorDrafts
        )
        assertTrue(restoredColumns.all { it.isPinned })
        assertEquals(tempHome.resolve("notes.txt").toString(), restoredColumns.first().selectedItemPath)
        assertEquals(SavedColumnType.AUDIO, restoredColumns.last().type)
        assertEquals(tempHome.resolve("song.wav").toString(), restoredColumns.last().path)
        assertEquals(12_340L, restoredColumns.last().playbackPositionMs)

        Files.writeString(
            tempHome.resolve(".katana/state.json"),
            """{"sessions":[{"id":"legacy","currentPath":"$tempHome","columns":[{"type":"DIRECTORY","path":"$tempHome"},{"type":"AUDIO","path":"$expandedPreviewPath"}],"lastActive":2}]}"""
        )
        val legacySession = requireNotNull(database.getMostRecentSession())
        assertFalse(legacySession.columns.first().isPinned)
        assertNull(legacySession.columns.first().selectedItemPath)
        assertEquals(0L, legacySession.columns.last().playbackPositionMs)
        assertNull(legacySession.expandedPreviewPath)
        assertNull(legacySession.expandedPreviewTreeId)
        assertEquals(emptyMap(), legacySession.textEditorDrafts)
        assertEquals(emptySet(), legacySession.selectedPaths)
        assertNull(legacySession.selectionAnchor)
    }
}
