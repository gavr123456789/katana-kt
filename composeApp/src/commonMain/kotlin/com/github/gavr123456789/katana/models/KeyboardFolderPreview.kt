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
    val filePreviewItem: FileSystemItem? = null
) {
    val isFilePreview: Boolean get() = filePreviewItem != null
}

/** Compatibility overload for callers that still hold only the legacy flattened columns. */
fun finderColumnPresentations(
    columns: List<ColumnType>,
    folderPreview: KeyboardFolderPreviewTarget?,
    filePreview: KeyboardFilePreviewTarget? = null,
    folderPreviewContent: KeyboardFolderPreviewContent? = null
): List<FinderColumnPresentation> = finderColumnPresentations(
    state = FinderState(columns, List(columns.size) { -1 }),
    folderPreview = folderPreview,
    filePreview = filePreview,
    folderPreviewContent = folderPreviewContent
)

/** Builds a temporary display list with a folder or file preview in the focused tree. */
fun finderColumnPresentations(
    state: FinderState,
    folderPreview: KeyboardFolderPreviewTarget?,
    filePreview: KeyboardFilePreviewTarget? = null,
    folderPreviewContent: KeyboardFolderPreviewContent? = null
): List<FinderColumnPresentation> {
    val columns = state.columns
    fun resolveSourceColumnIndex(identity: NavigationColumnIdentity?, legacyIndex: Int): Int? =
        identity?.let { navigationColumnIndex(state, it) }
            ?: legacyIndex.takeIf { it in columns.indices }
    val sourceColumnIndex = folderPreview?.let {
        resolveSourceColumnIndex(it.sourceColumnIdentity, it.sourceColumnIndex)
    } ?: filePreview?.let {
        resolveSourceColumnIndex(it.sourceColumnIdentity, it.sourceColumnIndex)
    } ?: return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    val source = columns.getOrNull(sourceColumnIndex) as? ColumnType.Directory
        ?: return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }

    val focusedFolder = folderPreview?.let { target ->
        source.data.items.firstOrNull { it.path == target.folderPath && it.isDirectory }
    }
    val focusedFile = if (folderPreview == null) {
        filePreview?.let { target -> source.data.items.firstOrNull { it.path == target.filePath && !it.isDirectory } }
    } else null
    if ((folderPreview != null && focusedFolder == null) ||
        (filePreview != null && folderPreview == null && focusedFile == null)
    ) {
        return columns.mapIndexed { index, column -> FinderColumnPresentation(index, column) }
    }
    val previewPath = focusedFolder?.path ?: focusedFile?.path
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
                        column = ColumnType.Directory(previewColumnData),
                        isFolderPreview = focusedFolder != null,
                        filePreviewItem = focusedFile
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
