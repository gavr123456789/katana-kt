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
import com.github.gavr123456789.katana.models.SortOrder
import com.github.gavr123456789.katana.models.SortType
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
fun SortBar(
    visible: Boolean,
    currentSortType: SortType,
    currentSortOrder: SortOrder,
    dimensions: UiDimensions,
    onSortChange: (SortType) -> Unit
) {
    // Animate height
    val barHeightLimit = dimensions.sortBarHeight / 1.5f
    val targetHeight = if (visible) barHeightLimit else 0.dp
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
        val buttonCount = 4
        val dividerCount = buttonCount - 1
        val horizontalPadding = dimensions.rowHorizontalPadding
        val dividerWidth = 1.dp

        // Calculate button size: (available width - padding - dividers) / button count
        val availableWidth = maxWidth - (horizontalPadding * 2)
        val buttonSize = (availableWidth - (dividerWidth * dividerCount)) / buttonCount
        val barHeight = minOf(buttonSize, barHeightLimit)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontalPadding),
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
                    // Name button
                    SortButton(
                        icon = Icons.Filled.SortByAlpha,
                        sortType = SortType.NAME,
                        currentSortType = currentSortType,
                        currentSortOrder = currentSortOrder,
                        onClick = { onSortChange(SortType.NAME) },
                        tooltip = sortTooltip(SortType.NAME, currentSortType, currentSortOrder),
                        buttonWidth = buttonSize,
                        buttonHeight = barHeight,
                        iconSize = dimensions.sortBarIconSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Type button
                    SortButton(
                        icon = Icons.Filled.Description,
                        sortType = SortType.TYPE,
                        currentSortType = currentSortType,
                        currentSortOrder = currentSortOrder,
                        onClick = { onSortChange(SortType.TYPE) },
                        tooltip = sortTooltip(SortType.TYPE, currentSortType, currentSortOrder),
                        buttonWidth = buttonSize,
                        buttonHeight = barHeight,
                        iconSize = dimensions.sortBarIconSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Date button
                    SortButton(
                        icon = Icons.Filled.DateRange,
                        sortType = SortType.DATE,
                        currentSortType = currentSortType,
                        currentSortOrder = currentSortOrder,
                        onClick = { onSortChange(SortType.DATE) },
                        tooltip = sortTooltip(SortType.DATE, currentSortType, currentSortOrder),
                        buttonWidth = buttonSize,
                        buttonHeight = barHeight,
                        iconSize = dimensions.sortBarIconSize
                    )

                    // Divider
                    VerticalDivider(modifier = Modifier.fillMaxHeight())

                    // Size button
                    SortButton(
                        icon = Icons.Filled.Scale,
                        sortType = SortType.SIZE,
                        currentSortType = currentSortType,
                        currentSortOrder = currentSortOrder,
                        onClick = { onSortChange(SortType.SIZE) },
                        tooltip = sortTooltip(SortType.SIZE, currentSortType, currentSortOrder),
                        buttonWidth = buttonSize,
                        buttonHeight = barHeight,
                        iconSize = dimensions.sortBarIconSize
                    )
                }
            }
        }
    }
}

@Composable
fun SortButton(
    icon: ImageVector,
    sortType: SortType,
    currentSortType: SortType,
    currentSortOrder: SortOrder,
    onClick: () -> Unit,
    tooltip: String,
    buttonWidth: androidx.compose.ui.unit.Dp,
    buttonHeight: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp
) {
    // stacked icons only fit square buttons
    val isStacked = buttonHeight >= buttonWidth
    val isActive = currentSortType == sortType && currentSortOrder != SortOrder.NONE
    val backgroundColor = when {
        isActive && currentSortOrder == SortOrder.ASCENDING -> MaterialTheme.colorScheme.primary
        isActive && currentSortOrder == SortOrder.DESCENDING -> MaterialTheme.colorScheme.tertiary
        else -> Color.Transparent
    }

    val arrowIcon = when {
        isActive && currentSortOrder == SortOrder.ASCENDING -> Icons.Filled.ArrowUpward
        isActive && currentSortOrder == SortOrder.DESCENDING -> Icons.Filled.ArrowDownward
        else -> null
    }

    WithTooltip(tooltip) {
        Box(
            modifier = Modifier
                .size(width = buttonWidth, height = buttonHeight)
                .background(backgroundColor)
                .combinedClickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            val buttonIcons: @Composable () -> Unit = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
                if (arrowIcon != null) {
                    Icon(
                        imageVector = arrowIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = if (isStacked) 0.dp else 6.dp)
                            .size(iconSize * 0.7f),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            if (isStacked) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    buttonIcons()
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    buttonIcons()
                }
            }
        }
    }
}

private fun sortTooltip(sortType: SortType, currentSortType: SortType, currentSortOrder: SortOrder): String {
    val label = when (sortType) {
        SortType.NAME -> "name"
        SortType.TYPE -> "type"
        SortType.DATE -> "date modified"
        SortType.SIZE -> "size"
    }
    val currentOrder = when {
        currentSortType != sortType || currentSortOrder == SortOrder.NONE -> null
        currentSortOrder == SortOrder.ASCENDING -> "ascending"
        else -> "descending"
    }
    return if (currentOrder == null) "Sort by $label" else "Sort by $label · currently $currentOrder"
}
