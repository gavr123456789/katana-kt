package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.ui.ThemeDefinition
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsManager(
    private val fileSystemProvider: FileSystemProvider
) {
    private var writesBlockedByLoadError = false

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val dbDir: String
        get() {
            val home = fileSystemProvider.getUserHome()
            return if (home.endsWith("/")) "$home.katana" else "$home/.katana"
        }

    private val settingsPath: String
        get() = "$dbDir/settings.json"

    fun load(): AppSettings {
        try {
            val content = fileSystemProvider.readText(settingsPath)
            if (content.isBlank()) return AppSettings()

            return json.decodeFromString<AppSettings>(content).let { loaded ->
                writesBlockedByLoadError = false
                normalize(loaded)
            }
        } catch (e: Exception) {
            writesBlockedByLoadError = true
            e.printStackTrace()
            return AppSettings()
        }
    }

    fun save(settings: AppSettings): Boolean {
        if (writesBlockedByLoadError) return false
        return try {
            if (!fileSystemProvider.ensureDirectoryExists(dbDir)) return false
            val content = json.encodeToString(normalize(settings))
            fileSystemProvider.writeText(settingsPath, content)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun normalize(settings: AppSettings): AppSettings = settings.copy(
        favoritePaths = normalizeFavoritePaths(settings.favoritePaths),
        collapsedDirectoryGroups = normalizeCollapsedDirectoryGroups(settings.collapsedDirectoryGroups),
        directorySortPreferences = normalizeDirectorySortPreferences(settings.directorySortPreferences),
        directoryPinnedItems = normalizeDirectoryPinnedItems(settings.directoryPinnedItems),
        themes = normalizeThemes(settings.themes)
    )

    private fun normalizeThemes(themes: List<ThemeDefinition>): List<ThemeDefinition> {
        if (themes.isNotEmpty()) return themes
        return ThemeDefinition.defaults()
    }
}
