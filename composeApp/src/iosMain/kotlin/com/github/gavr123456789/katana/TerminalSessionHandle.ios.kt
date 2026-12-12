package com.github.gavr123456789.katana

internal actual fun createTerminalSessionHandle(
    path: String,
    outputHistory: List<String>,
    onOutputChanged: (String, List<String>) -> Unit
): TerminalSessionHandle = TerminalSessionHandle(path, outputHistory)
