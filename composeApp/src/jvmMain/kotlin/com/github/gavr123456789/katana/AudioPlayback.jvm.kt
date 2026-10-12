package com.github.gavr123456789.katana

import java.io.File
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

actual class AudioPlayback {
    private var path: String? = null
    private var duration: Long = 0
    private var clip: Clip? = null
    private var requestedPosition: Long = 0

    @Synchronized
    actual fun load(path: String): AudioTrackInfo {
        closeClip()
        this.path = null
        duration = 0
        requestedPosition = 0
        val file = File(path)
        val extension = file.extension.lowercase()
        if (extension !in SUPPORTED_EXTENSIONS) {
            return AudioTrackInfo(error = "Desktop audio preview supports MP3, WAV, and OGG files.")
        }
        if (!file.isFile) return AudioTrackInfo(error = "The audio file is unavailable.")
        if (file.length() > MAX_CLIP_BYTES) {
            return AudioTrackInfo(error = "This audio file is too large for the current desktop preview.")
        }

        return try {
            AudioSystem.getAudioInputStream(file).use { stream ->
                val frameRate = stream.format.frameRate
                if (frameRate <= 0) {
                    return AudioTrackInfo(error = "The audio file does not include a usable duration.")
                }
                var frameLength: Long = stream.frameLength
                if (frameLength <= 0) {
                    frameLength = AudioSystem.getAudioFileFormat(file).frameLength.toLong()
                }
                if (frameLength <= 0) {
                    return AudioTrackInfo(error = "The audio file does not include a usable duration.")
                }
                val frameSize = stream.format.frameSize
                if (frameSize > 0 && frameLength > MAX_CLIP_BYTES / frameSize) {
                    return AudioTrackInfo(error = "This audio file is too large for the current desktop preview.")
                }
                duration = (frameLength * 1000.0 / frameRate).toLong()
            }
            this.path = file.absolutePath
            AudioTrackInfo(durationMs = duration)
        } catch (_: Exception) {
            AudioTrackInfo(error = "Cannot decode this MP3, WAV, or OGG file.")
        }
    }

    @Synchronized
    actual fun play(): String? {
        val audioPath = path ?: return "Load a supported audio file first."
        return try {
            var current = clip
            if (current == null) {
                current = AudioSystem.getClip()
                AudioSystem.getAudioInputStream(File(audioPath)).use { current.open(it) }
                clip = current
                current.microsecondPosition = requestedPosition * 1000
            } else if (current.framePosition >= current.frameLength) {
                current.framePosition = 0
                requestedPosition = 0
            }
            current.start()
            null
        } catch (_: Exception) {
            closeClip()
            "The audio file could not be played by the desktop audio device."
        }
    }

    @Synchronized
    actual fun pause() {
        clip?.stop()
    }

    @Synchronized
    actual fun seekTo(positionMs: Long) {
        requestedPosition = positionMs.coerceIn(0, duration)
        clip?.microsecondPosition = requestedPosition * 1000
    }

    @Synchronized
    actual fun positionMs(): Long =
        clip?.microsecondPosition?.div(1000)?.coerceIn(0, duration) ?: requestedPosition

    @Synchronized
    actual fun isPlaying(): Boolean = clip?.isRunning == true

    @Synchronized
    actual fun close() {
        closeClip()
        path = null
        duration = 0
        requestedPosition = 0
    }

    private fun closeClip() {
        clip?.stop()
        clip?.close()
        clip = null
    }

    private companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "wav", "ogg")
        const val MAX_CLIP_BYTES = 128L * 1024L * 1024L
    }
}
