package com.github.gavr123456789.katana

import android.content.Context
import io.github.yuroyami.kitepdf.core.KiteDocument
import io.github.yuroyami.kitepdf.nativerenderer.KitePrintAdapter

// Holds the app context so the common print entry point works without
// any platform-specific context plumbing in the composable.
object PdfPrintContextHolder {
    var current: Context? = null
}

actual fun printDocument(document: KiteDocument, context: Any?): String? {
    val ctx = context as? Context ?: PdfPrintContextHolder.current
        ?: return "Context unavailable"
    return runCatching {
        KitePrintAdapter.print(ctx, document, "document")
        null
    }.getOrElse { e -> e.message ?: "Print failed" }
}
