package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.ui.UiDimensions
import com.github.gavr123456789.katana.utils.getFileIcon

@Composable
fun FolderPreviewColumn(
    path: String,
    entries: List<FileSystemItem>?,
    dimensions: UiDimensions,
    shape: Shape,
    modifier: Modifier = Modifier
) {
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
                    text = path.substringAfterLast('/').substringAfterLast('\\'),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = dimensions.headerTextSize)
                )
            }
            HorizontalDivider()
            if (entries?.isEmpty() == true) {
                PreviewMessage("Empty folder")
            } else {
                LazyColumn {
                    items(entries.orEmpty(), key = { it.path }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = dimensions.rowHorizontalPadding,
                                    vertical = dimensions.rowVerticalPadding
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = getFileIcon(item),
                                contentDescription = if (item.isDirectory) "Folder" else "File",
                                modifier = Modifier.padding(end = 8.dp).size(dimensions.iconSize),
                                tint = if (item.isDirectory) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = dimensions.contentTextSize),
                                color = if (item.isDirectory) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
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
