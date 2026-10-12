package com.github.gavr123456789.katana

import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AudioPlaybackJvmTest {
    @Test
    fun readsWaveDurationAndAllowsSeekingBeforePlayback() {
        withTemporaryDirectory { directory ->
            val wav = writeSilentWave(directory.resolve("short.wav"))
            val playback = AudioPlayback()

            val loaded = playback.load(wav.toString())
            assertEquals(null, loaded.error)
            assertEquals(100L, loaded.durationMs)
            playback.seekTo(60)
            assertEquals(60L, playback.positionMs())
            playback.seekTo(500)
            assertEquals(100L, playback.positionMs())
            playback.seekTo(-5)
            assertEquals(0L, playback.positionMs())
            assertTrue(!playback.isPlaying())
            playback.close()
            assertEquals(0L, playback.positionMs())
        }
    }

    @Test
    fun rejectsUnsupportedFormatsAndMalformedWaveFilesExplicitly() {
        withTemporaryDirectory { directory ->
            val flac = Files.writeString(directory.resolve("track.flac"), "not decoded")
            val unsupported = AudioPlayback().load(flac.toString())
            assertTrue(assertNotNull(unsupported.error).contains("MP3, WAV, and OGG"))

            val malformed = Files.writeString(directory.resolve("broken.wav"), "not a wave file")
            val invalid = AudioPlayback().load(malformed.toString())
            assertTrue(assertNotNull(invalid.error).contains("Cannot decode"))
        }
    }

    private fun writeSilentWave(path: Path): Path {
        val format = AudioFormat(8_000f, 16, 1, true, false)
        val stream = AudioInputStream(ByteArrayInputStream(ByteArray(1_600)), format, 800)
        stream.use { AudioSystem.write(it, AudioFileFormat.Type.WAVE, path.toFile()) }
        return path
    }

    private inline fun withTemporaryDirectory(block: (Path) -> Unit) {
        val directory = Files.createTempDirectory("katana-audio-preview-")
        try {
            block(directory)
        } finally {
            if (Files.exists(directory)) {
                Files.walk(directory).use { paths ->
                    paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
                }
            }
        }
    }
}
