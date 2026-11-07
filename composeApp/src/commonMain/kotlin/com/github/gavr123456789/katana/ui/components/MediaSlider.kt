package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun MediaSliderCanvas(
    value: Float,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trackInset: Dp = 0.dp,
    showThumb: Boolean = false,
    activeColor: Color? = null,
    inactiveColor: Color? = null,
    onValueChange: (Float) -> Unit,
    onDragFinished: (() -> Unit)? = null,
    onHoverFraction: ((Float?) -> Unit)? = null
) {
    val resolvedActiveColor = activeColor ?: MaterialTheme.colorScheme.primary
    val resolvedInactiveColor = inactiveColor
        ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Canvas(
        modifier = modifier
            .pointerInput(enabled) {
                if (onHoverFraction != null) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Move -> {
                                    if (event.changes.isNotEmpty() && size.width > 0) {
                                        onHoverFraction(
                                            (event.changes.first().position.x / size.width)
                                                .coerceIn(0f, 1f)
                                        )
                                    }
                                }
                                PointerEventType.Exit -> onHoverFraction(null)
                                else -> {}
                            }
                        }
                    }
                }
            }
            .pointerInput(enabled) {
                detectHorizontalDragGestures(
                    onDragEnd = { onDragFinished?.invoke() },
                    onDragCancel = { onDragFinished?.invoke() }
                ) { change, _ ->
                    if (enabled && size.width > 0) {
                        onValueChange((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(enabled) {
                detectTapGestures { offset ->
                    if (enabled && size.width > 0) {
                        onValueChange((offset.x / size.width).coerceIn(0f, 1f))
                        onDragFinished?.invoke()
                    }
                }
            }
    ) {
        val y = size.height / 2f
        val insetPx = trackInset.toPx()
        val trackStart = insetPx
        val trackEnd = size.width - insetPx
        val fraction = value.coerceIn(0f, 1f)
        val trackLength = trackEnd - trackStart
        val thumbRadius = if (showThumb) 5.dp.toPx() else 0f
        val thumbX = trackStart + trackLength * fraction
        drawLine(
            color = resolvedInactiveColor,
            start = Offset(trackStart, y),
            end = Offset(trackEnd, y),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = resolvedActiveColor,
            start = Offset(trackStart, y),
            end = Offset(thumbX, y),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        if (showThumb) {
            drawCircle(
                color = resolvedActiveColor,
                radius = thumbRadius,
                center = Offset(thumbX, y)
            )
        }
    }
}
