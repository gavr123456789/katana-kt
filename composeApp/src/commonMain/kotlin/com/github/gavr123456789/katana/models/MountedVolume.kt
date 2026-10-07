package com.github.gavr123456789.katana.models

/** A filesystem root that the current platform has made available to the app. */
data class MountedVolume(
    val name: String,
    val path: String,
    val displayPath: String = path
)
