package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.FileSystemProvider
import com.github.gavr123456789.katana.models.FileSystemItem
import io.github.yuroyami.kiteplayer.TrackId
import io.github.yuroyami.kiteplayer.TrackInfo
import androidx.compose.ui.graphics.vector.ImageVector

private val subtitleFileExtensions = setOf("srt", "vtt", "ass", "ssa")

@Composable
internal fun MediaSubtitleDialog(
    tracks: List<TrackInfo>,
    selectedId: TrackId?,
    mediaPath: String,
    fileSystemProvider: FileSystemProvider,
    onSelect: (TrackId?) -> Unit,
    onPickExternal: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var currentDirectory by remember(mediaPath) { mutableStateOf(parentPathOf(mediaPath)) }
    var listedFiles by remember(currentDirectory) { mutableStateOf<List<FileSystemItem>>(emptyList()) }
    var isListing by remember(currentDirectory) { mutableStateOf(true) }

    LaunchedEffect(currentDirectory) {
        isListing = true
        listedFiles = runCatching { fileSystemProvider.listFiles(currentDirectory) }
            .getOrDefault(emptyList())
        isListing = false
    }
    val directories = listedFiles.filter { it.isDirectory }.sortedBy { it.name.lowercase() }
    val subtitleFiles = listedFiles
        .filter { !it.isDirectory && it.name.substringAfterLast('.', "").lowercase() in subtitleFileExtensions }
        .sortedBy { it.name.lowercase() }
    val parentDirectory = parentPathOf(currentDirectory)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Subtitles") },
        text = {
            Column(modifier = Modifier.widthIn(min = 420.dp).heightIn(max = 480.dp)) {
                Text(
                    text = "built in",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    item(key = "subtitle-off") {
                        SubtitleOptionRow(
                            label = "off",
                            isSelected = selectedId == null,
                            onClick = { onSelect(null) }
                        )
                    }
                    items(items = tracks, key = { it.id.value }) { track ->
                        SubtitleOptionRow(
                            label = track.label,
                            isSelected = track.id == selectedId,
                            onClick = { onSelect(track.id) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "external subtitle file",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = currentDirectory,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    if (parentDirectory != currentDirectory) {
                        item(key = "subtitle-parent") {
                            SubtitleOptionRow(
                                label = "..",
                                isSelected = false,
                                onClick = { currentDirectory = parentDirectory }
                            )
                        }
                    }
                    if (isListing) {
                        item(key = "subtitle-loading") {
                            Text(
                                text = "loading",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    items(items = directories, key = { "dir-" + it.path }) { directory ->
                        SubtitleOptionRow(
                            label = directory.name,
                            isSelected = false,
                            icon = Icons.Filled.Folder,
                            onClick = { currentDirectory = directory.path }
                        )
                    }
                    items(items = subtitleFiles, key = { "file-" + it.path }) { file ->
                        SubtitleOptionRow(
                            label = file.name,
                            isSelected = false,
                            onClick = { onPickExternal(file.path) }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun SubtitleOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = null)
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(18.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1
        )
    }
}

@Composable
internal fun MediaMetadataDialog(
    fileName: String,
    metadata: Map<String, String>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Media info") },
        text = {
            Column(modifier = Modifier.widthIn(min = 360.dp).heightIn(max = 440.dp)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2
                )
                Spacer(Modifier.height(12.dp))
                if (metadata.isEmpty()) {
                    Text(
                        text = "no metadata",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(items = metadata.entries.toList(), key = { it.key }) { entry ->
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = entry.key,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = entry.value.ifBlank { "-" },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}
private fun parentPathOf(path: String): String {
    val normalized = path.replace('\\', '/')
    val separatorIndex = normalized.lastIndexOf('/')
    return if (separatorIndex > 0) normalized.substring(0, separatorIndex) else normalized
}
