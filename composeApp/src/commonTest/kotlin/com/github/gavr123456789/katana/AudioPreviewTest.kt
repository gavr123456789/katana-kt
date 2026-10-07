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
        assertFalse(isAudioFile("/music/track.flac"))
        assertFalse(isAudioFile("/music/readme.txt"))
    }
}
