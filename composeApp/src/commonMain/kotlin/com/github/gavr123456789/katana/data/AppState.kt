package com.github.gavr123456789.katana.data

import kotlinx.serialization.Serializable
import com.github.gavr123456789.katana.models.SelectionAnchor
import com.github.gavr123456789.katana.models.TerminalData

@Serializable
data class AppState(
    val sessions: List<SessionState> = emptyList(),
    val workspaces: List<WorkspaceState> = emptyList(),
    val activeWorkspaceId: String? = null,
    val terminalStates: Map<String, TerminalData> = emptyMap(),
    val mediaProgress: Map<String, MediaProgress> = emptyMap()
)

@Serializable
enum class FinderNavigationMode {
    COLUMNS,
    GRAPH
}

@Serializable
data class SavedNavigationGraphNode(
    val path: String,
    val parentPath: String? = null,
    val childPaths: List<String> = emptyList(),
    val selectedItemPath: String? = null
)

@Serializable
data class SavedNavigationGraph(
    val treeId: Long,
    val activePath: String? = null,
    val nodes: List<SavedNavigationGraphNode> = emptyList()
)

@Serializable
data class WorkspaceState(
    val id: String,
    val name: String,
    val session: SessionState? = null
)

@Serializable
data class SessionState(
    val id: String,
    val parentId: String? = null,
    val currentPath: String,
    val activeDirectoryPath: String? = null,
    val expandedPaths: List<String> = emptyList(), // Deprecated, use columns
    val columns: List<SavedColumn> = emptyList(),
    val lastActive: Long,
    val tabs: List<String> = emptyList(), // Future use
    val musicPlayerState: MusicPlayerState? = null, // Future use
    val expandedPreviewPath: String? = null,
    val textEditorDrafts: Map<String, String> = emptyMap(),
    val selectedPaths: Set<String> = emptySet(),
    val selectionAnchor: SelectionAnchor? = null,
    val activeTreeIndex: Int? = null,
    val activeTreeId: Long? = null,
    val expandedPreviewTreeId: Long? = null,
    val navigationMode: FinderNavigationMode = FinderNavigationMode.COLUMNS,
    val navigationGraphs: List<SavedNavigationGraph> = emptyList()
)

@Serializable
enum class SavedColumnType {
    DIRECTORY, IMAGE, AUDIO, VIDEO, TEXT, PDF, SQLITE, EPUB, JSON, STRUCTURED, NOTES, TERMINAL
}

@Serializable
data class SavedColumn(
    val type: SavedColumnType,
    val path: String,
    val isPinned: Boolean = false,
    val playbackPositionMs: Long = 0L,
    val selectedItemPath: String? = null,
    val treeId: Long? = null,
    val structuredFormat: String? = null,
    val widthDp: Float? = null
)

@Serializable
data class MediaProgress(
    val audioPositionMs: Long? = null,
    val fb2PageIndex: Int? = null,
    val fb2CharacterOffset: Int? = null,
    val pdfPageIndex: Int? = null,
    val pdfScrollOffsetPx: Int? = null,
    val epubChapter: Int? = null,
    val epubCharacterOffset: Int? = null,
    val epubFragment: String? = null
) {
    fun merge(update: MediaProgress): MediaProgress = copy(
        audioPositionMs = update.audioPositionMs ?: audioPositionMs,
        fb2PageIndex = update.fb2PageIndex ?: fb2PageIndex,
        fb2CharacterOffset = update.fb2CharacterOffset ?: fb2CharacterOffset,
        pdfPageIndex = update.pdfPageIndex ?: pdfPageIndex,
        pdfScrollOffsetPx = update.pdfScrollOffsetPx ?: pdfScrollOffsetPx,
        epubChapter = update.epubChapter ?: epubChapter,
        epubCharacterOffset = update.epubCharacterOffset ?: epubCharacterOffset,
        epubFragment = update.epubFragment ?: epubFragment
    )
}

@Serializable
data class MusicPlayerState(
    val currentFile: String,
    val positionMs: Long,
    val isPlaying: Boolean
)
