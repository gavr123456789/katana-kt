package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.gavr123456789.katana.utils.markdownTaskLineIndex
import com.mikepenz.markdown.compose.components.MarkdownComponentModel
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.rememberMarkdownState
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

@Composable
fun MarkdownDocumentPreview(
    source: String,
    documentPath: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    onToggleTask: ((lineIndex: Int) -> Unit)? = null
) {
    val markdownState = rememberMarkdownState(source, retainState = true)
    val referenceLinks = remember(source) { buildMarkdownReferenceLinks(source) }
    val imageContext = LocalPlatformContext.current

    Markdown(
        markdownState = markdownState,
        colors = markdownColor(text = MaterialTheme.colorScheme.onSurface),
        typography = markdownTypography(
            h1 = MaterialTheme.typography.headlineLarge,
            h2 = MaterialTheme.typography.headlineMedium,
            h3 = MaterialTheme.typography.headlineSmall,
            h4 = MaterialTheme.typography.titleLarge,
            h5 = MaterialTheme.typography.titleMedium,
            h6 = MaterialTheme.typography.titleSmall,
            text = textStyle,
            code = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            inlineCode = textStyle.copy(fontFamily = FontFamily.Monospace),
            quote = textStyle.copy(fontStyle = FontStyle.Italic),
            paragraph = textStyle,
            ordered = textStyle,
            bullet = textStyle,
            list = textStyle,
            textLink = TextLinkStyles(
                style = SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline
                )
            ),
            table = textStyle
        ),
        modifier = modifier.fillMaxWidth(),
        annotator = markdownAnnotator { content, node ->
            val destination = markdownLinkDestination(node, content, referenceLinks)
            if (destination != null && !isHttpMarkdownUrl(destination)) {
                append(markdownLinkLabel(node, content))
                true
            } else {
                false
            }
        },
        components = markdownComponents(
            image = { model ->
                MarkdownPreviewImage(
                    model = model,
                    documentPath = documentPath,
                    imageContext = imageContext,
                    referenceLinks = referenceLinks
                )
            },
            inlineImage = { model ->
                MarkdownPreviewImage(
                    model = model,
                    documentPath = documentPath,
                    imageContext = imageContext,
                    referenceLinks = referenceLinks,
                    inline = true
                )
            },
            checkbox = { model ->
                val markerOffset = model.node.startOffset
                val markerText = model.content
                    .substring(markerOffset, (markerOffset + 3).coerceAtMost(model.content.length))
                val checked = markerText == "[x]" || markerText == "[X]"
                val lineIndex = markdownTaskLineIndex(model.content, markerOffset)
                Checkbox(
                    checked = checked,
                    onCheckedChange = if (onToggleTask != null && lineIndex >= 0) {
                        { _ -> onToggleTask(lineIndex) }
                    } else {
                        null
                    },
                    enabled = onToggleTask != null && lineIndex >= 0,
                    modifier = Modifier.semantics {
                        role = Role.Checkbox
                        stateDescription = if (checked) "Checked" else "Unchecked"
                    }
                )
            }
        )
    )
}

@Composable
private fun MarkdownPreviewImage(
    model: MarkdownComponentModel,
    documentPath: String,
    imageContext: coil3.PlatformContext,
    referenceLinks: Map<String, String>,
    inline: Boolean = false
) {
    val destination = findAstChild(model.node, MarkdownElementTypes.LINK_DESTINATION)
        ?.getTextInNode(model.content)?.toString()?.trim()
        ?: referenceDestination(model.node, model.content, referenceLinks)
        ?: model.content.takeIf { inline }?.trim().takeIf { it?.isNotEmpty() == true }
    val alt = findAstChild(model.node, MarkdownElementTypes.LINK_TEXT)
        ?.getTextInNode(model.content)?.toString()?.trim('[', ']')?.trim()

    val imagePath = when {
        destination == null -> null
        isHttpMarkdownUrl(destination) -> destination
        destination.startsWith("file://", ignoreCase = true) -> destination
        else -> resolveLocalMarkdownImage(documentPath, destination)
    }

    if (imagePath != null) {
        AsyncImage(
            model = ImageRequest.Builder(imageContext)
                .data(imagePath)
                .crossfade(true)
                .build(),
            contentDescription = alt,
            contentScale = ContentScale.Fit,
            alignment = Alignment.TopStart,
            modifier = if (inline) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            }
        )
    } else {
        Box(Modifier.fillMaxWidth()) {
            Text(
                text = alt ?: "Image unavailable: ${destination ?: model.content}",
                style = model.typography.text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
    }
}

private fun markdownLinkDestination(
    node: ASTNode,
    content: String,
    referenceLinks: Map<String, String>
): String? = when (node.type) {
    MarkdownElementTypes.INLINE_LINK ->
        findAstChild(node, MarkdownElementTypes.LINK_DESTINATION)
            ?.getTextInNode(content)?.toString()?.trim()
    MarkdownElementTypes.AUTOLINK, GFMTokenTypes.GFM_AUTOLINK ->
        node.getTextInNode(content).toString().trim('<', '>')
    MarkdownElementTypes.SHORT_REFERENCE_LINK,
    MarkdownElementTypes.FULL_REFERENCE_LINK -> referenceDestination(node, content, referenceLinks)
    else -> null
}

private fun referenceDestination(
    node: ASTNode,
    content: String,
    referenceLinks: Map<String, String>
): String? {
    val label = findAstChild(node, MarkdownElementTypes.LINK_LABEL)
        ?.getTextInNode(content)?.toString()?.trim('[', ']')?.trim()
    return label?.let { referenceLinks[it]?.takeIf(String::isNotEmpty) }
}

// collects link definitions from the markdown source
private fun buildMarkdownReferenceLinks(source: String): Map<String, String> {
    val links = mutableMapOf<String, String>()
    source.lineSequence().forEach { line ->
        referenceLinkPattern.find(line)?.let { match ->
            links[match.groupValues[1].trim()] = match.groupValues[2].trim()
        }
    }
    return links
}

private val referenceLinkPattern = Regex("^\\s{0,3}\\[([^\\]]+)]:\\s*(\\S+)(?:\\s.*)?$")

private fun markdownLinkLabel(node: ASTNode, content: String): String {
    val text = findAstChild(node, MarkdownElementTypes.LINK_TEXT)
        ?: findAstChild(node, MarkdownElementTypes.LINK_LABEL)
        ?: node
    return text.getTextInNode(content).toString().trim('[', ']', '<', '>').trim()
}

private fun findAstChild(node: ASTNode, type: IElementType): ASTNode? {
    node.children.forEach { child ->
        if (child.type == type) return child
        findAstChild(child, type)?.let { return it }
    }
    return null
}

private fun isHttpMarkdownUrl(source: String): Boolean =
    source.startsWith("https://", ignoreCase = true) ||
        source.startsWith("http://", ignoreCase = true)

private fun resolveLocalMarkdownImage(documentPath: String, source: String): String? {
    val imageSource = source.trim()
    if (imageSource.isEmpty()) return null
    if (isHttpMarkdownUrl(imageSource)) return null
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
