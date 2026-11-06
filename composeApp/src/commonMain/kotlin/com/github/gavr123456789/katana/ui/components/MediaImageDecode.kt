package com.github.gavr123456789.katana.ui.components

import androidx.compose.ui.graphics.ImageBitmap

/** decodes encoded image bytes for previews without blocking the caller model */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

/** builds an argb image for a decoded video frame */
expect fun frameBitmapFromArgb(width: Int, height: Int, argb: IntArray): ImageBitmap?
