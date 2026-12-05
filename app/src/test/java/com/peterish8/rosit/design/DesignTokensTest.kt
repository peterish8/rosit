package com.peterish8.rosit.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTokensTest {
    private val themes = listOf(CherryLetters, MidnightLetters)

    @Test
    fun normalTextMeetsAaInBothThemes() = themes.forEach { c ->
        listOf(
            "ink/canvas" to contrastRatio(c.ink, c.canvas),
            "ink/surface" to contrastRatio(c.ink, c.surface),
            "muted/canvas" to contrastRatio(c.mutedInk, c.canvas),
            "muted/surface" to contrastRatio(c.mutedInk, c.surface),
            "onSoft/soft" to contrastRatio(c.onSoftSurface, c.softSurface),
            "onAccent/accent" to contrastRatio(c.onAccent, c.accent),
            "accent/canvas" to contrastRatio(c.accent, c.canvas),
            "accent/surface" to contrastRatio(c.accent, c.surface),
            "error/surface" to contrastRatio(c.error, c.surface),
        ).forEach { (name, ratio) -> assertTrue("$name dark=${c.isDark} was $ratio", ratio >= 4.5f) }
    }

    @Test
    fun essentialBoundariesMeetThreeToOne() = themes.forEach { c ->
        listOf(c.outline, c.focus, c.success).forEach { boundary ->
            listOf(c.canvas, c.surface).forEach { background ->
                val ratio = contrastRatio(boundary, background)
                assertTrue("dark=${c.isDark} was $ratio", ratio >= 3f)
            }
        }
    }

    @Test
    fun tamilFallbackKeepsTextAndStylesOnlyTamilRuns() {
        val text = "coffee மழை day"
        val result = withTamilFallback(text)
        assertEquals(text, result.text)
        assertEquals(1, result.spanStyles.size)
        assertEquals("மழை", text.substring(result.spanStyles[0].start, result.spanStyles[0].end))
        assertTrue(withTamilFallback("plain").spanStyles.isEmpty())
    }
}
