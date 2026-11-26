package com.github.gavr123456789.katana.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

internal actual fun decodeIconImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    val decoded = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
    val pngBytes = ByteArrayOutputStream().use { output ->
        ImageIO.write(decoded, "png", output)
        output.toByteArray()
    }
    Image.makeFromEncoded(pngBytes).toComposeImageBitmap()
}.getOrNull()
