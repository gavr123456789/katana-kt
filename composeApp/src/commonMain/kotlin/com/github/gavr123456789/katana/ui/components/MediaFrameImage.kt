package com.github.gavr123456789.katana.ui.components

import io.github.yuroyami.kiteplayer.CapturedFrame
import io.github.yuroyami.kiteplayer.StreamThumbnail
import io.github.yuroyami.kiteplayer.spi.ColorMatrix
import io.github.yuroyami.kiteplayer.spi.PlayerPixelFormat
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.min

internal data class MediaPreviewFrame(
    val bitmap: ImageBitmap,
    val thumbnail: StreamThumbnail?
)

internal fun capturedFrameToImage(frame: CapturedFrame): ImageBitmap? {
    val format = frame.planeFormat
    if (format == PlayerPixelFormat.Opaque || format.isTenBitOrMore) return null
    val sourceWidth = frame.size.width
    val sourceHeight = frame.size.height
    if (sourceWidth <= 0 || sourceHeight <= 0) return null
    val rotation = ((frame.rotationDegrees % 360) + 360) % 360
    val swapped = rotation == 90 || rotation == 270
    val displayWidth = if (swapped) sourceHeight else sourceWidth
    val displayHeight = if (swapped) sourceWidth else sourceHeight
    val maxWidth = 480
    val scale = min(1f, maxWidth.toFloat() / displayWidth)
    val targetWidth = (displayWidth * scale).toInt().coerceIn(1, maxWidth)
    val targetHeight = (displayHeight * scale).toInt().coerceAtLeast(1)
    val argb = IntArray(targetWidth * targetHeight)
    val limited = !frame.colorSpace.fullRange
    val use601 = frame.colorSpace.matrix in setOf(
        ColorMatrix.Bt601,
        ColorMatrix.Fcc,
        ColorMatrix.Bt470bg,
        ColorMatrix.Smpte170m,
        ColorMatrix.Smpte240m
    )

    when (format) {
        PlayerPixelFormat.Yuv420p, PlayerPixelFormat.Yuv422p, PlayerPixelFormat.Yuv444p -> {
            val yPlane = ByteArray(frame.planeStride(0) * frame.planeHeight(0))
            frame.copyPlane(0, yPlane)
            val uPlane = ByteArray(frame.planeStride(1) * frame.planeHeight(1))
            frame.copyPlane(1, uPlane)
            val vPlane = ByteArray(frame.planeStride(2) * frame.planeHeight(2))
            frame.copyPlane(2, vPlane)
            val yStride = frame.planeStride(0)
            val uStride = frame.planeStride(1)
            val vStride = frame.planeStride(2)
            val chromaWidthStep = if (format == PlayerPixelFormat.Yuv444p) 1 else 2
            val chromaHeightStep = if (format == PlayerPixelFormat.Yuv420p) 2 else 1
            for (ty in 0 until targetHeight) {
                val row = ty * targetWidth
                for (tx in 0 until targetWidth) {
                    val sx = mappedSourceX(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val sy = mappedSourceY(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val y = planeSample(yPlane, yStride, sx, sy)
                    val u = planeSample(uPlane, uStride, sx / chromaWidthStep, sy / chromaHeightStep)
                    val v = planeSample(vPlane, vStride, sx / chromaWidthStep, sy / chromaHeightStep)
                    argb[row + tx] = yuvToArgb(y, u, v, limited, use601)
                }
            }
        }
        PlayerPixelFormat.Nv12 -> {
            val yPlane = ByteArray(frame.planeStride(0) * frame.planeHeight(0))
            frame.copyPlane(0, yPlane)
            val uvPlane = ByteArray(frame.planeStride(1) * frame.planeHeight(1))
            frame.copyPlane(1, uvPlane)
            val yStride = frame.planeStride(0)
            val uvStride = frame.planeStride(1)
            for (ty in 0 until targetHeight) {
                val row = ty * targetWidth
                for (tx in 0 until targetWidth) {
                    val sx = mappedSourceX(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val sy = mappedSourceY(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val y = planeSample(yPlane, yStride, sx, sy)
                    val uvX = sx / 2
                    val uvY = sy / 2
                    val u = uvPlane[uvY * uvStride + uvX * 2].toInt() and 0xFF
                    val v = uvPlane[uvY * uvStride + uvX * 2 + 1].toInt() and 0xFF
                    argb[row + tx] = yuvToArgb(y, u, v, limited, use601)
                }
            }
        }
        PlayerPixelFormat.Rgba, PlayerPixelFormat.Bgra, PlayerPixelFormat.Rgb24 -> {
            val rgbPlane = ByteArray(frame.planeStride(0) * frame.planeHeight(0))
            frame.copyPlane(0, rgbPlane)
            val stride = frame.planeStride(0)
            val bytesPerPixel = when (format) {
                PlayerPixelFormat.Rgb24 -> 3
                else -> 4
            }
            for (ty in 0 until targetHeight) {
                val row = ty * targetWidth
                for (tx in 0 until targetWidth) {
                    val sx = mappedSourceX(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val sy = mappedSourceY(tx, ty, targetWidth, targetHeight, sourceWidth, sourceHeight, rotation, frame.mirrored)
                    val base = sy * stride + sx * bytesPerPixel
                    val r: Int
                    val g: Int
                    val b: Int
                    when (format) {
                        PlayerPixelFormat.Rgba -> {
                            r = rgbPlane[base].toInt() and 0xFF
                            g = rgbPlane[base + 1].toInt() and 0xFF
                            b = rgbPlane[base + 2].toInt() and 0xFF
                        }
                        PlayerPixelFormat.Bgra -> {
                            b = rgbPlane[base].toInt() and 0xFF
                            g = rgbPlane[base + 1].toInt() and 0xFF
                            r = rgbPlane[base + 2].toInt() and 0xFF
                        }
                        else -> {
                            r = rgbPlane[base].toInt() and 0xFF
                            g = rgbPlane[base + 1].toInt() and 0xFF
                            b = rgbPlane[base + 2].toInt() and 0xFF
                        }
                    }
                    argb[row + tx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        else -> return null
    }
    return frameBitmapFromArgb(targetWidth, targetHeight, argb)
}

internal fun mappedSourceX(
    targetX: Int,
    targetY: Int,
    targetWidth: Int,
    targetHeight: Int,
    sourceWidth: Int,
    sourceHeight: Int,
    rotation: Int,
    mirrored: Boolean
): Int {
    val displayX = targetX * sourceWidth / targetWidth
    val displayY = targetY * sourceHeight / targetHeight
    val sourceX = when (rotation) {
        90 -> displayY
        180 -> sourceWidth - 1 - displayX
        270 -> sourceWidth - 1 - displayY
        else -> displayX
    }
    return if (mirrored) sourceWidth - 1 - sourceX else sourceX
}

internal fun mappedSourceY(
    targetX: Int,
    targetY: Int,
    targetWidth: Int,
    targetHeight: Int,
    sourceWidth: Int,
    sourceHeight: Int,
    rotation: Int,
    mirrored: Boolean
): Int {
    val displayX = targetX * sourceWidth / targetWidth
    val displayY = targetY * sourceHeight / targetHeight
    val sourceY = when (rotation) {
        90 -> sourceHeight - 1 - displayX
        180 -> sourceHeight - 1 - displayY
        270 -> displayX
        else -> displayY
    }
    return sourceY
}

internal fun planeSample(plane: ByteArray, stride: Int, x: Int, y: Int): Int =
    plane[y * stride + x].toInt() and 0xFF

internal fun yuvToArgb(y: Int, u: Int, v: Int, limited: Boolean, use601: Boolean): Int {
    val yy: Float
    val uu: Float
    val vv: Float
    if (limited) {
        yy = (y - 16) / 219f
        uu = (u - 128) / 224f
        vv = (v - 128) / 224f
    } else {
        yy = y / 255f
        uu = (u - 128) / 255f
        vv = (v - 128) / 255f
    }
    val kr = if (use601) 0.299f else 0.2126f
    val kb = if (use601) 0.114f else 0.0722f
    val kg = 1f - kr - kb
    val r = yy + 2f * (1f - kr) * vv
    val g = yy - 2f * kb * (1f - kb) / kg * uu - 2f * kr * (1f - kr) / kg * vv
    val b = yy + 2f * (1f - kb) * uu
    val ri = (r.coerceIn(0f, 1f) * 255f).toInt()
    val gi = (g.coerceIn(0f, 1f) * 255f).toInt()
    val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
    return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
}
