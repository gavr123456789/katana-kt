@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.gavr123456789.katana

import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSFileManager
import platform.Foundation.NSUUID
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import com.github.gavr123456789.katana.ogg.katana_decode_ogg_to_wav

actual class AudioPlayback {
    private var player: AVAudioPlayer? = null
    private var durationMs: Long = 0
    private var requestedPositionMs: Long = 0
    private var temporaryWavPath: String? = null

    actual fun load(path: String): AudioTrackInfo {
        close()
        val extension = path.substringAfterLast('/').substringAfterLast('.').lowercase()
        if (extension !in SUPPORTED_EXTENSIONS) {
            return AudioTrackInfo(error = "iOS audio preview supports MP3, WAV, and OGG files.")
        }
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) {
            return AudioTrackInfo(error = "The audio file is unavailable.")
        }

        val playbackPath = if (extension == "ogg") {
            val convertedPath = NSTemporaryDirectory() + "katana-audio-${NSUUID().UUIDString}.wav"
            val decoderResult = katana_decode_ogg_to_wav(path, convertedPath)
            when (decoderResult) {
                0 -> {
                    temporaryWavPath = convertedPath
                    convertedPath
                }
                -2 -> return AudioTrackInfo(error = "This OGG file is too large or uses an unsupported channel layout.")
                -3 -> return AudioTrackInfo(error = "iOS could not prepare a temporary audio file.")
                else -> return AudioTrackInfo(error = "iOS could not decode this OGG file.")
            }
        } else {
            path
        }

        val preparedPlayer = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(playbackPath), error = null)
        if (!preparedPlayer.prepareToPlay()) {
            preparedPlayer.stop()
            removeTemporaryWav()
            return AudioTrackInfo(error = "iOS could not prepare this audio file.")
        }
        val preparedDuration = (preparedPlayer.duration * 1000.0).toLong().coerceAtLeast(0)
        if (preparedDuration <= 0) {
            preparedPlayer.stop()
            removeTemporaryWav()
            return AudioTrackInfo(error = "The audio file does not include a usable duration.")
        }

        player = preparedPlayer
        durationMs = preparedDuration
        requestedPositionMs = 0
        return AudioTrackInfo(durationMs = preparedDuration)
    }

    actual fun play(): String? {
        val current = player ?: return "Load a supported audio file first."
        if (current.currentTime * 1000.0 >= durationMs) current.currentTime = 0.0
        return if (current.play()) null else "iOS could not start audio playback."
    }

    actual fun pause() {
        player?.pause()
    }

    actual fun seekTo(positionMs: Long) {
        requestedPositionMs = positionMs.coerceIn(0, durationMs)
        player?.currentTime = requestedPositionMs / 1000.0
    }

    actual fun positionMs(): Long =
        player?.currentTime?.times(1000.0)?.toLong()?.coerceIn(0, durationMs) ?: requestedPositionMs

    actual fun isPlaying(): Boolean = player?.playing == true

    actual fun close() {
        player?.stop()
        player = null
        durationMs = 0
        requestedPositionMs = 0
        removeTemporaryWav()
    }

    private fun removeTemporaryWav() {
        temporaryWavPath?.let { path ->
            NSFileManager.defaultManager.removeItemAtPath(path, error = null)
        }
        temporaryWavPath = null
    }

    private companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "wav", "ogg")
    }
}
