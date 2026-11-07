package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun PreviewNavigationButtons(
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    dimensions: UiDimensions
) {
    WithTooltip("Previous preview") {
        IconButton(
            onClick = onNavigatePrevious,
            enabled = canNavigatePrevious,
            modifier = Modifier.size(dimensions.headerButtonSize)
        ) {
            Icon(
                Icons.Filled.ChevronLeft,
                contentDescription = "Previous preview",
                modifier = Modifier.size(dimensions.headerIconSize)
            )
        }
    }
    WithTooltip("Next preview") {
        IconButton(
            onClick = onNavigateNext,
            enabled = canNavigateNext,
            modifier = Modifier.size(dimensions.headerButtonSize)
        ) {
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = "Next preview",
                modifier = Modifier.size(dimensions.headerIconSize)
            )
        }
    }
}

@Composable
internal fun PreviewExpandButton(
    isExpanded: Boolean,
    onExpandClick: () -> Unit,
    dimensions: UiDimensions
) {
    WithTooltip(if (isExpanded) "Collapse preview" else "Expand preview") {
        IconButton(
            onClick = onExpandClick,
            modifier = Modifier.size(dimensions.headerButtonSize)
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                contentDescription = if (isExpanded) "Collapse preview" else "Expand preview",
                modifier = Modifier.size(dimensions.headerIconSize)
            )
        }
    }
}
