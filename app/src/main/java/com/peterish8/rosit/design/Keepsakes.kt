package com.peterish8.rosit.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Little Keepsakes: original geometry authored for rosit (see docs/ASSET_PROVENANCE.md).
 * Both illustrations are decorative and add nothing to the accessibility tree.
 */

private fun DrawScope.drawFlower(center: Offset, radius: Float, petal: Color, heart: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y)
        cubicTo(
            center.x - radius * 0.46f, center.y - radius * 0.34f,
            center.x - radius * 0.42f, center.y - radius,
            center.x, center.y - radius,
        )
        cubicTo(
            center.x + radius * 0.42f, center.y - radius,
            center.x + radius * 0.46f, center.y - radius * 0.34f,
            center.x, center.y,
        )
        close()
    }
    repeat(6) { index -> rotate(index * 60f, center) { drawPath(path, petal) } }
    drawCircle(heart, radius * 0.2f, center)
}

/** The six-petal rosit flower. */
@Composable
fun RositFlower(
    modifier: Modifier = Modifier,
    petalColor: Color = RositTheme.colors.accent,
    heartColor: Color = RositTheme.colors.buttercream,
) {
    Canvas(modifier.aspectRatio(1f)) {
        drawFlower(center, size.minDimension / 2f, petalColor, heartColor)
    }
}

/**
 * Sealed envelope that opens into a letter. [open] false = sealed. The change is animated, or
 * immediate under reduced motion. Never gate buttons on the animation.
 */
@Composable
fun RositEnvelope(open: Boolean, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        if (open) 1f else 0f,
        RositMotion.spec(RositMotion.ENVELOPE, LocalReducedMotion.current),
        label = "envelope",
    )
    val colors = RositTheme.colors
    Canvas(modifier.aspectRatio(4f / 3.4f)) {
        val w = size.width
        val h = size.height
        val top = h * 0.38f
        val bottom = h * 0.96f
        val left = w * 0.04f
        val right = w * 0.96f
        val body = bottom - top
        val line = Stroke(1.5.dp.toPx())
        val corner = CornerRadius(8.dp.toPx())

        // Seal breaks first, then the flap lifts, then the letter rises.
        val sealAlpha = (1f - progress / 0.3f).coerceIn(0f, 1f)
        val flap = ((progress - 0.15f) / 0.4f).coerceIn(0f, 1f)
        val rise = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
        val flapTip = top + body * 0.58f * (1f - 2f * flap)
        val flapPath = Path().apply {
            moveTo(left, top)
            lineTo(w / 2f, flapTip)
            lineTo(right, top)
            close()
        }
        fun drawFlap() {
            drawPath(flapPath, colors.rosewater)
            drawPath(flapPath, colors.outline, style = line)
        }

        drawRoundRect(colors.paperShade, Offset(left, top), Size(right - left, body), corner)
        if (flapTip <= top) drawFlap()

        if (rise > 0f) {
            val letterTop = top + body * 0.1f - h * 0.42f * rise
            val origin = Offset(w * 0.13f, letterTop)
            val letter = Size(w * 0.74f, body * 0.82f)
            drawRoundRect(colors.paper, origin, letter, corner)
            drawRoundRect(colors.outline, origin, letter, corner, style = line)
            drawFlower(Offset(w / 2f, letterTop + h * 0.1f), h * 0.065f, colors.accent, colors.buttercream)
            repeat(2) { i ->
                val y = letterTop + h * (0.21f + 0.055f * i)
                drawLine(
                    colors.divider, Offset(w * 0.25f, y), Offset(w * (0.75f - 0.12f * i), y),
                    strokeWidth = 3.dp.toPx(),
                )
            }
        }

        val pocket = Path().apply {
            moveTo(left, top)
            lineTo(w / 2f, top + body * 0.52f)
            lineTo(right, top)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
        }
        drawPath(pocket, colors.softSurface)
        drawPath(pocket, colors.outline, style = line)

        if (flapTip > top) drawFlap()
        if (sealAlpha > 0f) {
            val seal = Offset(w / 2f, top + body * 0.56f)
            drawCircle(colors.seal.copy(alpha = sealAlpha), h * 0.1f, seal)
            drawFlower(
                seal, h * 0.065f,
                colors.sealMark.copy(alpha = sealAlpha), colors.seal.copy(alpha = sealAlpha),
            )
        }
    }
}

/** The product wordmark, exactly "rosit". */
@Composable
fun RositWordmark(modifier: Modifier = Modifier) {
    Text(
        "rosit",
        style = RositTheme.type.wordmark,
        color = RositTheme.colors.accent,
        modifier = modifier.semantics { heading() },
    )
}
