package com.github.gavr123456789.katana.utils

import java.io.File

actual fun openNativeTerminal(workingDir: String): Boolean {
    return try {
        val dir = File(workingDir)
        if (!dir.isDirectory) return false

        val os = System.getProperty("os.name").lowercase()
        val command = when {
            os.contains("mac") -> listOf("open", "-a", "Terminal", workingDir)
            os.contains("win") -> listOf("cmd.exe", "/c", "start", "", "cmd.exe", "/k", "cd", "/d", workingDir)
            else -> linuxTerminalCommand(workingDir) ?: return false
        }
        ProcessBuilder(command).start()
        true
    } catch (_: Exception) {
        false
    }
}

actual fun openFileInDefaultApp(path: String): Boolean {
    return try {
        val file = File(path)
        if (!file.exists()) return false

        val os = System.getProperty("os.name").lowercase()
        val command = when {
            os.contains("mac") -> listOf("open", path)
            os.contains("win") -> listOf("cmd.exe", "/c", "start", "", path)
            else -> listOf("xdg-open", path)
        }
        ProcessBuilder(command).start()
        true
    } catch (_: Exception) {
        false
    }
}

private fun linuxTerminalCommand(workingDir: String): List<String>? {
    val options = listOf(
        listOf("gnome-terminal", "--working-directory", workingDir),
        listOf("konsole", "--workdir", workingDir),
        listOf("xterm", "-cd", workingDir)
    )
    return options.firstOrNull { candidates -> hasCommand(candidates.first()) }
}

private fun hasCommand(command: String): Boolean {
    return File("/usr/bin/$command").exists() || File("/usr/local/bin/$command").exists()
}
