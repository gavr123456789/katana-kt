package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.markdownTaskLineIndex
import com.github.gavr123456789.katana.utils.toggleMarkdownTaskMarker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MarkdownTaskToggleTest {
    @Test
    fun togglesMarkerAndKeepsOtherLines() {
        val source = "- [ ] one\n- [x] two"
        val toggled = toggleMarkdownTaskMarker(source, 0)
        assertEquals("- [x] one\n- [x] two", toggled)
        val untoggled = toggleMarkdownTaskMarker(toggled!!, 1)
        assertEquals("- [x] one\n- [ ] two", untoggled)
    }

    @Test
    fun keepsUpperMarkerCaseWhileUntoggling() {
        val source = "1. [X] done"
        assertEquals("1. [ ] done", toggleMarkdownTaskMarker(source, 0))
    }

    @Test
    fun returnsNullForLinesWithoutMarker() {
        assertNull(toggleMarkdownTaskMarker("- plain", 0))
        assertNull(toggleMarkdownTaskMarker("- [ ] item", 3))
    }

    @Test
    fun mapsOffsetToLineOnlyForMarkers() {
        val source = "- [ ] first\n- [ ] second"
        assertEquals(0, markdownTaskLineIndex(source, 2))
        assertEquals(1, markdownTaskLineIndex(source, source.indexOf("[ ]", 10)))
        assertEquals(-1, markdownTaskLineIndex(source, 0))
        assertEquals(-1, markdownTaskLineIndex(source, -1))
    }
}
