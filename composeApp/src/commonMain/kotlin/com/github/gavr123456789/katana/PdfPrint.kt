package com.github.gavr123456789.katana

import io.github.yuroyami.kitepdf.core.KiteDocument

/**
 * Prints the document. Returns null on success or an error message on failure.
 * context is an android Context on Android, ignored elsewhere.
 */
expect fun printDocument(document: KiteDocument, context: Any?): String?
