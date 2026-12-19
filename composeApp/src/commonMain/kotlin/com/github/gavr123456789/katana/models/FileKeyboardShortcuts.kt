package com.github.gavr123456789.katana.models

import androidx.compose.ui.input.key.Key

enum class FileKeyboardCommand {
    COPY,
    CUT,
    PASTE,
    RENAME,
    NEW_FILE,
    NEW_FOLDER,
    DELETE,
    TOGGLE_FAVORITES,
    TOGGLE_PINNED,
    ARCHIVE,
    EXTRACT
}

/** Maps the file-manager shortcuts shared with the Godot implementation. */
fun fileKeyboardCommand(
    key: Key,
    ctrlPressed: Boolean,
    metaPressed: Boolean,
    shiftPressed: Boolean,
    macOS: Boolean = false
): FileKeyboardCommand? {
    val commandPressed = ctrlPressed || metaPressed
    if (key == Key.F2) return FileKeyboardCommand.RENAME
    if (!commandPressed) {
        if (shiftPressed) return null
        return when {
            macOS && key == Key.Backspace -> FileKeyboardCommand.DELETE
            !macOS && key == Key.Delete -> FileKeyboardCommand.DELETE
            else -> null
        }
    }

    if (shiftPressed) {
        when (key) {
            Key.F -> return FileKeyboardCommand.TOGGLE_FAVORITES
            Key.A -> return FileKeyboardCommand.ARCHIVE
            Key.U -> return FileKeyboardCommand.EXTRACT
        }
    }

    return when (key) {
        Key.C -> FileKeyboardCommand.COPY
        Key.P -> FileKeyboardCommand.TOGGLE_PINNED
        Key.X -> FileKeyboardCommand.CUT
        Key.V -> FileKeyboardCommand.PASTE
        Key.N -> if (shiftPressed) FileKeyboardCommand.NEW_FOLDER else FileKeyboardCommand.NEW_FILE
        else -> null
    }
}
