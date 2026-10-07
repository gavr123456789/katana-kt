package com.github.gavr123456789.katana.utils

import java.io.File
import java.util.concurrent.TimeUnit

actual fun executeCommand(command: String, workingDir: String): String {
    return try {
        if (command.isBlank()) return ""

        val processBuilder = ProcessBuilder()
        val os = System.getProperty("os.name").lowercase()
        
        if (os.contains("win")) {
            processBuilder.command("cmd.exe", "/c", command)
        } else {
            // Using generic sh for Mac/Linux
            val shell = if (File("/bin/zsh").exists()) "/bin/zsh" else "/bin/sh"
            processBuilder.command(shell, "-c", command)
        }
        
        val dir = File(workingDir)
        if (dir.exists() && dir.isDirectory) {
            processBuilder.directory(dir)
        }

        processBuilder.redirectErrorStream(true)
        val process = processBuilder.start()
        
        // Read output
        val output = process.inputStream.bufferedReader().use { it.readText() }
        
        // Wait a bit but not too long
        process.waitFor(10, TimeUnit.SECONDS)
        
        output
    } catch (e: Exception) {
        "Error executing command: ${e.message}"
    }
}
