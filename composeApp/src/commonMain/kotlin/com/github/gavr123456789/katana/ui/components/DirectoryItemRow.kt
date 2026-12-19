package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.utils.getCurrentTimeMillis
import com.github.gavr123456789.katana.utils.getFileIcon
import com.github.gavr123456789.katana.ui.UiDimensions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun FileItemRow(
    fileItem: FileSystemItem,
    isEmptyDirectory: Boolean = false,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    isPending: Boolean = false,
    isKeyboardFocused: Boolean,
    isPinned: Boolean = false,
    dimensions: UiDimensions,
    sizeShare: Float? = null,
    sizeBytes: Long? = null,
    isSizeLoading: Boolean = false,
    directoryAccentColor: Color? = null,
    onFocus: () -> Unit,
    onClick: (Boolean, Boolean) -> Unit,
    onDoubleClick: () -> Unit,
    onRightClick: () -> Unit,
    onMiddleClick: () -> Unit = {},
    trailingContent: @Composable RowScope.() -> Unit = {}
) {
    val animatedSizeShare by animateFloatAsState(
        targetValue = sizeShare?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = tween(420)
    )
    // keyboard focus wins over selection colors so arrow navigation stays visible
    val accentBackground = directoryAccentColor?.copy(alpha = 0.16f)
    val backgroundColor = when {
        isSelected && isKeyboardFocused -> Color(0xFF5A3038)
        isKeyboardFocused -> MaterialTheme.colorScheme.tertiaryContainer
        isMultiSelected -> MaterialTheme.colorScheme.secondaryContainer
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> accentBackground ?: Color.Transparent
    }
    val sizeBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val rowTextColor = when {
        isSelected && isKeyboardFocused -> MaterialTheme.colorScheme.onPrimaryContainer
        isKeyboardFocused -> MaterialTheme.colorScheme.onTertiaryContainer
        isMultiSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        directoryAccentColor != null -> directoryAccentColor
        fileItem.isDirectory -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val valueLabel = fileItem.valueLabel
    val applicationIcon = rememberApplicationIcon(fileItem)
    val sizeLabel = if (sizeBytes != null && sizeBytes > SIZE_LABEL_MIN_BYTES) {
        formatDirectoryItemSize(sizeBytes)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .drawBehind {
                directoryAccentColor?.let { accent ->
                    drawRect(
                        color = accent,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)
                    )
                }
                if (animatedSizeShare > 0f) {
                    drawRect(
                        color = sizeBarColor,
                        topLeft = Offset(4.dp.toPx(), 0f),
                        size = androidx.compose.ui.geometry.Size(size.width * animatedSizeShare, size.height)
                    )
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var lastTapTime = 0L
                    var pressPosition: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Press -> {
                                val pressed = event.buttons
                                if (pressed.isSecondaryPressed) {
                                    onFocus()
                                    onRightClick()
                                    pressPosition = null
                                } else if (pressed.isTertiaryPressed) {
                                    onFocus()
                                    onMiddleClick()
                                    pressPosition = null
                                } else {
                                    pressPosition = event.changes.firstOrNull()?.position
                                }
                            }
                            PointerEventType.Move -> {
                                if (event.changes.any { it.isConsumed }) {
                                    pressPosition = null
                                    continue
                                }
                                val start = pressPosition ?: continue
                                val position = event.changes.firstOrNull()?.position ?: continue
                                if ((position - start).getDistance() > viewConfiguration.touchSlop) {
                                    // drag belongs to list or column scrolling
                                    pressPosition = null
                                }
                            }
                            PointerEventType.Release -> {
                                if (event.changes.any { it.isConsumed }) {
                                    pressPosition = null
                                    continue
                                }
                                val start = pressPosition ?: continue
                                val position = event.changes.firstOrNull()?.position ?: continue
                                pressPosition = null
                                if ((position - start).getDistance() > viewConfiguration.touchSlop) continue
                                val now = getCurrentTimeMillis()
                                val isDoubleClick = now - lastTapTime < 300L
                                lastTapTime = if (isDoubleClick) 0L else now
                                onFocus()
                                if (isDoubleClick) {
                                    onDoubleClick()
                                } else {
                                    val modifiers = event.keyboardModifiers
                                    onClick(
                                        modifiers.isCtrlPressed || modifiers.isMetaPressed,
                                        modifiers.isShiftPressed
                                    )
                                }
                            }
                            PointerEventType.Exit -> pressPosition = null
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // icon indicator
            if (applicationIcon != null) {
                Image(
                    bitmap = applicationIcon,
                    contentDescription = "Application",
                    modifier = Modifier.padding(end = 8.dp).size(dimensions.iconSize),
                    contentScale = ContentScale.Fit
                )
            } else {
                Icon(
                    imageVector = getFileIcon(fileItem, isEmptyDirectory),
                    contentDescription = if (isEmptyDirectory) "Empty folder" else if (fileItem.isDirectory) "Folder" else "File",
                    modifier = Modifier.padding(end = 8.dp).size(dimensions.iconSize),
                    tint = when {
                        isSelected && isKeyboardFocused -> MaterialTheme.colorScheme.onPrimaryContainer
                        isKeyboardFocused -> MaterialTheme.colorScheme.onTertiaryContainer
                        isMultiSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        directoryAccentColor != null -> directoryAccentColor
                        fileItem.isDirectory -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            if (isPinned) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = "Pinned item",
                    modifier = Modifier.padding(end = 4.dp).size(13.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }

            // file name
            Text(
                text = fileItem.name,
                modifier = if (valueLabel == null && sizeLabel == null && !isPending) {
                    Modifier
                } else {
                    Modifier.weight(1f)
                },
                maxLines = if (valueLabel != null) 1 else Int.MAX_VALUE,
                overflow = if (valueLabel != null) TextOverflow.Ellipsis else TextOverflow.Clip,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
                color = rowTextColor
            )
            if (valueLabel != null) {
                Text(
                    text = valueLabel,
                    modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = dimensions.contentTextSize * 0.85f
                    ),
                    color = rowTextColor.copy(alpha = 0.8f)
                )
            }
            if (isPending) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Temporary item",
                    modifier = Modifier.padding(start = 6.dp).size(14.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            if (sizeLabel != null) {
                Text(
                    text = sizeLabel,
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = dimensions.contentTextSize * 0.85f
                    ),
                    color = rowTextColor.copy(alpha = 0.8f)
                )
            }
            trailingContent()
        }
        if (isSizeLoading) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                trackColor = Color.Transparent
            )
        }
    }
}
