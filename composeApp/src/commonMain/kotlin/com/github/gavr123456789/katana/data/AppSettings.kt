package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.ui.ThemeDefinition
import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val size: Int = 1,
    val favoritePaths: List<String> = emptyList(),
    val favoritesCollapsed: Boolean = false,
    val collapsedDirectoryGroups: Map<String, Map<String, List<String>>> = emptyMap(),
    val directorySortPreferences: Map<String, DirectorySortPreference> = emptyMap(),
    val directoryPinnedItems: Map<String, List<String>> = emptyMap(),
    val audioAutoNextEnabled: Boolean = true,
    val matchNewColumnWidth: Boolean = false,
    val theme: String = "katana_orange",
    val themes: List<ThemeDefinition> = ThemeDefinition.defaults()
)
