package com.github.gavr123456789.katana

actual fun isMacOS(): Boolean = System.getProperty("os.name").lowercase().contains("mac")
