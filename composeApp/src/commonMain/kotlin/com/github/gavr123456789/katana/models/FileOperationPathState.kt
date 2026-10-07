package com.github.gavr123456789.katana.models

import com.github.gavr123456789.katana.remapFilePath

/** Path-keyed UI state that must stay aligned after a successful file operation. */
data class FileOperationPathState<Draft>(
    val terminalStates: Map<String, TerminalData>,
    val selectedPaths: Set<String>,
    val selectionAnchor: SelectionAnchor?,
    val clipboardPaths: List<String>,
    val textEditorDrafts: Map<String, Draft>,
    val audioPlaybackPositions: Map<String, Long>,
    val focusedDirectoryPath: String?,
    val suppressedDirectorySelectionPath: String?,
    val keyboardFolderPreviewTarget: KeyboardFolderPreviewTarget?,
    val keyboardFilePreviewTarget: KeyboardFilePreviewTarget?
)

/** Remaps every path reference that is independent of the filesystem-reloaded column list. */
fun <Draft> remapFileOperationPathState(
    state: FileOperationPathState<Draft>,
    mappings: Map<String, String>
): FileOperationPathState<Draft> {
    if (mappings.isEmpty()) return state

    return state.copy(
        terminalStates = state.terminalStates.entries.associate { (path, terminalState) ->
            remapFilePath(path, mappings) to terminalState
        },
        selectedPaths = state.selectedPaths.mapTo(linkedSetOf()) { remapFilePath(it, mappings) },
        selectionAnchor = state.selectionAnchor?.let { anchor ->
            anchor.copy(
                directoryPath = remapFilePath(anchor.directoryPath, mappings),
                itemPath = remapFilePath(anchor.itemPath, mappings)
            )
        },
        clipboardPaths = state.clipboardPaths.map { remapFilePath(it, mappings) },
        textEditorDrafts = state.textEditorDrafts.entries.associate { (path, draft) ->
            remapFilePath(path, mappings) to draft
        },
        audioPlaybackPositions = state.audioPlaybackPositions.entries.associate { (path, positionMs) ->
            remapFilePath(path, mappings) to positionMs
        },
        focusedDirectoryPath = state.focusedDirectoryPath?.let { remapFilePath(it, mappings) },
        suppressedDirectorySelectionPath = state.suppressedDirectorySelectionPath
            ?.let { remapFilePath(it, mappings) },
        keyboardFolderPreviewTarget = state.keyboardFolderPreviewTarget?.let { target ->
            target.copy(folderPath = remapFilePath(target.folderPath, mappings))
        },
        keyboardFilePreviewTarget = state.keyboardFilePreviewTarget?.let { target ->
            target.copy(filePath = remapFilePath(target.filePath, mappings))
        }
    )
}
