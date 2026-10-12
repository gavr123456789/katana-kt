package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.isLetterCodePoint
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnicodeLettersTest {
    @Test
    fun acceptsLettersFromDifferentAlphabetsOnly() {
        assertTrue(isLetterCodePoint('a'.code))
        assertTrue(isLetterCodePoint('A'.code))
        assertTrue(isLetterCodePoint('я'.code))
        assertTrue(isLetterCodePoint('Ω'.code))
        assertTrue(isLetterCodePoint('й'.code))

        assertFalse(isLetterCodePoint('1'.code))
        assertFalse(isLetterCodePoint('-'.code))
        assertFalse(isLetterCodePoint(' '.code))
        assertFalse(isLetterCodePoint(0x1F600))
        assertFalse(isLetterCodePoint(0x25CC))
    }
}
