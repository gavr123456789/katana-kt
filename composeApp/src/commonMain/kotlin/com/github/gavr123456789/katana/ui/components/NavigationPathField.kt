package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.github.gavr123456789.katana.NavigationPathSuggestion
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun NavigationPathField(
    displayedPath: String,
    draft: TextFieldValue?,
    hasError: Boolean,
    suggestions: List<NavigationPathSuggestion>,
    focusRequest: Int,
    dimensions: UiDimensions,
    onEdit: () -> Unit,
    onDraftChange: (TextFieldValue) -> Unit,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.headerTextSize)
    if (draft == null) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            WithTooltip("Go to path") {
                Text(
                    text = displayedPath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Edit path", onClick = onEdit),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = textStyle,
                    color = colors.onSurfaceVariant
                )
            }
        }
        return
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequest) { focusRequester.requestFocus() }
    var fieldFocused by remember { mutableStateOf(false) }
    var selectedIndex by remember(draft.text, suggestions) { mutableIntStateOf(-1) }
    var suggestionsDismissed by remember(draft.text, focusRequest) { mutableStateOf(false) }
    val visibleSuggestions = if (fieldFocused && !suggestionsDismissed) suggestions else emptyList()

    fun complete(suggestion: NavigationPathSuggestion) {
        onDraftChange(TextFieldValue(suggestion.path, TextRange(suggestion.path.length)))
        focusRequester.requestFocus()
    }

    Row(
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val canPick = visibleSuggestions.isNotEmpty() &&
                !event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isShiftPressed
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> {
                    val picked = visibleSuggestions.getOrNull(selectedIndex)
                    if (picked != null) complete(picked)
                    onSubmit(picked?.path ?: draft.text)
                }
                Key.Escape -> onCancel()
                Key.DirectionDown -> {
                    if (!canPick) return@onPreviewKeyEvent false
                    selectedIndex = (selectedIndex + 1) % visibleSuggestions.size
                }
                Key.DirectionUp -> {
                    if (!canPick) return@onPreviewKeyEvent false
                    selectedIndex = if (selectedIndex <= 0) visibleSuggestions.lastIndex else selectedIndex - 1
                }
                Key.Tab -> {
                    if (!canPick) return@onPreviewKeyEvent false
                    complete(visibleSuggestions[selectedIndex.coerceAtLeast(0)])
                }
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val fieldWidth = maxWidth
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraSmall,
                color = if (hasError) colors.errorContainer else colors.surface
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { fieldFocused = it.isFocused }
                        .semantics { contentDescription = "Path" }
                        .padding(horizontal = dimensions.rowHorizontalPadding, vertical = dimensions.rowVerticalPadding),
                    singleLine = true,
                    textStyle = textStyle.copy(color = if (hasError) colors.onErrorContainer else colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmit(draft.text) })
                )
            }
            if (visibleSuggestions.isNotEmpty()) {
                Popup(
                    popupPositionProvider = AbovePathField,
                    onDismissRequest = { suggestionsDismissed = true },
                    properties = PopupProperties(focusable = false)
                ) {
                    Surface(
                        modifier = Modifier.width(fieldWidth),
                        shape = MaterialTheme.shapes.extraSmall,
                        color = colors.surfaceContainerHigh,
                        shadowElevation = 4.dp
                    ) {
                        Column(Modifier.padding(vertical = dimensions.rowVerticalPadding)) {
                            visibleSuggestions.forEachIndexed { index, suggestion ->
                                val highlighted = index == selectedIndex
                                Text(
                                    text = suggestion.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (highlighted) colors.secondaryContainer else colors.surfaceContainerHigh)
                                        .clickable { complete(suggestion) }
                                        .semantics { selected = highlighted }
                                        .padding(
                                            horizontal = dimensions.rowHorizontalPadding,
                                            vertical = dimensions.rowVerticalPadding
                                        ),
                                    style = textStyle,
                                    color = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        PreviewHeaderIconButton(
            tooltip = "Go to path",
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "Go to path",
            dimensions = dimensions,
            onClick = { onSubmit(draft.text) }
        )
        PreviewHeaderIconButton(
            tooltip = "Cancel editing",
            icon = Icons.Filled.Close,
            contentDescription = "Cancel editing",
            dimensions = dimensions,
            onClick = onCancel
        )
    }
}

private object AbovePathField : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset = IntOffset(anchorBounds.left, (anchorBounds.top - popupContentSize.height).coerceAtLeast(0))
}
