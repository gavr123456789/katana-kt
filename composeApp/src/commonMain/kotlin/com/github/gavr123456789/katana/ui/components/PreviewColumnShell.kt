package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand

@Composable
internal fun PreviewColumnShell(
    shape: Shape,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onPreviewKeyEvent: ((KeyEvent) -> Boolean)? = null,
    focusable: Boolean = true,
    content: @Composable () -> Unit
) {
    var shellModifier = modifier
    if (focusRequester != null) shellModifier = shellModifier.focusRequester(focusRequester)
    if (onPreviewKeyEvent != null) shellModifier = shellModifier.onPreviewKeyEvent(onPreviewKeyEvent)
    if (focusable) shellModifier = shellModifier.focusable()
    Surface(
        modifier = shellModifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        content()
    }
}

internal fun mediaPreviewKeyEvent(
    event: KeyEvent,
    keyboardShortcutsEnabled: Boolean,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    seekBackward: () -> Unit,
    seekForward: () -> Unit,
    onTogglePlayback: () -> Unit,
    onCloseRequest: () -> Unit,
    onExpandClick: () -> Unit,
    onDeleteRequest: () -> Unit
): Boolean {
    if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) return false
    if (event.key == Key.Delete || event.key == Key.Backspace) {
        onDeleteRequest()
        return true
    }
    val command = previewColumnKeyboardCommand(
        key = event.key,
        shiftPressed = event.isShiftPressed,
        ctrlPressed = event.isCtrlPressed,
        metaPressed = event.isMetaPressed,
        altPressed = event.isAltPressed,
        isAudioPreview = true
    )
    return when (command) {
        PreviewColumnKeyboardCommand.PREVIOUS -> { if (canNavigatePrevious) onNavigatePrevious(); true }
        PreviewColumnKeyboardCommand.NEXT -> { if (canNavigateNext) onNavigateNext(); true }
        PreviewColumnKeyboardCommand.SEEK_BACKWARD -> { seekBackward(); true }
        PreviewColumnKeyboardCommand.SEEK_FORWARD -> { seekForward(); true }
        PreviewColumnKeyboardCommand.TOGGLE_PLAYBACK -> { onTogglePlayback(); true }
        PreviewColumnKeyboardCommand.CLOSE -> { onCloseRequest(); true }
        PreviewColumnKeyboardCommand.TOGGLE_EXPANSION -> { onExpandClick(); true }
        null -> false
    }
}
