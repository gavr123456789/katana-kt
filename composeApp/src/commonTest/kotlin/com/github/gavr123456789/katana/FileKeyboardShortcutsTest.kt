package com.github.gavr123456789.katana

import androidx.compose.ui.input.key.Key
import com.github.gavr123456789.katana.models.FileKeyboardCommand
import com.github.gavr123456789.katana.models.fileKeyboardCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileKeyboardShortcutsTest {
    @Test
    fun copyCutPasteAndRenameSupportControlAndCommandModifiers() {
        assertEquals(FileKeyboardCommand.COPY, fileKeyboardCommand(Key.C, ctrlPressed = true, metaPressed = false, shiftPressed = false))
        assertEquals(FileKeyboardCommand.CUT, fileKeyboardCommand(Key.X, ctrlPressed = false, metaPressed = true, shiftPressed = false))
        assertEquals(FileKeyboardCommand.PASTE, fileKeyboardCommand(Key.V, ctrlPressed = true, metaPressed = false, shiftPressed = false))
        assertEquals(FileKeyboardCommand.RENAME, fileKeyboardCommand(Key.R, ctrlPressed = false, metaPressed = true, shiftPressed = false))
        assertEquals(FileKeyboardCommand.RENAME, fileKeyboardCommand(Key.F2, ctrlPressed = false, metaPressed = false, shiftPressed = false))
    }

    @Test
    fun createShortcutsChooseFileOrFolder() {
        assertEquals(FileKeyboardCommand.NEW_FILE, fileKeyboardCommand(Key.N, ctrlPressed = true, metaPressed = false, shiftPressed = false))
        assertEquals(FileKeyboardCommand.NEW_FOLDER, fileKeyboardCommand(Key.N, ctrlPressed = false, metaPressed = true, shiftPressed = true))
    }

    @Test
    fun deleteAndBackspaceAreFileCommandsWithoutModifiers() {
        assertEquals(FileKeyboardCommand.DELETE, fileKeyboardCommand(Key.Delete, ctrlPressed = false, metaPressed = false, shiftPressed = false))
        assertEquals(FileKeyboardCommand.DELETE, fileKeyboardCommand(Key.Backspace, ctrlPressed = false, metaPressed = false, shiftPressed = false))
    }

    @Test
    fun unrelatedKeysAndUnmodifiedLetterKeysRemainAvailableToNavigationOrTextInput() {
        assertNull(fileKeyboardCommand(Key.C, ctrlPressed = false, metaPressed = false, shiftPressed = false))
        assertNull(fileKeyboardCommand(Key.A, ctrlPressed = true, metaPressed = false, shiftPressed = false))
        assertNull(fileKeyboardCommand(Key.DirectionLeft, ctrlPressed = false, metaPressed = false, shiftPressed = false))
    }
}
