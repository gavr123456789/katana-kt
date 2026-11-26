package com.github.gavr123456789.katana.ui.components

import androidx.compose.ui.graphics.ImageBitmap

internal actual fun decodeIconImageBitmap(bytes: ByteArray): ImageBitmap? = decodeImageBitmap(bytes)
