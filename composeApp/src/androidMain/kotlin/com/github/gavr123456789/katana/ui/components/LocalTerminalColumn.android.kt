package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.TerminalSessionHandle
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal actual fun LocalTerminalColumn(
    session: TerminalSessionHandle,
    onClose: () -> Unit,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Text(
            text = "Terminal is not supported on Android",
            modifier = Modifier
                .fillMaxSize()
                .padding(dimensions.rowHorizontalPadding),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
