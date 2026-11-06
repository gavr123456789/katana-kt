package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import kotlinx.coroutines.launch

import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand

@Composable
fun ImagePreviewColumn(
    imagePath: String,
    fileName: String,
    preloadImagePaths: List<String>,
    isToolBarVisible: Boolean,
    isExpanded: Boolean,
    isTargetSelected: Boolean,
    dimensions: UiDimensions,
    shape: Shape,
    treeIndex: Int,
    onTreeDragChanged: (Int, Float, Boolean) -> Unit,
    onHeaderClick: () -> Unit,
    onHeaderRightClick: () -> Unit,
    canNavigatePrevious: Boolean,
    canNavigateNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    shouldRequestKeyboardFocus: Boolean,
    onKeyboardFocusRequestConsumed: () -> Unit,
    onExpandClick: () -> Unit,
    onCloseRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    keyboardShortcutsEnabled: Boolean
) {
    val focusRequester = remember(imagePath) { FocusRequester() }
    val imageScrollState = remember(imagePath) { ScrollState(0) }
    val coroutineScope = rememberCoroutineScope()
    val imageScrollStepPx = with(LocalDensity.current) { 240.dp.toPx() }
    val platformContext = LocalPlatformContext.current
    val imageLoader = remember(platformContext) { SingletonImageLoader.get(platformContext) }
    val imageRequest = remember(imagePath, isExpanded, platformContext) {
        ImageRequest.Builder(platformContext)
            .data(imagePath)
            .apply {
                if (isExpanded) size(Size.ORIGINAL)
            }
            .crossfade(true)
            .build()
    }
    val imagePainter = rememberAsyncImagePainter(model = imageRequest, imageLoader = imageLoader)
    val imagePainterState by imagePainter.state.collectAsState()

    LaunchedEffect(imagePath, preloadImagePaths, imageLoader) {
        preloadImagePaths.asSequence()
            .filter { it != imagePath }
            .take(2)
            .forEach { path ->
                imageLoader.enqueue(
                    ImageRequest.Builder(platformContext)
                        .data(path)
                        .size(Size.ORIGINAL)
                        .build()
                )
            }
    }
    val imageAspectRatio = remember(imagePainterState) {
        val intrinsicSize = imagePainter.intrinsicSize
        if (intrinsicSize.width.isFinite() && intrinsicSize.height.isFinite() &&
            intrinsicSize.width > 0f && intrinsicSize.height > 0f
        ) {
            intrinsicSize.width / intrinsicSize.height
        } else {
            1f
        }
    }

    LaunchedEffect(imagePath, shouldRequestKeyboardFocus) {
        if (shouldRequestKeyboardFocus) {
            focusRequester.requestFocus()
            onKeyboardFocusRequestConsumed()
        }
    }

    val onPreviewKeyEvent: (KeyEvent) -> Boolean = { event ->
        if (event.type != KeyEventType.KeyDown || !keyboardShortcutsEnabled) {
            false
        } else if (event.key == Key.Delete || event.key == Key.Backspace) {
            onDeleteRequest()
            true
        } else if (isExpanded && (event.key == Key.DirectionUp || event.key == Key.DirectionDown)) {
            val direction = if (event.key == Key.DirectionUp) -1 else 1
            coroutineScope.launch {
                val target = (imageScrollState.value + direction * imageScrollStepPx)
                    .toInt()
                    .coerceIn(0, imageScrollState.maxValue)
                imageScrollState.animateScrollTo(target)
            }
            true
        } else {
            when (previewColumnKeyboardCommand(
                key = event.key,
                shiftPressed = event.isShiftPressed,
                ctrlPressed = event.isCtrlPressed,
                metaPressed = event.isMetaPressed,
                altPressed = event.isAltPressed,
                isAudioPreview = false
            )) {
                PreviewColumnKeyboardCommand.PREVIOUS -> {
                    if (canNavigatePrevious) onNavigatePrevious()
                    true
                }
                PreviewColumnKeyboardCommand.NEXT -> {
                    if (canNavigateNext) onNavigateNext()
                    true
                }
                PreviewColumnKeyboardCommand.CLOSE -> {
                    onCloseRequest()
                    true
                }
                PreviewColumnKeyboardCommand.TOGGLE_EXPANSION -> {
                    onExpandClick()
                    true
                }
                else -> false
            }
        }
    }

    // The expanded image uses the full available width; the compact preview keeps breathing room.
    val imagePadding by animateDpAsState(
        targetValue = if (isExpanded) 0.dp else 16.dp,
        animationSpec = tween(300)
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent(onPreviewKeyEvent)
            .focusable(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            // Column header with file name
            Surface(
                modifier = Modifier.fillMaxWidth().treeHeaderReorderDrag(treeIndex, onTreeDragChanged),
                color = if (isTargetSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (isTargetSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = dimensions.scrollbarClearance),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(imagePath) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press) {
                                            focusRequester.requestFocus()
                                            val pressed = event.buttons
                                            if (pressed.isSecondaryPressed) {
                                                onHeaderRightClick()
                                            } else if (pressed.isPrimaryPressed) {
                                                onHeaderClick()
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = fileName,
                            modifier = Modifier.padding(
                                horizontal = dimensions.rowHorizontalPadding,
                                vertical = dimensions.rowVerticalPadding
                            ),
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize),
                            maxLines = 1
                        )
                    }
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
            }

            HorizontalDivider()

            // Image Tool Bar
            ImageToolBar(
                visible = isToolBarVisible
            )

            // Expanded images keep their aspect ratio and scroll vertically when taller than the viewport.
            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(imageScrollState)
                ) {
                    Image(
                        painter = imagePainter,
                        contentDescription = fileName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(imageAspectRatio),
                        contentScale = ContentScale.Fit
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(imagePadding),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = imagePainter,
                        contentDescription = fileName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}
