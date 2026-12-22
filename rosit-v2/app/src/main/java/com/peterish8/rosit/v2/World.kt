package com.peterish8.rosit.v2

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** x, y and size of each star, as placed in the design. */
private val STARS = floatArrayOf(94f, -40f, 2.5f, 187f, -44f, 1.5f, 157f, 357f, 1.5f, 89f, 137f, 2f, 302f, 300f, 2f, 86f, 363f, 2f, 310f, -13f, 2f, 115f, 325f, 2f, 37f, 173f, 2.5f, 197f, -18f, 2.5f, 111f, 374f, 2f, 7f, 24f, 2f, 328f, 122f, 2.5f, 166f, 22f, 2.5f, 66f, 29f, 1.5f, 35f, 100f, 2f, 202f, 196f, 2f, 59f, 210f, 1.5f, 162f, -10f, 2.5f, 110f, 51f, 2f, 246f, -11f, 2f, 43f, -51f, 1.5f, 110f, 160f, 1.5f, 51f, 368f, 2f, 179f, -54f, 1.5f, 346f, 380f, 2f, 11f, 23f, 1.5f, 300f, 75f, 1.5f, 116f, -14f, 2.5f, 116f, 8f, 1.5f, 131f, -59f, 1.5f, 178f, 55f, 2f, 385f, 155f, 2.5f, 379f, 81f, 1.5f, 47f, -50f, 1.5f, 231f, 391f, 1.5f, 213f, 161f, 2f, 385f, -35f, 2f, 300f, 75f, 1.5f, 187f, 4f, 2.5f, 192f, -4f, 2.5f, 99f, 339f, 1.5f, 194f, -56f, 2f, 101f, 131f, 1.5f, 163f, 12f, 2f, 24f, 363f, 1.5f)
/** One whole day from top to bottom, for the month. */
private val DAY = longArrayOf(0xFF0D1530, 0xFF0C1533, 0xFF0D1636, 0xFF0E173A, 0xFF10193E, 0xFF121C42, 0xFF151F46, 0xFF18234B, 0xFF1C2750, 0xFF202C55, 0xFF24305A, 0xFF2B3660, 0xFF363E68, 0xFF454870, 0xFF555379, 0xFF635C81, 0xFF6D6286, 0xFF6E668B, 0xFF646C93, 0xFF51729D, 0xFF4176A5, 0xFF3A75A8, 0xFF3172A8, 0xFF296FA7, 0xFF246CA6, 0xFF286EA7, 0xFF417AAA, 0xFF6089AA, 0xFF7B92A3, 0xFF94928D, 0xFFB48C68, 0xFFCC824A, 0xFFD07149, 0xFFBB514A, 0xFF993D4F, 0xFF6B3055, 0xFF49254F, 0xFF321E44, 0xFF1D1839, 0xFF0E1332, 0xFF0A112F, 0xFF080F2C, 0xFF060D29, 0xFF060B27, 0xFF050A25, 0xFF050A22, 0xFF050A20, 0xFF050A1E).map { Color(it) }

private fun sky(colors: List<Color>, height: Float) = Brush.verticalGradient(colors, 0f, height)
private fun glow(radius: Float, vararg stops: Pair<Float, Color>) = Brush.radialGradient(*stops, center = Offset.Zero, radius = radius)
private fun c(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a * 255).roundToInt())

private val DODGE = if (Build.VERSION.SDK_INT >= 29) BlendMode.ColorDodge else BlendMode.Screen

private class Paints {
    val skies = listOf(Skies.Dusk, Skies.Dawn, Skies.Noon, Skies.Night).map { it.first() to sky(it, 600f) }
    val day = sky(DAY, 844f); val gold = sky(Skies.Golden, 844f)
    val after = glow(260f, 0f to c(226, 96, 112, .5f), .52f to c(150, 70, 140, .26f), 1f to c(90, 50, 130, 0f))
    val glow = glow(330f, 0f to c(255, 150, 70, .62f), .5f to c(250, 110, 70, .24f), 1f to c(230, 80, 80, 0f))
    val noon = glow(150f, 0f to Color.White, .29f to Color(0xFFFFFDF4), .33f to c(255, 250, 228, .62f), .48f to c(236, 244, 255, .26f), .72f to c(220, 236, 255, .09f), 1f to c(220, 236, 255, 0f))
    val moonHalo = glow(180f, .26f to c(214, 224, 255, .62f), .44f to c(176, 196, 255, .26f), .68f to c(150, 176, 255, .09f), 1f to c(150, 176, 255, 0f))
    val sunPath = glow(80f, 0f to c(255, 196, 130, .75f), .46f to c(230, 150, 96, .36f), 1f to c(160, 100, 70, 0f))
    val moonPath = glow(92f, 0f to c(214, 208, 190, .8f), .46f to c(196, 188, 168, .44f), 1f to c(170, 160, 140, 0f))
    val lowTop = Brush.verticalGradient(0f to c(40, 20, 62, .62f), .58f to c(40, 20, 62, .56f), 1f to c(40, 20, 62, 0f), startY = 0f, endY = 360f)
    val noonTop = Brush.verticalGradient(0f to c(10, 38, 104, .62f), .55f to c(10, 38, 104, .56f), 1f to c(10, 38, 104, 0f), startY = 0f, endY = 360f)
}

private fun DrawScope.ellipse(brush: Brush, rx: Float, ry: Float, x: Float, y: Float, alpha: Float, blend: BlendMode) {
    if (alpha <= 0f) return
    translate(x, y) { scale(1f, ry / rx, Offset.Zero) { drawCircle(brush, rx, Offset.Zero, alpha.coerceAtMost(1f), blendMode = blend) } }
}
private fun DrawScope.picture(image: ImageBitmap, x: Float, y: Float, w: Float, h: Float, alpha: Float, blend: BlendMode = BlendMode.SrcOver) {
    if (alpha <= 0f) return
    translate(x, y) { drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha.coerceAtMost(1f), blendMode = blend, filterQuality = FilterQuality.Medium) }
}

/**
 * One sky and one sea behind every screen. It is never swapped: a new screen only moves the camera and the light.
 * All numbers are the units of the design, 390 across.
 */
@Composable fun World(st: Stage) {
    val m = st.m
    val paints = remember { Paints() }
    val clouds = listOf(R.drawable.cloud_dusk, R.drawable.cloud_dawn, R.drawable.cloud_noon, R.drawable.cloud_night).map { ImageBitmap.imageResource(it) }
    val seas = listOf(R.drawable.sea_dusk, R.drawable.sea_dawn, R.drawable.sea_noon, R.drawable.sea_night).map { ImageBitmap.imageResource(it) }
    val sun = ImageBitmap.imageResource(R.drawable.sun_low)
    val moon = ImageBitmap.imageResource(R.drawable.moon)
    val stroke = remember { Stroke(1.5f) }
    fun sea() = 464f + max(0f, st.h - 844f)
    fun camera() = m["wy"] + st.live * wave(m.t, .42) * 1.6f
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            m.beat; m.tick
            if (st.covered) { if (m["scrim"] > .995f) drawRect(Color(0xFF050A1E)); return@Canvas }
            val t = m.t; val live = st.live; val wide = size.width / density / 390f
            fun DrawScope.unit(draw: DrawScope.() -> Unit) = scale(density, density, Offset.Zero) { draw() }
            fun DrawScope.span(draw: DrawScope.() -> Unit) = unit { scale(wide, 1f, Offset.Zero) { draw() } }
            val weights = floatArrayOf(1f, m["dawn"], m["noon"], m["night"])
            translate(0f, camera() * density) {
                span {
                    paints.skies.forEachIndexed { i, (top, brush) -> if (weights[i] > .004f) {
                        drawRect(top, Offset(0f, -320f), Size(390f, 321f), weights[i])
                        drawRect(brush, Offset.Zero, Size(390f, 601f), weights[i])
                    } }
                    if (weights[3] > .01f) for (i in 0 until STARS.size / 3) {
                        val a = (weights[3] * 2.6f - 1.6f * ((i * 7) % 11) / 10f).coerceIn(0f, 1f) * (.55f + live * .45f * wave(t, .5 + (i % 7) * .13, i * 2.1)) * (.35f + (i % 4) * .2f)
                        if (a > 0f) drawCircle(Color(0xFFE6ECFF), STARS[i * 3 + 2] / 2, Offset(STARS[i * 3] + STARS[i * 3 + 2] / 2, STARS[i * 3 + 1] + STARS[i * 3 + 2] / 2), a)
                    }
                }
                // These two stay with the screen, so words on them are always readable.
                span { translate(0f, -m["wy"] - 30) {
                    val low = m["lowt"] * (1 - m["noon"]) * (1 - .8f * m["night"]); val noon = m["noon"] * (1 - m["night"])
                    if (low > 0f) drawRect(paints.lowTop, Offset.Zero, Size(390f, 360f), low.coerceAtMost(1f))
                    if (noon > 0f) drawRect(paints.noonTop, Offset.Zero, Size(390f, 360f), noon.coerceAtMost(1f))
                } }
                unit { translate((size.width / density - 390f) / 2, 0f) {
                    val sx = 195 + m["sunx"]; val sy = m["sun"] + live * wave(t, .16) * 2.4f
                    ellipse(paints.after, 260f, 210f, 195f, 600f, m["after"], BlendMode.Screen)
                    ellipse(paints.glow, 330f, 190f, sx, 600f, m["glow"] * (.94f + live * .06f * wave(t, .5)), BlendMode.Screen)
                    if (sy < 860f) {
                        val r = 512 * (1.1f + live * (.07f * wave(t, .45) + .03f * wave(t, 1.1, 2.0)) + .22f * st.voice)
                        picture(sun, sx - r / 2, sy - r / 2, r, r, .34f + live * .12f * wave(t, .6, 1.0) + .35f * st.voice, BlendMode.Screen)
                        val b = 1 + live * (.008f * wave(t, .7) + .05f * st.voice)
                        picture(sun, sx - 256 * b, sy - 256 * b, 512 * b, 512 * b, 1f)
                        if (m["noon"] > 0f) translate(sx, sy) { scale(b, b, Offset.Zero) { drawCircle(paints.noon, 150f, Offset.Zero, m["noon"].coerceAtMost(1f)) } }
                    }
                    val mx = 195 + m["moonx"]; val my = m["moon"] + live * wave(t, .21, 1.0) * 2; val up = ((690 - my) / 120).coerceIn(0f, 1f)
                    if (up > 0f) {
                        val s = 1 + live * (.04f * wave(t, .45) + .3f * st.voice + .2f * st.beat)
                        translate(mx, my) { scale(s, s, Offset.Zero) { drawCircle(paints.moonHalo, 180f, Offset.Zero, (up * (.62f + live * .08f * wave(t, .6) + .4f * st.voice + .35f * st.beat)).coerceIn(0f, 1f)) } }
                        // The call: two rings leave the moon.
                        val ring = m["mr"] * live
                        if (ring > .01f) for (i in 0..1) { val u = frac(t / 2.6 + i / 2.0); drawCircle(c(222, 230, 255, .9f), 200 * (.36f + .86f * (1 - (1 - u).pow(2))), Offset(195f, my), (ring * sin(u * PI.toFloat()) * (1 - u) * .75f).coerceIn(0f, 1f), stroke) }
                        val b = 152 * (1 + live * (.006f * wave(t, .7) + .045f * st.voice + .03f * st.beat)); val shake = live * st.beat * wave(t, 34.0) * .8f
                        picture(moon, mx + shake - b / 2, my - b / 2, b, b, 1f)
                    }
                } }
                span {
                    // Clouds cross the sky and back, a few units in a minute.
                    val drift = live * 9 * wave(t, .035)
                    clipRect(0f, 0f, 390f, 600f) { listOf(m["dusk"], m["dawn"], m["noon"], m["night"]).forEachIndexed { i, a -> if (a > .004f) picture(clouds[i], drift - 12, 0f, 414f, 600f, a) } }
                    drawRect(Color(0xFF120A16), Offset(0f, 600f), Size(390f, sea()))
                    seas.forEachIndexed { i, s -> if (weights[i] > .004f) picture(s, 0f, 600f, 390f, sea(), weights[i]) }
                }
            }
        }
        if (st.live > 0f) {
            val phase by remember { derivedStateOf { m.tick
                when { m["day"] > .98f || m["gold"] > .98f || m["scrim"] > .98f || st.covered -> -1; m["night"] > .98f -> 3; m["night"] > .02f -> -1; m["noon"] > .98f -> 2; m["noon"] > .02f -> -1; m["dawn"] > .98f -> 0; m["dawn"] > .02f -> -1; else -> 1 } } }
            if (phase >= 0) Box(Modifier.fillMaxSize().offset(y = 600.dp).graphicsLayer { m.beat; translationY = camera() * density }.height(sea().dp)) { SeaFilm(phase, .4f + 1.2f * st.energy) }
        }
        Canvas(Modifier.fillMaxSize()) {
            m.beat; m.tick
            if (st.covered) { if (m["scrim"] > .995f) drawRect(Color(0xFF050A1E)); return@Canvas }
            val t = m.t; val live = st.live; val wide = size.width / density / 390f; val tall = size.height / density
            scale(density, density, Offset.Zero) {
                translate((size.width / density - 390f) / 2, camera()) { clipRect(-600f, 600f, 1000f, 600f + sea()) {
                    ellipse(paints.sunPath, 80f, 400f, 195 + m["sunx"], 600f, m["glow"] * .8f + m["noon"] * .3f, DODGE)
                    val my = m["moon"] + live * wave(t, .21, 1.0) * 2; val up = ((690 - my) / 120).coerceIn(0f, 1f)
                    ellipse(paints.moonPath, 92f, 420f, 195 + m["moonx"], 600f, up * (.8f + live * .1f * wave(t, .5) + .25f * st.beat), DODGE)
                } }
                scale(wide, tall / 844, Offset.Zero) {
                    if (m["day"] > .004f) drawRect(paints.day, Offset.Zero, Size(390f, 844f), min(1f, m["day"]))
                    if (m["gold"] > .004f) drawRect(paints.gold, Offset.Zero, Size(390f, 844f), min(1f, m["gold"]))
                    if (m["scrim"] > .004f) drawRect(Color(0xFF050A1E), Offset.Zero, Size(390f, 844f), min(1f, m["scrim"]))
                }
            }
        }
    }
}
