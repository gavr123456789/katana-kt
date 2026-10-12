package com.github.gavr123456789.katana.utils

import platform.Foundation.NSCharacterSet

actual fun isLetterCodePoint(codePoint: Int): Boolean {
    if (codePoint < 0 || codePoint > 0x10FFFF) return false
    return NSCharacterSet.letterCharacterSet.longCharacterIsMember(codePoint.toUInt())
}
