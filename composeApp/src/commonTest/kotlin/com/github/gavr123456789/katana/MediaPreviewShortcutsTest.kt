package com.github.gavr123456789.katana

import androidx.compose.ui.input.key.Key
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaPreviewShortcutsTest {
    @Test
    fun arrowsAndPageKeysNavigateMediaInBothDirections() {
        assertEquals(
            PreviewColumnKeyboardCommand.PREVIOUS,
            previewColumnKeyboardCommand(Key.DirectionLeft, isAudioPreview = false)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.PREVIOUS,
            previewColumnKeyboardCommand(Key.PageUp, isAudioPreview = false)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.NEXT,
            previewColumnKeyboardCommand(Key.DirectionRight, isAudioPreview = false)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.NEXT,
            previewColumnKeyboardCommand(Key.PageDown, isAudioPreview = false)
        )
    }

    @Test
    fun plainArrowsSeekMediaAndShiftArrowsNavigate() {
        assertEquals(
            PreviewColumnKeyboardCommand.SEEK_BACKWARD,
            previewColumnKeyboardCommand(Key.DirectionLeft, isAudioPreview = true)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.SEEK_FORWARD,
            previewColumnKeyboardCommand(Key.PageDown, isAudioPreview = true)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.PREVIOUS,
            previewColumnKeyboardCommand(Key.DirectionLeft, shiftPressed = true, isAudioPreview = true)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.NEXT,
            previewColumnKeyboardCommand(Key.DirectionRight, shiftPressed = true, isAudioPreview = true)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.PREVIOUS,
            previewColumnKeyboardCommand(Key.DirectionLeft, shiftPressed = true, isAudioPreview = false)
        )
    }

    @Test
    fun spaceTogglesOnlyUnmodifiedAudioAndCommandKeysAreIgnoredForNavigation() {
        assertEquals(
            PreviewColumnKeyboardCommand.TOGGLE_PLAYBACK,
            previewColumnKeyboardCommand(Key.Spacebar, isAudioPreview = true)
        )
        assertEquals(null, previewColumnKeyboardCommand(Key.Spacebar, isAudioPreview = false))
        assertEquals(
            null,
            previewColumnKeyboardCommand(Key.DirectionRight, ctrlPressed = true, isAudioPreview = true)
        )
        assertEquals(
            null,
            previewColumnKeyboardCommand(Key.DirectionLeft, metaPressed = true, isAudioPreview = false)
        )
        assertEquals(
            null,
            previewColumnKeyboardCommand(Key.PageDown, altPressed = true, isAudioPreview = true)
        )
        assertEquals(null, previewColumnKeyboardCommand(Key.A, isAudioPreview = true))
    }

    @Test
    fun escapeClosesPreviewButCommandModifiedEscapeRemainsUnclaimed() {
        assertEquals(
            PreviewColumnKeyboardCommand.CLOSE,
            previewColumnKeyboardCommand(Key.Escape, isAudioPreview = false)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.CLOSE,
            previewColumnKeyboardCommand(Key.Escape, altPressed = true, isAudioPreview = true)
        )
        assertEquals(
            null,
            previewColumnKeyboardCommand(Key.Escape, ctrlPressed = true, isAudioPreview = false)
        )
        assertEquals(
            null,
            previewColumnKeyboardCommand(Key.Escape, metaPressed = true, isAudioPreview = true)
        )
    }

    @Test
    fun controlOrCommandEExpandsPreviewsAndDisabledShortcutsStayUnclaimed() {
        assertEquals(
            PreviewColumnKeyboardCommand.TOGGLE_EXPANSION,
            previewColumnKeyboardCommand(Key.E, ctrlPressed = true, isAudioPreview = false)
        )
        assertEquals(
            PreviewColumnKeyboardCommand.TOGGLE_EXPANSION,
            previewColumnKeyboardCommand(Key.E, metaPressed = true, isAudioPreview = true)
        )
        assertEquals(null, previewColumnKeyboardCommand(Key.E, isAudioPreview = false))
        assertEquals(
            null,
            previewColumnKeyboardCommand(
                Key.Escape,
                isAudioPreview = false,
                shortcutsEnabled = false
            )
        )
        assertEquals(
            null,
            previewColumnKeyboardCommand(
                Key.E,
                ctrlPressed = true,
                isAudioPreview = false,
                shortcutsEnabled = false
            )
        )
    }
}
