package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.ColumnType
import com.github.gavr123456789.katana.models.FinderState
import com.github.gavr123456789.katana.models.NavigationColumnIdentity
import com.github.gavr123456789.katana.models.columnStableKey
import com.github.gavr123456789.katana.navigationColumnWidthKey
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.getFileName

private val minimapBlockShape = RoundedCornerShape(3.dp)

@Composable
fun StateMinimap(
    state: FinderState,
    activePath: String,
    focusedTreeId: Long?,
    selectedTargetColumnIdentity: NavigationColumnIdentity?,
    expandedPreviewIdentity: NavigationColumnIdentity?,
    columnWidthOverrides: Map<String, Float>,
    expandedWidthUnit: Float?,
    dimensions: UiDimensions,
    onColumnClick: (NavigationColumnIdentity) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .padding(horizontal = dimensions.rowHorizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        val treeGap = 7.dp
        val columnGap = 2.dp
        val treeCount = state.navigationTrees.size
        val totalColumnCount = state.columns.size
        val totalGaps = (treeGap * (treeCount - 1).coerceAtLeast(0)) +
            (columnGap * (totalColumnCount - treeCount).coerceAtLeast(0))
        val usableWidth = (maxWidth - totalGaps).coerceAtLeast(0.dp)
        val totalWeight = state.navigationTrees.sumOf { tree ->
            tree.columns.sumOf { column ->
                val identity = NavigationColumnIdentity(tree.id, columnStableKey(column))
                val override = columnWidthOverrides[navigationColumnWidthKey(identity)]
                minimapWeight(
                    column,
                    override,
                    dimensions.columnWidth.value,
                    if (expandedPreviewIdentity == identity) expandedWidthUnit else null
                ).toDouble()
            }
        }

        val unitWidth = if (totalWeight <= 0.0) 0.dp else {
            minOf(12.dp, usableWidth / totalWeight.toFloat())
        }

        // full strip height stays clickable
        Row(
            modifier = Modifier.fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(treeGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.navigationTrees.forEachIndexed { treeIndex, tree ->
                val isFocusedTree = focusedTreeId == tree.id
                Row(
                    horizontalArrangement = Arrangement.spacedBy(columnGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tree.columns.forEachIndexed { localIndex, column ->
                        val identity = NavigationColumnIdentity(tree.id, columnStableKey(column))
                        val widthOverride = columnWidthOverrides[navigationColumnWidthKey(identity)]
                        MinimapBlock(
                            column = column,
                            isActive = column is ColumnType.Directory && column.path == activePath,
                            isTarget = selectedTargetColumnIdentity == identity,
                            isExpanded = expandedPreviewIdentity == identity,
                            isFocusedTree = isFocusedTree,
                            width = (
                                unitWidth * minimapWeight(
                                    column,
                                    widthOverride,
                                    dimensions.columnWidth.value
                                )
                                ).coerceAtLeast(3.dp),
                            onClick = { onColumnClick(identity) }
                        )
                    }
                }
            }
        }
    }
}

private fun expandedPreviewIdentityMarker(column: ColumnType): Boolean = when (column) {
    is ColumnType.ImagePreview -> true
    is ColumnType.AudioPreview -> true
    is ColumnType.VideoPreview -> true
    is ColumnType.TextEditor -> true
    is ColumnType.PdfPreview -> true
    is ColumnType.EpubPreview -> true
    is ColumnType.SqlitePreview -> true
    is ColumnType.StructuredPreview -> true
    is ColumnType.NotesPreview -> true
    else -> false
}

private fun minimapIcon(column: ColumnType): ImageVector? = when (column) {
    is ColumnType.ImagePreview -> Icons.Filled.Image
    is ColumnType.AudioPreview -> Icons.Filled.AudioFile
    is ColumnType.VideoPreview -> Icons.Filled.VideoFile
    is ColumnType.TextEditor -> Icons.Filled.TextSnippet
    is ColumnType.PdfPreview -> Icons.Filled.PictureAsPdf
    is ColumnType.EpubPreview -> Icons.Filled.LocalLibrary
    is ColumnType.SqlitePreview -> Icons.Filled.Storage
    is ColumnType.StructuredPreview -> Icons.Filled.Code
    is ColumnType.NotesPreview -> Icons.AutoMirrored.Filled.StickyNote2
    is ColumnType.Terminal -> Icons.Filled.Terminal
    else -> null
}

private fun minimapWeight(
    column: ColumnType,
    widthOverrideDp: Float?,
    normalColumnWidthDp: Float,
    expandedWidthUnit: Float? = null
): Float {
    if (expandedPreviewIdentityMarker(column) && expandedWidthUnit?.isFinite() == true && expandedWidthUnit > 0f) {
        return expandedWidthUnit
    }

    widthOverrideDp
        ?.takeIf { it.isFinite() && it > 0f && normalColumnWidthDp > 0f }
        ?.let { return (it / normalColumnWidthDp).coerceAtLeast(0.5f) }

    return when (column) {
        is ColumnType.ImagePreview -> 1.6f
        is ColumnType.AudioPreview -> 1.6f
        is ColumnType.VideoPreview -> 1.6f
        is ColumnType.TextEditor -> 1.6f
        is ColumnType.PdfPreview -> 1.6f
        is ColumnType.EpubPreview -> 1.6f
        is ColumnType.SqlitePreview -> 1.6f
        is ColumnType.NotesPreview -> 2.5f
        else -> 1.0f
    }
}

@Composable
private fun MinimapBlock(
    column: ColumnType,
    isActive: Boolean,
    isTarget: Boolean,
    isExpanded: Boolean,
    isFocusedTree: Boolean,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val baseColor = when (column) {
        is ColumnType.Directory -> MaterialTheme.colorScheme.primary
        is ColumnType.Terminal -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val color = when {
        isActive -> baseColor.copy(alpha = 0.60f)
        isExpanded -> baseColor.copy(alpha = 0.48f)
        isTarget -> baseColor.copy(alpha = 0.48f)
        else -> baseColor.copy(alpha = 0.24f)
    }
    val outlineColor = when {
        isTarget -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isFocusedTree -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    val tooltip = getFileName(column.path)
    WithTooltip(text = tooltip) {
        // hit area covers whole strip height
        Box(
            modifier = Modifier
                .width(width)
                .fillMaxHeight()
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(width)
                    .height(if (isExpanded) 14.dp else 10.dp)
                    .clip(minimapBlockShape)
                    .background(color)
                    .border(width = 1.dp, color = outlineColor, shape = minimapBlockShape),
                contentAlignment = Alignment.Center
            ) {
                val icon = minimapIcon(column)
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(7.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}
