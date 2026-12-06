package com.github.gavr123456789.katana.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.github.gavr123456789.katana.models.FileSystemItem
import com.github.gavr123456789.katana.utils.isMacApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberApplicationIcon(fileItem: FileSystemItem): ImageBitmap? {
    val shouldLoad = isMacApplication(fileItem)
    var icon by remember(fileItem.path, shouldLoad) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(fileItem.path, shouldLoad) {
        icon = if (shouldLoad) {
            withContext(Dispatchers.IO) { loadApplicationIcon(fileItem.path) }
        } else {
            null
        }
    }

    return icon
}

internal expect fun loadApplicationIcon(path: String): ImageBitmap?
