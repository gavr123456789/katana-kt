package com.github.gavr123456789.katana.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
actual fun LocalTerminalColumn(
    path: String,
    history: List<String>,
    commandHistory: List<String>,
    onStateChange: (List<String>, List<String>) -> Unit,
    onClose: () -> Unit,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier
) {
    TerminalColumn(path, history, commandHistory, onStateChange, onClose, dimensions, shape, modifier)
}
