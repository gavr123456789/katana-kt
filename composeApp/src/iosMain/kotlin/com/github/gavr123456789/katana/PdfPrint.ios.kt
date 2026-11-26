package com.github.gavr123456789.katana

import io.github.yuroyami.kitepdf.core.KiteDocument

actual fun printDocument(document: KiteDocument, context: Any?): String? =
    "Printing is not supported on this platform"
