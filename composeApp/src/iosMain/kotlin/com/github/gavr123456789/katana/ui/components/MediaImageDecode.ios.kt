package com.github.gavr123456789.katana.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

actual fun frameBitmapFromArgb(width: Int, height: Int, argb: IntArray): ImageBitmap? =
    runCatching {
        val bytes = ByteArray(argb.size * 4)
        var index = 0
        for (pixel in argb) {
            bytes[index] = (pixel and 0xFF).toByte()
            bytes[index + 1] = ((pixel shr 8) and 0xFF).toByte()
            bytes[index + 2] = ((pixel shr 16) and 0xFF).toByte()
            bytes[index + 3] = ((pixel shr 24) and 0xFF).toByte()
            index += 4
        }
        val info = ImageInfo(
            ColorInfo(ColorType.BGRA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB),
            width,
            height
        )
        val bitmap = Bitmap()
        bitmap.installPixels(info, bytes, width * 4)
        Image.makeFromBitmap(bitmap).toComposeImageBitmap()
    }.getOrNull()
