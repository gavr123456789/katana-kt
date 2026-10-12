package com.github.gavr123456789.katana

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

expect fun isMacOS(): Boolean
