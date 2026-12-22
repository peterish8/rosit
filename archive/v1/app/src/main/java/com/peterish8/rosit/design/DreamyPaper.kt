package com.peterish8.rosit.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode

/** A static, low-contrast wash and paper grain behind screen content. */
fun Modifier.rositPaper(colors: RositColors, canvas: Color = colors.canvas): Modifier = drawWithCache {
    val rose = if (colors.isDark) Color(0xFF8C5365) else Color(0xFFEAB8C6)
    val wash = Brush.radialGradient(
        colors = listOf(rose.copy(alpha = if (colors.isDark) 0.23f else 0.26f), Color.Transparent),
        center = Offset(size.width * 0.85f, size.height * 0.16f),
        radius = size.maxDimension * 0.85f,
    )
    val lowerWash = Brush.radialGradient(
        colors = listOf(rose.copy(alpha = if (colors.isDark) 0.10f else 0.12f), Color.Transparent),
        center = Offset(size.width * 0.05f, size.height * 0.9f),
        radius = size.maxDimension * 0.65f,
    )
    var seed = 4171L
    fun random(): Float {
        seed = (seed * 1664525L + 1013904223L) and 0xffffffffL
        return (seed ushr 8).toFloat() / 16777216f
    }
    val grain = List(1800) { Offset(random() * size.width, random() * size.height) }
    onDrawBehind {
        drawRect(canvas)
        drawRect(wash)
        drawRect(lowerWash)
        drawPoints(grain, PointMode.Points, color = colors.ink.copy(alpha = if (colors.isDark) 0.035f else 0.045f), strokeWidth = 1f)
    }
}
