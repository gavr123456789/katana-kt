package com.github.gavr123456789.katana

data class AudioTrackInfo(
    val durationMs: Long = 0,
    val error: String? = null
)

/**
 * Platform audio preview. Implementations return an explicit error when the codec or platform
 * cannot be handled, rather than claiming playback started.
 */
expect class AudioPlayback() {
    fun load(path: String): AudioTrackInfo
    fun play(): String?
    fun pause()
    fun seekTo(positionMs: Long)
    fun positionMs(): Long
    fun isPlaying(): Boolean
    fun close()
}
