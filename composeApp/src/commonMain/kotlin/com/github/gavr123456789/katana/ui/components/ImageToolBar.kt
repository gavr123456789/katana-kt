package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun ImageToolBar(
    visible: Boolean,
    onExpandClick: () -> Unit
) {
    // Animate height
    val targetHeight = if (visible) 88.dp else 0.dp
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = tween(300)
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(animatedHeight)
            .clip(RectangleShape),
        contentAlignment = Alignment.Center
    ) {
        val buttonCount = 5
        val dividerCount = buttonCount - 1
        val horizontalPadding = 16.dp
        val dividerWidth = 1.dp

        // Calculate button size: (available width - padding - dividers) / button count
        val availableWidth = maxWidth - (horizontalPadding * 2)
        val buttonSize = (availableWidth - (dividerWidth * dividerCount)) / buttonCount
        val barHeight = buttonSize

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Single merged rectangle with all buttons
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.height(barHeight),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rotate Left button
                    ImageToolButton(
                        icon = Icons.Filled.RotateLeft,
                        onClick = { /* Stub - do nothing */ },
                        buttonSize = buttonSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Rotate Right button
                    ImageToolButton(
                        icon = Icons.Filled.RotateRight,
                        onClick = { /* Stub - do nothing */ },
                        buttonSize = buttonSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Crop button
                    ImageToolButton(
                        icon = Icons.Filled.Crop,
                        onClick = { /* Stub - do nothing */ },
                        buttonSize = buttonSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Stretch/Fullscreen button
                    ImageToolButton(
                        icon = Icons.Filled.Fullscreen,
                        onClick = { /* Stub - do nothing */ },
                        buttonSize = buttonSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Expand/Collapse button
                    ImageToolButton(
                        icon = Icons.Filled.OpenInFull,
                        onClick = onExpandClick,
                        buttonSize = buttonSize
                    )
                }
            }
        }
    }
}

@Composable
fun ImageToolButton(
    icon: ImageVector,
    onClick: () -> Unit,
    buttonSize: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(RectangleShape)
            .background(Color.Transparent)
            .combinedClickable(
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
