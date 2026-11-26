package com.github.gavr123456789.katana.data

import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.TerminalData
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


class KatanaDatabase(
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
            // Simple path concatenation, works on UNIX and usually Windows/Java handles '/'
            return if (home.endsWith("/")) "$home.katana" else "$home/.katana"
        }

    private val dbPath: String
        get() = "$dbDir/state.json"

    init {
        // Ensure directory exists on init or first write
    }

    fun load(): AppState {
        val content = fileSystemProvider.readText(dbPath)
        // a plain null value means the state was reset so start fresh
        if (content.isBlank() || content.trim().startsWith("null")) return AppState()
        
        return try {
            json.decodeFromString<AppState>(content).also {
                writesBlockedByLoadError = false
            }
        } catch (e: Exception) {
            writesBlockedByLoadError = true
            e.printStackTrace()
            AppState()
        }
    }

    fun save(state: AppState): Boolean {
        if (writesBlockedByLoadError) return false
        return try {
            if (!fileSystemProvider.ensureDirectoryExists(dbDir)) return false
            val content = json.encodeToString(state)
            fileSystemProvider.writeText(dbPath, content)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun updateSession(session: SessionState) {
        val currentState = load()
        val existingSessionIndex = currentState.sessions.indexOfFirst { it.id == session.id }
        
        val newSessions = if (existingSessionIndex >= 0) {
            currentState.sessions.toMutableList().apply {
                this[existingSessionIndex] = session
            }
        } else {
            currentState.sessions + session
        }
        
        save(currentState.copy(sessions = newSessions))
    }

    fun updateWorkspaces(workspaces: List<WorkspaceState>, activeWorkspaceId: String?) {
        val currentState = load()
        save(
            currentState.copy(
                workspaces = workspaces,
                activeWorkspaceId = activeWorkspaceId
            )
        )
    }

    fun updateMediaProgress(mediaProgress: Map<String, MediaProgress>) {
        val currentState = load()
        val mergedProgress = currentState.mediaProgress + mediaProgress
        if (mergedProgress != currentState.mediaProgress) {
            save(currentState.copy(mediaProgress = mergedProgress))
        }
    }

    fun getMostRecentSession(): SessionState? {
        return load().sessions.maxByOrNull { it.lastActive }
    }

    fun updateTerminalState(path: String, outputHistory: List<String>) {
        val currentState = load()
        val newTerminalStates = currentState.terminalStates.toMutableMap()
        newTerminalStates[path] = TerminalData(outputHistory)
        save(currentState.copy(terminalStates = newTerminalStates))
    }

    fun getTerminalState(path: String): TerminalData? {
        return load().terminalStates[path]
    }
}
