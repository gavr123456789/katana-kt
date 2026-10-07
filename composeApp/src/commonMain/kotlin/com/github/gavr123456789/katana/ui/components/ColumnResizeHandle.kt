package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.NavigationColumnIdentity

@Composable
fun ColumnResizeHandle(
    identity: NavigationColumnIdentity,
    modifier: Modifier = Modifier,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onResize: (Float) -> Unit
) {
    val density = LocalDensity.current.density
    var isDragging by remember(identity) { mutableStateOf(false) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnResize by rememberUpdatedState(onResize)
    val lineColor = if (isDragging) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(modifier = modifier.pointerInput(identity, density) {
        detectHorizontalDragGestures(
            onDragStart = {
                isDragging = true
                currentOnDragStart()
            },
            onDragEnd = {
                isDragging = false
                currentOnDragEnd()
            },
            onDragCancel = {
                isDragging = false
                currentOnDragEnd()
            }
        ) { change, dragAmount ->
            change.consume()
            currentOnResize(dragAmount / density)
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = 2.dp.toPx()
            val centerX = size.width / 2f
            drawLine(
                color = lineColor,
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = strokeWidth
            )
        }
    }
}
