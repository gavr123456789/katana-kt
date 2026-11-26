package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.models.PreviewColumnKeyboardCommand
import com.github.gavr123456789.katana.models.previewColumnKeyboardCommand
import com.github.gavr123456789.katana.utils.FileTypeRegistry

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
    keyboardShortcutsEnabled: Boolean,
    readImageBytes: (String) -> ByteArray? = { null }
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

    var iconImageBitmap by remember(imagePath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(imagePath, readImageBytes) {
        val extension = FileTypeRegistry.extension(imagePath)
        if (extension != "ico") {
            iconImageBitmap = null
            return@LaunchedEffect
        }
        val bytes = readImageBytes(imagePath)
        iconImageBitmap = bytes?.let { withContext(Dispatchers.IO) { decodeIconImageBitmap(it) } }
    }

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
    val imageAspectRatio = remember(imagePainterState, iconImageBitmap) {
        val icon = iconImageBitmap
        if (icon != null && icon.width > 0 && icon.height > 0) {
            icon.width.toFloat() / icon.height.toFloat()
        } else {
            val intrinsicSize = imagePainter.intrinsicSize
            if (intrinsicSize.width.isFinite() && intrinsicSize.height.isFinite() &&
                intrinsicSize.width > 0f && intrinsicSize.height > 0f
            ) {
                intrinsicSize.width / intrinsicSize.height
            } else {
                1f
            }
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

    PreviewColumnShell(
        shape = shape,
        focusRequester = focusRequester,
        onPreviewKeyEvent = onPreviewKeyEvent
    ) {
        Column {
            // Column header with file name
            PreviewNavHeaderSurface(
                path = imagePath,
                treeIndex = treeIndex,
                onTreeDragChanged = onTreeDragChanged,
                isTargetSelected = isTargetSelected,
                dimensions = dimensions,
                focusRequester = focusRequester,
                canNavigatePrevious = canNavigatePrevious,
                canNavigateNext = canNavigateNext,
                onNavigatePrevious = onNavigatePrevious,
                onNavigateNext = onNavigateNext,
                onHeaderClick = onHeaderClick,
                onHeaderRightClick = onHeaderRightClick,
                titleText = fileName,
                isExpanded = isExpanded,
                onExpandClick = onExpandClick
            ) {}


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
                    val iconBitmap = iconImageBitmap
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = fileName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(imageAspectRatio),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Image(
                            painter = imagePainter,
                            contentDescription = fileName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(imageAspectRatio),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(imagePadding),
                    contentAlignment = Alignment.Center
                ) {
                    val iconBitmap = iconImageBitmap
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = fileName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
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
}

internal expect fun decodeIconImageBitmap(bytes: ByteArray): ImageBitmap?
