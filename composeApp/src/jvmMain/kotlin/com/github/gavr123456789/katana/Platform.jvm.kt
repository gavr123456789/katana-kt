package com.github.gavr123456789.katana

class JVMPlatform: Platform {
    override val name: String = "Java ${System.getProperty("java.version")}"
}

actual fun getPlatform(): Platform = JVMPlatform()

actual fun isMacOS(): Boolean = System.getProperty("os.name").lowercase().contains("mac")
