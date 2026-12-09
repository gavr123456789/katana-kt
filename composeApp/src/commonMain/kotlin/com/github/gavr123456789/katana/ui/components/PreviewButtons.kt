package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun PreviewNavigationButtons(
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    dimensions: UiDimensions
) {
    PreviewHeaderIconButton(
        tooltip = "Previous preview",
        icon = Icons.Filled.ChevronLeft,
        contentDescription = "Previous preview",
        dimensions = dimensions,
        enabled = canNavigatePrevious,
        onClick = onNavigatePrevious
    )
    PreviewHeaderIconButton(
        tooltip = "Next preview",
        icon = Icons.Filled.ChevronRight,
        contentDescription = "Next preview",
        dimensions = dimensions,
        enabled = canNavigateNext,
        onClick = onNavigateNext
    )
}

@Composable
internal fun PreviewExpandButton(
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    dimensions: UiDimensions
) {
    PreviewHeaderIconButton(
        tooltip = if (isExpanded) "Collapse preview" else "Expand preview",
        icon = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
        contentDescription = if (isExpanded) "Collapse preview" else "Expand preview",
        dimensions = dimensions,
        onClick = onExpandClick
    )
}

@Composable
internal fun PreviewHeaderIconButton(
    tooltip: String,
    icon: ImageVector,
    contentDescription: String,
    dimensions: UiDimensions,
    enabled: Boolean = true,
    tint: Color? = null,
    iconSize: Dp? = null,
    buttonSize: Dp? = null,
    onSecondaryClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    WithTooltip(tooltip) {
        // simple box keeps hit area equal to visual size
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(buttonSize ?: dimensions.headerButtonSize)
                .clip(CircleShape)
                .then(
                    if (onSecondaryClick == null) Modifier
                    else Modifier.pointerInput(onSecondaryClick) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    onSecondaryClick.invoke()
                                }
                            }
                        }
                    }
                )
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize ?: dimensions.headerIconSize),
                tint = tint ?: LocalContentColor.current
            )
        }
    }
}

@Composable
internal fun PreviewHeaderTextButton(
    label: String,
    tooltip: String,
    dimensions: UiDimensions,
    active: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.titleSmall,
    onSecondaryClick: (() -> Unit)? = null,
    buttonWidth: Dp = dimensions.headerButtonSize,
    onClick: () -> Unit
) {
    WithTooltip(tooltip) {
        // simple box keeps hit area equal to visual size
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(buttonWidth)
                .height(dimensions.headerButtonSize)
                .clip(CircleShape)
                .then(
                    if (onSecondaryClick == null) Modifier
                    else Modifier.pointerInput(onSecondaryClick) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    event.changes.forEach { it.consume() }
                                    onSecondaryClick.invoke()
                                }
                            }
                        }
                    }
                )
                .clickable(onClick = onClick)
        ) {
            Text(
                text = label,
                style = textStyle.copy(
                    fontSize = dimensions.headerTextSize,
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
