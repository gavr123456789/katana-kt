package com.github.gavr123456789.katana.models

// Platform-independent file system interface
interface FileSystemItem {
    val name: String
    val path: String
    val isDirectory: Boolean
    val size: Long // Size in bytes
    val lastModified: Long // Timestamp in milliseconds
}

