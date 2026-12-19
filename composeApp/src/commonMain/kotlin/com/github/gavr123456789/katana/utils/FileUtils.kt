package com.github.gavr123456789.katana.utils

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.ui.graphics.vector.ImageVector
import com.github.gavr123456789.katana.models.ColumnData
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.isMacOS
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.models.navigationColumnIdentityForColumn
import com.github.gavr123456789.katana.models.navigationColumnIndex
import com.github.gavr123456789.katana.models.navigationTreeColumnLocation

// Function to get type group for sorting
fun getTypeGroup(item: FileSystemItem): String = FileTypeRegistry.sortGroupForFileName(item.name, item.isDirectory)

fun isMacApplication(item: FileSystemItem): Boolean =
    isMacOS() && item.isDirectory && item.name.endsWith(".app", ignoreCase = true)

// Function to check if file is an image (string overload)
fun isImageFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.IMAGE

// Function to check if file is an image
fun isImageFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.IMAGE

/** Godot previewable audio formats; some Compose platforms may report playback as unsupported. */
fun isAudioFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.AUDIO

fun isAudioFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.AUDIO

fun isVideoFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.VIDEO

fun isVideoFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.VIDEO

fun isPdfFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.PDF

fun isPdfFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.PDF

fun isEpubFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.EPUB

fun isEpubFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.EPUB

fun isSqliteFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.SQLITE

fun isSqliteFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.SQLITE

fun isJsonFile(path: String): Boolean = FileTypeRegistry.categoryForPath(path) == FileCategory.JSON

fun isJsonFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.JSON

data class MediaPreviewNeighbors(
    val previousPath: String?,
    val nextPath: String?
)

/** Adjacent image/audio previews in the directory's current visible order. */
fun mediaPreviewNeighbors(items: List<FileSystemItem>, currentPath: String): MediaPreviewNeighbors {
    val paths = items.asSequence()
        .filter { !it.isDirectory && (isImageFile(it) || isAudioFile(it) || isVideoFile(it)) }
        .map { it.path }
        .toList()
    val currentIndex = paths.indexOf(currentPath)
    if (currentIndex < 0) return MediaPreviewNeighbors(null, null)
    return MediaPreviewNeighbors(
        previousPath = paths.getOrNull(currentIndex - 1),
        nextPath = paths.getOrNull(currentIndex + 1)
    )
}

/**
 * Finds the directory column for a file preview within its own navigation tree.
 */
fun previewDirectoryColumnIndex(state: FinderState, previewColumnIndex: Int): Int? {
    val identity = navigationColumnIdentityForColumn(state, previewColumnIndex) ?: return null
    return previewDirectoryColumnIdentity(state, identity)?.let { navigationColumnIndex(state, it) }
}

fun previewDirectoryColumnIdentity(
    state: FinderState,
    previewIdentity: NavigationColumnIdentity
): NavigationColumnIdentity? {
    val location = navigationTreeColumnLocation(state, previewIdentity) ?: return null
    val tree = state.navigationTrees[location.treeIndex]
    val preview = tree.columns.getOrNull(location.columnIndex) ?: return null
    val previewPath = when (preview) {
        is ColumnType.ImagePreview,
        is ColumnType.AudioPreview,
        is ColumnType.VideoPreview,
        is ColumnType.TextEditor,
        is ColumnType.PdfPreview,
        is ColumnType.EpubPreview,
        is ColumnType.SqlitePreview,
        is ColumnType.NotesPreview -> preview.path
        else -> return null
    }
    val parentPath = getParentPath(previewPath)
    val directory = (location.columnIndex - 1 downTo 0)
        .asSequence()
        .mapNotNull { tree.columns.getOrNull(it) as? ColumnType.Directory }
        .firstOrNull { it.data.path == parentPath }
        ?: return null
    return NavigationColumnIdentity(previewIdentity.treeId, columnStableKey(directory))
}

data class MediaPreviewNavigation(
    val previousPath: String?,
    val nextPath: String?,
    val directoryColumnIndex: Int,
    val nextImagePaths: List<String> = emptyList()
)

private fun nextImagePreviewPaths(items: List<FileSystemItem>, currentPath: String): List<String> {
    val imagePaths = items.asSequence()
        .filter { isImageFile(it) }
        .map { it.path }
        .toList()
    val currentIndex = imagePaths.indexOf(currentPath)
    if (currentIndex < 0) return emptyList()
    return imagePaths.drop(currentIndex + 1).take(2)
}

/** Finds the media siblings for a preview within its own navigation tree. */
fun mediaPreviewNavigation(state: FinderState, previewColumnIndex: Int): MediaPreviewNavigation? {
    val previewIdentity = navigationColumnIdentityForColumn(state, previewColumnIndex) ?: return null
    return mediaPreviewNavigation(state, previewIdentity)
}

fun mediaPreviewNavigation(state: FinderState, previewIdentity: NavigationColumnIdentity): MediaPreviewNavigation? {
    val location = navigationTreeColumnLocation(state, previewIdentity) ?: return null
    val tree = state.navigationTrees[location.treeIndex]
    val preview = tree.columns.getOrNull(location.columnIndex) ?: return null
    val currentPath = when (preview) {
        is ColumnType.ImagePreview, is ColumnType.AudioPreview, is ColumnType.VideoPreview -> preview.path
        else -> return null
    }

    val directoryIdentity = previewDirectoryColumnIdentity(state, previewIdentity) ?: return null
    val directoryLocation = navigationTreeColumnLocation(state, directoryIdentity) ?: return null
    val directory = tree.columns.getOrNull(directoryLocation.columnIndex) as? ColumnType.Directory ?: return null
    val directoryIndex = navigationColumnIndex(state, directoryIdentity) ?: return null
    val neighbors = mediaPreviewNeighbors(directory.data.items, currentPath)
    return MediaPreviewNavigation(
        previousPath = neighbors.previousPath,
        nextPath = neighbors.nextPath,
        directoryColumnIndex = directoryIndex,
        nextImagePaths = nextImagePreviewPaths(directory.data.items, currentPath)
    )
}

/** Replaces a media preview with one of its adjacent siblings and moves directory selection with it. */
fun navigateMediaPreview(
    state: FinderState,
    previewColumnIndex: Int,
    targetPath: String
): FinderState? = navigationColumnIdentityForColumn(state, previewColumnIndex)?.let { identity ->
    navigateMediaPreview(state, identity, targetPath)
}

fun navigateMediaPreview(
    state: FinderState,
    previewIdentity: NavigationColumnIdentity,
    targetPath: String
): FinderState? {
    val location = navigationTreeColumnLocation(state, previewIdentity) ?: return null
    val tree = state.navigationTrees[location.treeIndex]
    val preview = tree.columns.getOrNull(location.columnIndex) ?: return null
    val navigation = mediaPreviewNavigation(state, previewIdentity) ?: return null
    if (targetPath != navigation.previousPath && targetPath != navigation.nextPath) return null

    val directoryIdentity = previewDirectoryColumnIdentity(state, previewIdentity) ?: return null
    val directoryLocation = navigationTreeColumnLocation(state, directoryIdentity) ?: return null
    val directory = tree.columns.getOrNull(directoryLocation.columnIndex) as? ColumnType.Directory
        ?: return null
    val itemIndex = directory.data.items.indexOfFirst { item ->
        item.path == targetPath && !item.isDirectory && (isImageFile(item) || isAudioFile(item) || isVideoFile(item))
    }
    if (itemIndex < 0) return null
    val item = directory.data.items[itemIndex]
    val isTreeRoot = location.columnIndex == 0 && location.treeIndex > 0
    val replacement = when {
        isImageFile(item) -> ColumnType.ImagePreview(item.path, item.name, isTreeRoot)
        isAudioFile(item) -> ColumnType.AudioPreview(item.path, item.name, isTreeRoot)
        isVideoFile(item) -> ColumnType.VideoPreview(item.path, item.name, isTreeRoot)
        else -> return null
    }

    val treeIndex = location.treeIndex
    val localPreviewColumnIndex = location.columnIndex
    val localDirectoryColumnIndex = directoryLocation.columnIndex
    if (localPreviewColumnIndex !in tree.columns.indices || localDirectoryColumnIndex !in tree.columns.indices) {
        return null
    }

    val nextColumns = tree.columns.toMutableList().apply {
        this[localPreviewColumnIndex] = replacement
    }
    val nextSelectedIndices = tree.selectedIndices.toMutableList().apply {
        while (size < tree.columns.size) add(-1)
        this[localDirectoryColumnIndex] = itemIndex
        this[localPreviewColumnIndex] = -1
    }
    val nextTrees = state.navigationTrees.toMutableList().apply {
        this[treeIndex] = tree.copy(columns = nextColumns, selectedIndices = nextSelectedIndices)
    }
    return state.copyWithNavigationTrees(nextTrees)
}

// Function to check if file is a text file (string overload)
fun isTextFile(path: String): Boolean = FileTypeRegistry.isText(path)

// Function to check if file is a text file
fun isTextFile(item: FileSystemItem): Boolean =
    !item.isDirectory && FileTypeRegistry.categoryForFileName(item.name) == FileCategory.TEXT

// Function to get appropriate icon for files and folders
fun getFileIcon(item: FileSystemItem, isEmptyDirectory: Boolean = false): ImageVector {
    if (item.isDirectory) {
        if (isEmptyDirectory) return Icons.Outlined.Folder
        // Check for special folders
        return when (item.name.lowercase()) {
            "music", "музыка" -> Icons.Filled.MusicNote
            "documents", "документы" -> Icons.Filled.Description
            "downloads", "загрузки" -> Icons.Filled.Download
            "pictures", "изображения", "images" -> Icons.Filled.Image
            "videos", "видео" -> Icons.Filled.VideoLibrary
            "desktop", "рабочий стол" -> Icons.Filled.Computer
            "applications", "приложения" -> Icons.Filled.Apps
            "library" -> Icons.Filled.LocalLibrary
            else -> Icons.Filled.Folder
        }
    } else {
        return when (FileTypeRegistry.iconCategoryForFileName(item.name)) {
            FileIconCategory.IMAGE -> Icons.Filled.Image
            FileIconCategory.VIDEO -> Icons.Filled.VideoFile
            FileIconCategory.AUDIO -> Icons.Filled.AudioFile
            FileIconCategory.PDF -> Icons.Filled.PictureAsPdf
            FileIconCategory.DATABASE -> Icons.Filled.Storage
            FileIconCategory.DOCUMENT -> Icons.Filled.Description
            FileIconCategory.TEXT -> Icons.Filled.TextSnippet
            FileIconCategory.SPREADSHEET -> Icons.Filled.TableChart
            FileIconCategory.PRESENTATION -> Icons.Filled.Slideshow
            FileIconCategory.ARCHIVE -> Icons.Filled.FolderZip
            FileIconCategory.CODE -> Icons.Filled.Code
            FileIconCategory.APPLICATION -> Icons.Filled.Apps
            FileIconCategory.OTHER -> Icons.Filled.InsertDriveFile
        }
    }
}

fun sortItems(items: List<FileSystemItem>, sortType: SortType, sortOrder: SortOrder): List<FileSystemItem> {
    if (sortOrder == SortOrder.NONE) {
        return if (sortType == SortType.TYPE) {
            items.filter { it.isDirectory } + items.filterNot { it.isDirectory }
        } else {
            items
        }
    }

    return when (sortType) {
        SortType.NAME, SortType.SIZE -> {
            val sorted = when (sortType) {
                SortType.NAME -> items.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                SortType.SIZE -> items.sortedWith(compareBy({ !it.isDirectory }, { it.size }))
                else -> items
            }
            if (sortOrder == SortOrder.DESCENDING) {
                val dirs = sorted.filter { it.isDirectory }.reversed()
                val files = sorted.filter { !it.isDirectory }.reversed()
                dirs + files
            } else {
                sorted
            }
        }
        SortType.DATE -> {
            val sorted = items.sortedBy { it.lastModified }
            if (sortOrder == SortOrder.DESCENDING) {
                sorted.reversed()
            } else {
                sorted
            }
        }
        SortType.TYPE -> {
            val sortedDirectories = items
                .filter { it.isDirectory }
                .sortedBy { it.name.lowercase() }
            val sortedFiles = items
                .filterNot { it.isDirectory }
                .sortedWith(compareBy<FileSystemItem> { getTypeGroup(it) }.thenBy { it.name.lowercase() })
            if (sortOrder == SortOrder.DESCENDING) {
                sortedDirectories.reversed() + sortedFiles.reversed()
            } else {
                sortedDirectories + sortedFiles
            }
        }
    }
}

fun loadColumn(path: String, fileSystemProvider: FileSystemProvider): ColumnData {
    val items = fileSystemProvider.listFiles(path)

    return ColumnData(
        path = path,
        items = items
    )
}

fun getFileName(path: String): String {
    val normalized = path.replace('\\', '/').removeSuffix("/")
    if (normalized.isEmpty()) return path // Return original if it was just / or empty
    val name = normalized.substringAfterLast('/')
    return if (name.isEmpty()) normalized else name
}

fun getParentPath(path: String): String {
    val normalized = path.replace('\\', '/')
    val lastSeparator = normalized.lastIndexOf('/')
    return if (lastSeparator >= 0) path.substring(0, lastSeparator) else ""
}

// finds the first item with the given path
fun indexOfItemPath(items: List<FileSystemItem>, path: String?): Int =
    if (path == null) -1 else items.indexOfFirst { it.path == path }

// keeps the selected row by finding its old path in the new items
fun reselectedItemIndex(
    oldItems: List<FileSystemItem>,
    oldSelectedIndex: Int,
    newItems: List<FileSystemItem>
): Int = indexOfItemPath(newItems, oldItems.getOrNull(oldSelectedIndex)?.path)

fun isSameOrDescendantPath(rootPath: String, candidatePath: String): Boolean {
    val root = rootPath.replace('\\', '/').trimEnd('/')
    val candidate = candidatePath.replace('\\', '/')
    if (root.isEmpty()) return candidate.startsWith('/')
    return candidate == root || candidate.startsWith("$root/")
}
