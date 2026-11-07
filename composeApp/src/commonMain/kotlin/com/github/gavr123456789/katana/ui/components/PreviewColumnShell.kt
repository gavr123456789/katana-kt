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
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent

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
