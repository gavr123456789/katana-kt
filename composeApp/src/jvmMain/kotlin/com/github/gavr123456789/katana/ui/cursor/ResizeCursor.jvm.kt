package com.github.gavr123456789.katana.ui.cursor

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Cursor

internal actual val columnResizePointerIcon: PointerIcon =
    PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))

internal actual val columnScrollPointerIcon: PointerIcon =
    PointerIcon(Cursor(Cursor.N_RESIZE_CURSOR))
