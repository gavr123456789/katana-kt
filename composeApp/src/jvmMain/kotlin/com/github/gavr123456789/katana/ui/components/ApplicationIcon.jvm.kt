package com.github.gavr123456789.katana.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private val applicationIconCache = ConcurrentHashMap<String, ImageBitmap>()

private const val applicationIconScript = """
ObjC.import("AppKit")
var arguments = $.NSProcessInfo.processInfo.arguments
var path = arguments.objectAtIndex(arguments.count - 1).js
var icon = $.NSWorkspace.sharedWorkspace.iconForFile(path)
var bitmap = $.NSBitmapImageRep.imageRepWithData(icon.TIFFRepresentation)
var png = bitmap.representationUsingTypeProperties($.NSBitmapImageFileTypePNG, $({}))
console.log(png.base64EncodedStringWithOptions(0).js)
"""

internal actual fun loadApplicationIcon(path: String): ImageBitmap? {
    applicationIconCache[path]?.let { return it }
    if (!File(path).isDirectory) return null

    val icon = runCatching {
        val process = ProcessBuilder(
            "/usr/bin/osascript",
            "-l",
            "JavaScript",
            "-e",
            applicationIconScript,
            "--",
            path
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText().trim() }
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }
        if (process.exitValue() != 0 || output.isEmpty()) return null
        Base64.getDecoder().decode(output)
    }.getOrNull() ?: return null

    return decodeIconImageBitmap(icon)?.also { applicationIconCache[path] = it }
}
