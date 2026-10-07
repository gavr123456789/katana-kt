package com.github.gavr123456789.katana.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

fun Modifier.treeHeaderReorderDrag(
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit
): Modifier = composed {
    var headerLeftInWindow by remember { mutableFloatStateOf(0f) }
    val latestOnTreeDragChanged by rememberUpdatedState(onTreeDragChanged)

    onGloballyPositioned { headerLeftInWindow = it.boundsInWindow().left }
        .pointerInput(treeIndex) {
            awaitPointerEventScope {
                var downPosition: Offset? = null
                var isDraggingTree = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull()
                    when (event.type) {
                        PointerEventType.Press -> {
                            downPosition = change?.position
                            isDraggingTree = false
                        }
                        PointerEventType.Move -> {
                            val down = downPosition
                            val position = change?.position
                            if (down != null && position != null && event.buttons.isPrimaryPressed) {
                                if (kotlin.math.abs(position.x - down.x) > 6.dp.toPx()) {
                                    isDraggingTree = true
                                }
                                if (isDraggingTree) {
                                    latestOnTreeDragChanged(treeIndex, headerLeftInWindow + position.x, false)
                                    change.consume()
                                }
                            }
                        }
                        PointerEventType.Release -> {
                            val position = change?.position
                            if (isDraggingTree && position != null) {
                                latestOnTreeDragChanged(treeIndex, headerLeftInWindow + position.x, true)
                                change.consume()
                            }
                            downPosition = null
                            isDraggingTree = false
                        }
                        else -> Unit
                    }
                }
            }
        }
}

