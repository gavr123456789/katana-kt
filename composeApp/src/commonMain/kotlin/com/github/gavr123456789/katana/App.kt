package com.github.gavr123456789.katana

import androidx.compose.runtime.*

@Composable
fun App(
    startupDirectory: String? = null
) {
    ColumnFinder(startupDirectory = startupDirectory)
}
