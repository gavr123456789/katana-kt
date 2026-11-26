package com.github.gavr123456789.katana

import io.github.yuroyami.kitepdf.core.KiteDocument
import io.github.yuroyami.kitepdf.nativerenderer.KitePrintable

actual fun printDocument(document: KiteDocument, context: Any?): String? = runCatching {
    KitePrintable.print(document)
    null
}.getOrElse { it.message ?: "Print failed" }
