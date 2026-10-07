package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.FileTypeRegistry
import com.github.gavr123456789.katana.utils.getFileIcon
import com.github.gavr123456789.katana.utils.getFileName
import com.github.gavr123456789.katana.utils.isAudioFile
import com.github.gavr123456789.katana.utils.isImageFile
import com.github.gavr123456789.katana.utils.isTextFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_KEYBOARD_TEXT_PREVIEW_BYTES = 1024L * 1024L

private data class LoadedTextPreview(
    val path: String,
    val content: String? = null,
    val message: String? = null
)

/** Read-only peek shown while keyboard focus remains on a file in its directory column. */
@Composable
fun KeyboardFilePreviewColumn(
    item: FileSystemItem,
    sourceColumnIndex: Int,
    fileSystemProvider: FileSystemProvider,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val isText = isTextFile(item)
    var loadedText by remember(sourceColumnIndex) { mutableStateOf<LoadedTextPreview?>(null) }

    LaunchedEffect(sourceColumnIndex, item.path, item.size, isText) {
        if (!isText) return@LaunchedEffect
        loadedText = if (item.size > MAX_KEYBOARD_TEXT_PREVIEW_BYTES) {
            LoadedTextPreview(item.path, message = "File is too large to preview")
        } else {
            val content = withContext(Dispatchers.Default) { fileSystemProvider.readText(item.path) }
            LoadedTextPreview(item.path, content = content)
        }
    }

    val retainedText = loadedText?.takeIf { it.path != item.path }
    val displayPath = if (isText && retainedText != null) retainedText.path else item.path
    val displayName = getFileName(displayPath)
    val textForDisplay = if (isText) retainedText ?: loadedText?.takeIf { it.path == item.path } else null

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = shape
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    horizontal = dimensions.rowHorizontalPadding,
                    vertical = dimensions.rowVerticalPadding
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                )
            }
            HorizontalDivider()
            when {
                isImageFile(item) -> {
                    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalPlatformContext.current)
                                .data(item.path)
                                .crossfade(true)
                                .build(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                isText -> {
                    when {
                        textForDisplay?.message != null -> PreviewMessage(textForDisplay.message)
                        textForDisplay?.content != null -> {
                            val content = textForDisplay.content
                            val contentModifier = Modifier.fillMaxWidth().padding(12.dp)
                            val contentStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            val isMarkdown = FileTypeRegistry.isMarkdown(displayPath)
                            SelectionContainer(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            ) {
                                if (isMarkdown) {
                                    MarkdownDocumentPreview(
                                        source = content,
                                        documentPath = displayPath,
                                        modifier = contentModifier,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )
                                } else {
                                    Text(
                                        text = content,
                                        modifier = contentModifier,
                                        style = contentStyle
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = getFileIcon(item),
                            contentDescription = if (isAudioFile(item)) "Audio file" else "File",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = if (isAudioFile(item)) "Audio file" else "No content preview",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.size.toString() + " bytes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
