package com.github.gavr123456789.katana.models

import androidx.compose.ui.input.key.Key

enum class PreviewColumnKeyboardCommand {
    PREVIOUS,
    NEXT,
    SEEK_BACKWARD,
    SEEK_FORWARD,
    TOGGLE_PLAYBACK,
    CLOSE,
    TOGGLE_EXPANSION
}

/** Maps preview shortcuts without claiming unrelated or command-modified media navigation keys. */
fun previewColumnKeyboardCommand(
    key: Key,
    shiftPressed: Boolean = false,
    ctrlPressed: Boolean = false,
    metaPressed: Boolean = false,
    altPressed: Boolean = false,
    isAudioPreview: Boolean,
    shortcutsEnabled: Boolean = true
): PreviewColumnKeyboardCommand? {
    if (!shortcutsEnabled) return null
    if (key == Key.Escape && !ctrlPressed && !metaPressed) {
        return PreviewColumnKeyboardCommand.CLOSE
    }
    if (key == Key.E && (ctrlPressed || metaPressed)) {
        return PreviewColumnKeyboardCommand.TOGGLE_EXPANSION
    }
    if (ctrlPressed || metaPressed || altPressed) return null

    val direction = when (key) {
        Key.DirectionLeft, Key.PageUp -> -1
        Key.DirectionRight, Key.PageDown -> 1
        else -> 0
    }
    if (direction != 0) {
        if (isAudioPreview && !shiftPressed) {
            return if (direction < 0) {
                PreviewColumnKeyboardCommand.SEEK_BACKWARD
            } else {
                PreviewColumnKeyboardCommand.SEEK_FORWARD
            }
        }
        return if (direction < 0) {
            PreviewColumnKeyboardCommand.PREVIOUS
        } else {
            PreviewColumnKeyboardCommand.NEXT
        }
    }

    if (key == Key.Spacebar && isAudioPreview && !shiftPressed) {
        return PreviewColumnKeyboardCommand.TOGGLE_PLAYBACK
    }
    return null
}
