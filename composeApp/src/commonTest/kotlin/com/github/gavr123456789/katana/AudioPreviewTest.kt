package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.isAudioFile
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioPreviewTest {
    @Test
    fun audioClassificationMatchesGodotPreviewFormats() {
        assertTrue(isAudioFile("/music/track.mp3"))
        assertTrue(isAudioFile("/music/track.WAV"))
        assertTrue(isAudioFile("/music/track.ogg"))
        assertTrue(isAudioFile("/music/track.flac"))
        assertTrue(isAudioFile("/music/track.m4a"))
        assertTrue(isAudioFile("/music/track.aac"))
        assertTrue(isAudioFile("/music/track.opus"))
        assertFalse(isAudioFile("/music/track.mp4"))
        assertFalse(isAudioFile("/music/readme.txt"))
    }
}
