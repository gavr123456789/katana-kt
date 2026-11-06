package com.github.gavr123456789.katana

import androidx.compose.runtime.*
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun App(
    startupDirectory: String? = null,
    onRequestDirectoryAccess: (((String) -> Unit) -> Unit)? = null
) {
    ColumnFinder(
        startupDirectory = startupDirectory,
        onRequestDirectoryAccess = onRequestDirectoryAccess
    )
}
