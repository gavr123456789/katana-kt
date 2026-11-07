package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun DirectoryFilterBar(
    visible: Boolean,
    query: String,
    dimensions: UiDimensions,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = tween(180),
            expandFrom = Alignment.Top
        ) + fadeIn(animationSpec = tween(140)),
        exit = shrinkVertically(
            animationSpec = tween(180),
            shrinkTowards = Alignment.Top
        ) + fadeOut(animationSpec = tween(140))
    ) {
        PreviewSearchField(
            value = query,
            onValueChange = { value ->
                onQueryChange(value.filter { !it.isSurrogate() && it.isLetter() })
            },
            onClear = onClear,
            placeholder = "Filter this folder",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensions.rowHorizontalPadding, vertical = 6.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) }
        )
    }
}
