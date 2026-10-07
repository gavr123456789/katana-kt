package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.gavr123456789.katana.utils.MarkdownBlock
import com.github.gavr123456789.katana.utils.MarkdownInlinePart
import com.github.gavr123456789.katana.utils.MarkdownListItem
import com.github.gavr123456789.katana.utils.parseMarkdownDocument
import com.github.gavr123456789.katana.utils.parseMarkdownInlineParts
import com.github.gavr123456789.katana.utils.renderMarkdownInline
import com.github.gavr123456789.katana.utils.renderMarkdownInlineLink

@Composable
fun MarkdownDocumentPreview(
    source: String,
    documentPath: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium
) {
    val blocks = remember(source) { parseMarkdownDocument(source) }
    val imageContext = LocalPlatformContext.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val size = (24 - (block.level - 1) * 2).sp
                    MarkdownInlineText(
                        value = block.text,
                        documentPath = documentPath,
                        modifier = Modifier.fillMaxWidth(),
                        style = textStyle.copy(fontSize = size, fontWeight = FontWeight.Bold)
                    )
                }
                is MarkdownBlock.Paragraph -> MarkdownInlineText(
                    value = block.text,
                    documentPath = documentPath,
                    modifier = Modifier.fillMaxWidth(),
                    style = textStyle
                )
                is MarkdownBlock.Code -> Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = block.text,
                        modifier = Modifier.padding(8.dp),
                        style = textStyle.copy(fontFamily = FontFamily.Monospace)
                    )
                }
                is MarkdownBlock.Quote -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .heightIn(min = 24.dp)
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                    MarkdownInlineText(
                        value = block.text,
                        documentPath = documentPath,
                        modifier = Modifier.weight(1f),
                        style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
                MarkdownBlock.HorizontalRule -> HorizontalDivider()
                is MarkdownBlock.Image -> {
                    val sourcePath = resolveLocalMarkdownImage(documentPath, block.source)
                    if (sourcePath != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(imageContext)
                                .data(sourcePath)
                                .crossfade(true)
                                .build(),
                            contentDescription = block.alt,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                        )
                    } else if (block.source.startsWith("https://", ignoreCase = true) ||
                        block.source.startsWith("http://", ignoreCase = true)
                    ) {
                        val label = block.alt.ifBlank { "Open image" }
                        Text(
                            text = renderMarkdownInlineLink(label, block.source),
                            modifier = Modifier.fillMaxWidth(),
                            style = textStyle
                        )
                    } else {
                        Text(
                            text = block.alt.ifBlank { "Image unavailable: " + block.source },
                            style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }
                }
                is MarkdownBlock.Table -> MarkdownTable(
                    headers = block.headers,
                    rows = block.rows,
                    documentPath = documentPath,
                    style = textStyle
                )
                is MarkdownBlock.ListBlock -> MarkdownList(
                    items = block.items,
                    depth = 0,
                    documentPath = documentPath,
                    style = textStyle
                )
            }
        }
    }
}

@Composable
private fun MarkdownList(
    items: List<MarkdownListItem>,
    depth: Int,
    documentPath: String,
    style: TextStyle
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = (depth * 14).dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = item.marker,
                    modifier = Modifier.width(28.dp),
                    style = style
                )
                MarkdownInlineText(
                    value = item.text,
                    documentPath = documentPath,
                    modifier = Modifier.weight(1f),
                    style = style
                )
            }
            item.nestedLists.forEach { nested ->
                MarkdownList(
                    items = nested.items,
                    depth = depth + 1,
                    documentPath = documentPath,
                    style = style
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    documentPath: String,
    style: TextStyle
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth()) {
        (listOf(headers) + rows).forEachIndexed { rowIndex, cells ->
            Row(Modifier.fillMaxWidth()) {
                headers.indices.forEach { cellIndex ->
                    val cellText = cells.getOrElse(cellIndex) { "" }
                    val isHeader = rowIndex == 0
                    Box(
                        Modifier
                            .weight(1f)
                            .border(1.dp, borderColor)
                            .background(
                                if (isHeader) MaterialTheme.colorScheme.surfaceVariant
                                else Color.Transparent
                            )
                            .padding(6.dp)
                    ) {
                        MarkdownInlineText(
                            value = cellText,
                            documentPath = documentPath,
                            modifier = Modifier.fillMaxWidth(),
                            style = if (isHeader) style.copy(fontWeight = FontWeight.Bold) else style
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownInlineText(
    value: String,
    documentPath: String,
    modifier: Modifier,
    style: TextStyle
) {
    val imageContext = LocalPlatformContext.current
    val parts = remember(value) { parseMarkdownInlineParts(value) }
    val inlineContent = mutableMapOf<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            when (part) {
                is MarkdownInlinePart.Text -> append(renderMarkdownInline(part.value))
                is MarkdownInlinePart.ImageReference -> {
                    val remote = isRemoteMarkdownUrl(part.source)
                    val imagePath = if (remote) null else resolveLocalMarkdownImage(documentPath, part.source)
                    when {
                        remote -> append(
                            renderMarkdownInlineLink(
                                label = part.alt.ifBlank { part.source },
                                url = part.source
                            )
                        )
                        imagePath != null -> {
                            val key = "markdown-inline-image-$index"
                            appendInlineContent(key, part.alt.ifBlank { "[image]" })
                            inlineContent[key] = InlineTextContent(
                                placeholder = Placeholder(
                                    width = 120.sp,
                                    height = 80.sp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                )
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(imageContext)
                                        .data(imagePath)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = part.alt,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        else -> withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                            append(part.alt.ifBlank { "Image unavailable: ${part.source}" })
                        }
                    }
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        inlineContent = inlineContent
    )
}

private fun isRemoteMarkdownUrl(source: String): Boolean =
    source.startsWith("https://", ignoreCase = true) ||
        source.startsWith("http://", ignoreCase = true)

private fun resolveLocalMarkdownImage(documentPath: String, source: String): String? {
    val imageSource = source.trim()
    if (imageSource.isEmpty()) return null
    if (imageSource.startsWith("http://", ignoreCase = true) ||
        imageSource.startsWith("https://", ignoreCase = true)
    ) return null
    if (imageSource.startsWith("file://", ignoreCase = true)) return imageSource
    if (imageSource.startsWith('/')) return imageSource
    if (
        imageSource.length > 2 &&
        imageSource[1] == ':' &&
        (imageSource[2] == '/' || imageSource[2] == '\\')
    ) return imageSource

    val normalizedDocumentPath = documentPath.replace('\\', '/')
    val separator = normalizedDocumentPath.lastIndexOf('/')
    val parentPath = when {
        separator < 0 -> ""
        separator == 0 -> "/"
        else -> normalizedDocumentPath.substring(0, separator)
    }
    return if (parentPath.isEmpty()) imageSource else parentPath.trimEnd('/') + "/" + imageSource
}
