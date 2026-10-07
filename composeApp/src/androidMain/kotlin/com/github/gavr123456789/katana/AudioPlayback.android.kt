package com.github.gavr123456789.katana

import android.media.MediaPlayer
import java.io.File

actual class AudioPlayback {
    private var player: MediaPlayer? = null
    private var durationMs: Long = 0
    private var requestedPositionMs: Long = 0

    @Synchronized
    actual fun load(path: String): AudioTrackInfo {
        close()
        val file = File(path)
        if (file.extension.lowercase() !in SUPPORTED_EXTENSIONS) {
            return AudioTrackInfo(error = "Android audio preview supports MP3, WAV, and OGG files.")
        }
        if (AndroidSafFiles.isSafPath(path)) {
            if (AndroidSafFiles.documentUri(path) == null) return AudioTrackInfo(error = "The audio file is unavailable.")
        } else if (!file.isFile) {
            return AudioTrackInfo(error = "The audio file is unavailable.")
        }

        val preparedPlayer = MediaPlayer()
        return try {
            AndroidSafFiles.setAudioDataSource(preparedPlayer, path)
            preparedPlayer.prepare()
            val preparedDuration = preparedPlayer.duration.coerceAtLeast(0).toLong()
            if (preparedDuration <= 0) {
                preparedPlayer.release()
                AudioTrackInfo(error = "The audio file does not include a usable duration.")
            } else {
                player = preparedPlayer
                durationMs = preparedDuration
                requestedPositionMs = 0
                AudioTrackInfo(durationMs = preparedDuration)
            }
        } catch (_: Exception) {
            preparedPlayer.release()
            AudioTrackInfo(error = "Android could not decode this audio file.")
        }
    }

    @Synchronized
    actual fun play(): String? {
        val current = player ?: return "Load a supported audio file first."
        return try {
            if (current.currentPosition.toLong() >= durationMs) current.seekTo(0)
            current.start()
            null
        } catch (_: IllegalStateException) {
            "Android could not start audio playback."
        }
    }

    @Synchronized
    actual fun pause() {
        try {
            val current = player
            if (current?.isPlaying == true) current.pause()
        } catch (_: IllegalStateException) {
            // The player may have completed or been released while the UI was polling it.
        }
    }

    @Synchronized
    actual fun seekTo(positionMs: Long) {
        requestedPositionMs = positionMs.coerceIn(0, durationMs)
        try {
            player?.seekTo(requestedPositionMs.toInt())
        } catch (_: IllegalStateException) {
            // Ignore a seek racing with release; load() will provide the next valid player.
        }
    }

    @Synchronized
    actual fun positionMs(): Long = try {
        player?.currentPosition?.toLong()?.coerceIn(0, durationMs) ?: requestedPositionMs
    } catch (_: IllegalStateException) {
        requestedPositionMs
    }

    @Synchronized
    actual fun isPlaying(): Boolean = try {
        player?.isPlaying == true
    } catch (_: IllegalStateException) {
        false
    }

    @Synchronized
    actual fun close() {
        try {
            player?.release()
        } catch (_: IllegalStateException) {
            // Releasing an already-finished player is safe to ignore.
        }
        player = null
        durationMs = 0
        requestedPositionMs = 0
    }

    private companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "wav", "ogg")
    }
}
