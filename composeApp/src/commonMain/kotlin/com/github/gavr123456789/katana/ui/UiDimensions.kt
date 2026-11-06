package com.github.gavr123456789.katana.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class UiDimensions(
    val columnWidth: Dp,
    val containerPadding: Dp,
    val columnPadding: Dp,
    val rowVerticalPadding: Dp,
    val rowHorizontalPadding: Dp,
    val iconSize: Dp,
    val headerIconSize: Dp,
    val headerButtonSize: Dp,
    val headerTextSize: TextUnit,
    val contentTextSize: TextUnit,
    val labelTextSize: TextUnit,
    val sortBarHeight: Dp,
    val sortBarIconSize: Dp,
    val scrollbarClearance: Dp
)

val SmallDimensions = UiDimensions(
    columnWidth = 210.dp,
    containerPadding = 4.dp,
    columnPadding = 4.dp,
    rowVerticalPadding = 4.dp,
    rowHorizontalPadding = 8.dp,
    iconSize = 16.dp,
    headerIconSize = 14.dp,
    headerButtonSize = 20.dp,
    headerTextSize = 12.sp,
    contentTextSize = 12.sp,
    labelTextSize = 10.sp,
    sortBarHeight = 68.dp,
    sortBarIconSize = 16.dp,
    scrollbarClearance = 6.dp
)

val NormalDimensions = UiDimensions(
    columnWidth = 250.dp,
    containerPadding = 8.dp,
    columnPadding = 8.dp, // Was 4 in variable but maybe not used effectively or I missed it. I'll stick to conservative.
    rowVerticalPadding = 8.dp,
    rowHorizontalPadding = 12.dp,
    iconSize = 20.dp,
    headerIconSize = 16.dp,
    headerButtonSize = 24.dp,
    headerTextSize = 14.sp, // Material Typography.titleSmall default is usually 14sp
    contentTextSize = 14.sp, // Material Typography.bodyMedium default is usually 14sp
    labelTextSize = 11.sp,  // Material Typography.labelMedium default is usually 12sp or 11sp
    sortBarHeight = 88.dp,
    sortBarIconSize = 24.dp,
    scrollbarClearance = 6.dp
)

fun getDimensions(size: Int): UiDimensions {
    return if (size == 1) SmallDimensions else NormalDimensions
}
