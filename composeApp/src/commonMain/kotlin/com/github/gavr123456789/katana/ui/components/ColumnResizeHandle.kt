package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.ui.cursor.columnResizePointerIcon
import com.github.gavr123456789.katana.ui.cursor.columnScrollPointerIcon
import kotlin.math.roundToInt

private val columnResizeHitAreaWidth = 12.dp
private val minimumScrollThumbHeight = 24.dp

@Composable
fun ColumnResizeHandle(
    identity: NavigationColumnIdentity,
    modifier: Modifier = Modifier,
    verticalInset: androidx.compose.ui.unit.Dp = 0.dp,
    scrollIndicator: ColumnScrollIndicator? = null,
    onScrollToFraction: (Float) -> Unit = {},
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onResize: (Float, Boolean) -> Unit
) {
    val density = LocalDensity.current
    var handleHeightPx by remember(identity) { mutableFloatStateOf(0f) }
    var isResizing by remember(identity) { mutableStateOf(false) }
    var isThumbDragging by remember(identity) { mutableStateOf(false) }
    var isMouseInsideHandle by remember(identity) { mutableStateOf(false) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnResize by rememberUpdatedState(onResize)
    val currentScrollIndicator by rememberUpdatedState(scrollIndicator)
    val currentOnScrollToFraction by rememberUpdatedState(onScrollToFraction)
    val currentVerticalInset by rememberUpdatedState(verticalInset)
    val resizeLineColor = MaterialTheme.colorScheme.outlineVariant
    val activeLineColor = MaterialTheme.colorScheme.primary
    val scrollThumbColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val insetPx = with(density) { currentVerticalInset.toPx() }
    val trackHeightPx = (handleHeightPx - insetPx * 2f).coerceAtLeast(0f)
    val thumbHeightPx = with(density) {
        val indicator = currentScrollIndicator ?: return@with 0f
        val requested = trackHeightPx * indicator.thumbFraction
        val minimum = minOf(minimumScrollThumbHeight.toPx(), trackHeightPx)
        requested.coerceAtMost(trackHeightPx).coerceAtLeast(minimum)
    }
    val thumbTopPx = insetPx + (currentScrollIndicator?.progress ?: 0f) *
        (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)

    Box(
        modifier = modifier
            .pointerInput(identity) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> isMouseInsideHandle = true
                            PointerEventType.Exit -> isMouseInsideHandle = false
                        }
                    }
                }
            }
            .onSizeChanged { handleHeightPx = it.height.toFloat() }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .requiredWidth(columnResizeHitAreaWidth)
                .fillMaxHeight()
                .pointerHoverIcon(columnResizePointerIcon)
                .pointerInput(identity) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        isResizing = true
                        currentOnDragStart()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = activeChange(event, down.id) ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val dragAmount = change.positionChange().x
                            if (dragAmount != 0f) {
                                change.consume()
                                currentOnResize(
                                    dragAmount / density.density,
                                    event.keyboardModifiers.isShiftPressed
                                )
                            }
                        }
                        isResizing = false
                        currentOnDragEnd()
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
            ) {
                val centerX = size.width / 2f
                val inset = currentVerticalInset.toPx().coerceAtMost(size.height / 2f)
                val height = (size.height - inset * 2f).coerceAtLeast(0f)
                if (height <= 0f) return@Canvas

                drawLine(
                    color = if (isResizing) activeLineColor else resizeLineColor,
                    start = Offset(centerX, inset),
                    end = Offset(centerX, inset + height),
                    strokeWidth = 3.dp.toPx()
                )
            }
        }

        if (currentScrollIndicator != null && trackHeightPx > 0f) {
            val isThumbVisible = currentScrollIndicator?.isVisible == true ||
                isThumbDragging ||
                isMouseInsideHandle
            AnimatedVisibility(
                visible = isThumbVisible,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, thumbTopPx.roundToInt()) },
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .width(columnResizeHitAreaWidth)
                        .height(with(density) { thumbHeightPx.toDp() })
                        .pointerHoverIcon(columnScrollPointerIcon)
                        .pointerInput(identity) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val startProgress = currentScrollIndicator?.progress ?: return@awaitEachGesture
                                var dragDistance = 0f
                                isThumbDragging = true
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = activeChange(event, down.id) ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val dragAmount = change.positionChange().y
                                    if (dragAmount != 0f) {
                                        change.consume()
                                        dragDistance += dragAmount
                                        val range = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                                        val fraction = startProgress + dragDistance / range
                                        currentOnScrollToFraction(fraction.coerceIn(0f, 1f))
                                    }
                                }
                                isThumbDragging = false
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(
                                color = scrollThumbColor,
                                shape = RoundedCornerShape(1.5.dp)
                            )
                    )
                }
            }
        }
    }
}

data class ColumnScrollIndicator(
    val progress: Float,
    val thumbFraction: Float,
    val isVisible: Boolean
)

private fun activeChange(
    event: androidx.compose.ui.input.pointer.PointerEvent,
    pointerId: androidx.compose.ui.input.pointer.PointerId
): androidx.compose.ui.input.pointer.PointerInputChange? =
    event.changes.firstOrNull { it.id == pointerId }
        ?: event.changes.firstOrNull()
