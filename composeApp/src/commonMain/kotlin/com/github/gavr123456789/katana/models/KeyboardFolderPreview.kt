package com.github.gavr123456789.katana.models

data class KeyboardFolderPreviewTarget(
    val sourceColumnIndex: Int = -1,
    val folderPath: String,
    val sourceColumnIdentity: NavigationColumnIdentity? = null
)

data class KeyboardFilePreviewTarget(
    val sourceColumnIndex: Int = -1,
    val filePath: String,
    val sourceColumnIdentity: NavigationColumnIdentity? = null
)

data class KeyboardFolderPreviewContent(
    val target: KeyboardFolderPreviewTarget,
    val columnData: ColumnData
)

data class KeyboardStructuredPreviewTarget(
    val sourceColumnIndex: Int = -1,
    val format: String,
    val itemPath: String,
    val itemTitle: String,
    val sourceColumnIdentity: NavigationColumnIdentity? = null
)

/** Keeps the last ready listing until the currently requested folder finishes loading. */
fun applyKeyboardFolderPreviewLoad(
    previous: KeyboardFolderPreviewContent?,
    activeTarget: KeyboardFolderPreviewTarget?,
    completedTarget: KeyboardFolderPreviewTarget,
    loadedData: ColumnData
): KeyboardFolderPreviewContent? =
    if (activeTarget == completedTarget) {
        KeyboardFolderPreviewContent(completedTarget, loadedData)
    } else {
        previous
    }

data class FinderColumnPresentation(
    val stateColumnIndex: Int,
    val column: ColumnType,
    val isFolderPreview: Boolean = false,
    val filePreviewItem: FileSystemItem? = null,
    val isStructuredPreview: Boolean = false
) {
    val isFilePreview: Boolean get() = filePreviewItem != null
}

/** Compatibility overload for callers that still hold only the legacy flattened columns. */
fun finderColumnPresentations(
    columns: List<ColumnType>,
    folderPreview: KeyboardFolderPreviewTarget?,
    filePreview: KeyboardFilePreviewTarget? = null,
    folderPreviewContent: KeyboardFolderPreviewContent? = null,
    structuredPreview: KeyboardStructuredPreviewTarget? = null
): List<FinderColumnPresentation> = finderColumnPresentations(
    state = FinderState(columns, List(columns.size) { -1 }),
    folderPreview = folderPreview,
    filePreview = filePreview,
    folderPreviewContent = folderPreviewContent,
    structuredPreview = structuredPreview
)

/** Builds a temporary display list with a folder or file preview in the focused tree. */
fun finderColumnPresentations(
    state: FinderState,
    folderPreview: KeyboardFolderPreviewTarget?,
    filePreview: KeyboardFilePreviewTarget? = null,
    folderPreviewContent: KeyboardFolderPreviewContent? = null,
    structuredPreview: KeyboardStructuredPreviewTarget? = null
): List<FinderColumnPresentation> {
    val columns = state.columns
    fun resolveSourceColumnIndex(identity: NavigationColumnIdentity?, legacyIndex: Int): Int? =
        identity?.let { navigationColumnIndex(state, it) }
            ?: legacyIndex.takeIf { it in columns.indices }
    val sourceColumnIndex = folderPreview?.let {
        resolveSourceColumnIndex(it.sourceColumnIdentity, it.sourceColumnIndex)
    } ?: filePreview?.let {
        resolveSourceColumnIndex(it.sourceColumnIdentity, it.sourceColumnIndex)
    } ?: structuredPreview?.let {
        resolveSourceColumnIndex(it.sourceColumnIdentity, it.sourceColumnIndex)
    } ?: return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    val source = when {
        structuredPreview != null -> columns.getOrNull(sourceColumnIndex) as? ColumnType.StructuredPreview
        else -> columns.getOrNull(sourceColumnIndex) as? ColumnType.Directory
    } ?: return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }

    val directorySource = source as? ColumnType.Directory
    val structuredSource = source as? ColumnType.StructuredPreview
    val focusedFolder = directorySource?.let { directory ->
        folderPreview?.let { target ->
            directory.data.items.firstOrNull { it.path == target.folderPath && it.isDirectory }
        }
    }
    val focusedFile = if (folderPreview == null && structuredPreview == null) {
        filePreview?.let { target ->
            directorySource?.data?.items?.firstOrNull { it.path == target.filePath && !it.isDirectory }
        }
    } else null
    val focusedStructured = structuredPreview?.takeIf {
        structuredSource?.format == it.format && structuredSource.path != it.itemPath
    }
    if ((folderPreview != null && focusedFolder == null) ||
        (filePreview != null && folderPreview == null && structuredPreview == null && focusedFile == null)
    ) {
        return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    }
    if (structuredPreview != null && focusedStructured == null) {
        return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    }
    val previewColumn = focusedStructured?.let {
        ColumnType.StructuredPreview(it.format, it.itemPath, it.itemTitle)
    }
    val previewPath = focusedFolder?.path ?: focusedFile?.path ?: focusedStructured?.itemPath
        ?: return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    val previewColumnData = folderPreviewContent?.columnData
        ?: ColumnData(previewPath, emptyList())
    val treeIndex = state.navigationTreeIndexOfColumn(sourceColumnIndex) ?: return columns.mapIndexed { index, column ->
        FinderColumnPresentation(index, column)
    }
    val nextTreeRoot = state.navigationTreeRootColumnIndex(treeIndex + 1) ?: columns.size

    return buildList {
        columns.forEachIndexed { index, column ->
            if (index > sourceColumnIndex && index < nextTreeRoot) return@forEachIndexed
            add(FinderColumnPresentation(index, column))
            if (index == sourceColumnIndex) {
                add(
                    FinderColumnPresentation(
                        stateColumnIndex = index,
                        column = previewColumn ?: ColumnType.Directory(previewColumnData),
                        isFolderPreview = focusedFolder != null,
                        filePreviewItem = focusedFile,
                        isStructuredPreview = focusedStructured != null
                    )
                )
            }
        }
    }
}


/** Returns the smallest horizontal scroll that exposes a content range when possible. */
fun minimalScrollOffsetToRevealRange(
    currentScrollOffset: Int,
    viewportWidth: Int,
    rangeStart: Int,
    rangeEnd: Int
): Int {
    val start = rangeStart.coerceAtLeast(0)
    val end = rangeEnd.coerceAtLeast(start)
    val viewport = viewportWidth.coerceAtLeast(0)
    val current = currentScrollOffset.coerceAtLeast(0)

    return when {
        end - start > viewport -> (end - viewport).coerceAtLeast(0)
        start < current -> start
        end > current + viewport -> (end - viewport).coerceAtLeast(0)
        else -> current
    }
}
