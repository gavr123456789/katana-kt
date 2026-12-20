package com.github.gavr123456789.katana.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.github.gavr123456789.katana.TerminalSessionHandle
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal expect fun LocalTerminalColumn(
    session: TerminalSessionHandle,
    onClose: () -> Unit,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier = Modifier
)
