package com.github.gavr123456789.katana

import com.github.gavr123456789.katana.utils.renderMarkdown
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp

class MarkdownRendererTest {
    @Test
    fun rendersGodotSupportedMarkdownBlocksAndInlineStyles() {
        val tick = 96.toChar().toString()
        val rendered = renderMarkdown(
            "# Title\n**bold** and *italic* with " + tick + "code" + tick + "\n- bullet\n2. ordered\n> quote\n---"
        )

        assertContains(rendered.text, "Title")
        assertContains(rendered.text, "bold and italic with code")
        assertContains(rendered.text, "• bullet")
        assertContains(rendered.text, "2. ordered")
        assertContains(rendered.text, "│ quote")
        assertContains(rendered.text, "────────────────────")
        assertFalse(rendered.text.contains("# Title"))
        assertFalse(rendered.text.contains("**bold**"))
        assertTrue(rendered.spanStyles.any { it.item.fontSize == 24.sp })
        assertTrue(rendered.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(rendered.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        assertTrue(rendered.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun codeFencesStayLiteralAndOnlyWebLinksAreFormatted() {
        val tick = 96.toChar().toString()
        val fence = tick.repeat(3)
        val rendered = renderMarkdown(
            fence + "\n[x] **literal**\n" + fence + "\n[site](https://example.com) [local](file:///tmp/a)"
        )

        assertContains(rendered.text, "[x] **literal**")
        assertContains(rendered.text, "site [local](file:///tmp/a)\n")
        assertFalse(rendered.text.contains("[site](https://"))
        assertTrue(rendered.spanStyles.any { it.item.textDecoration == TextDecoration.Underline })
    }
}
