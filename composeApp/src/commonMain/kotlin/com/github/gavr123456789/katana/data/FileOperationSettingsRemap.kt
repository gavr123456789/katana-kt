package com.github.gavr123456789.katana.data

/** Moves every settings entry keyed by a path after a successful move, rename, or restore. */
fun remapFileOperationSettings(
    settings: AppSettings,
    mappings: Map<String, String>
): AppSettings {
    if (mappings.isEmpty()) return settings

    return settings.copy(
        favoritePaths = remapFavoritePaths(settings.favoritePaths, mappings),
        collapsedDirectoryGroups = remapCollapsedDirectoryGroups(
            settings.collapsedDirectoryGroups,
            mappings
        ),
        directorySortPreferences = remapDirectorySortPreferences(
            settings.directorySortPreferences,
            mappings
        ),
        directoryPinnedItems = remapDirectoryPinnedItems(
            settings.directoryPinnedItems,
            mappings
        )
    )
}
