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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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

private fun streak(middle: Color, soft: Color, end: Color) = Brush.horizontalGradient(0f to end, .28f to soft, .5f to middle, .72f to soft, 1f to end, startX = -1f, endX = 1f)

/** What the hour does to every colour: hour, red, green, blue, strength in hundredths. Between two of them it is mixed, so every half hour looks its own. */
private val HOURS = floatArrayOf(0f, 4f, 6f, 24f, 40f, 2f, 18f, 24f, 74f, 18f, 4f, 58f, 46f, 116f, 32f, 5.2f, 120f, 80f, 130f, 11f, 6.5f, 255f, 170f, 130f, 11f, 8f, 255f, 214f, 170f, 15f, 9.5f, 255f, 240f, 214f, 9f, 11f, 140f, 200f, 255f, 8f, 12.5f, 255f, 255f, 255f, 15f,
    14f, 140f, 186f, 240f, 14f, 15.5f, 255f, 226f, 170f, 14f, 16.75f, 255f, 190f, 110f, 19f, 18f, 255f, 120f, 70f, 13f, 19f, 170f, 60f, 110f, 15f, 20f, 74f, 46f, 132f, 26f, 21.5f, 28f, 34f, 100f, 16f, 23f, 10f, 14f, 50f, 27f, 24f, 4f, 6f, 24f, 40f)
internal fun toneAt(hour: Float): Color {
    val h = ((hour % 24) + 24) % 24; var i = 0; while (HOURS[i + 5] < h) i += 5
    val u = ((h - HOURS[i]) / (HOURS[i + 5] - HOURS[i])).coerceIn(0f, 1f); fun at(k: Int) = HOURS[i + k] + (HOURS[i + 5 + k] - HOURS[i + k]) * u
    return Color(at(1) / 255, at(2) / 255, at(3) / 255, at(4) / 100)
}
private val DODGE = if (Build.VERSION.SDK_INT >= 29) BlendMode.ColorDodge else BlendMode.Screen

private class Paints {
    val skies = listOf(Skies.Dusk, Skies.Dawn, Skies.Noon, Skies.Night).map { it.first() to sky(it, 600f) }
    val day = sky(DAY, 844f); val gold = sky(Skies.Golden, 844f)
    val after = glow(260f, 0f to c(226, 96, 112, .5f), .52f to c(150, 70, 140, .26f), 1f to c(90, 50, 130, 0f))
    val glow = glow(330f, 0f to c(255, 150, 70, .62f), .5f to c(250, 110, 70, .24f), 1f to c(230, 80, 80, 0f))
    val noon = glow(150f, 0f to Color.White, .29f to Color(0xFFFFFDF4), .33f to c(255, 250, 228, .62f), .48f to c(236, 244, 255, .26f), .72f to c(220, 236, 255, .09f), 1f to c(220, 236, 255, 0f))
    val moonHalo = glow(180f, .26f to c(214, 224, 255, .62f), .44f to c(176, 196, 255, .26f), .68f to c(150, 176, 255, .09f), 1f to c(150, 176, 255, 0f))
    // One unit wide each way, stretched where the light falls.
    val sunPath = streak(c(255, 190, 122, .74f), c(226, 144, 92, .3f), c(160, 100, 70, 0f))
    val moonPath = streak(c(206, 210, 214, .72f), c(176, 184, 204, .28f), c(150, 160, 190, 0f))
    /** Far water lies in the same air as the sky above it, so there is no line where they meet. */
    val haze = listOf(Skies.Dusk, Skies.Dawn, Skies.Noon, Skies.Night).map { it.last().let { far -> Brush.verticalGradient(0f to far.copy(alpha = .92f), .12f to far.copy(alpha = .5f), .45f to far.copy(alpha = .16f), 1f to far.copy(alpha = 0f), startY = 0f, endY = 84f) } }
    /** Away from the light the water is darker. */
    val shade = Brush.horizontalGradient(0f to c(4, 6, 22, 1f), .3f to c(4, 6, 22, .62f), .5f to c(4, 6, 22, 0f), .7f to c(4, 6, 22, .62f), 1f to c(4, 6, 22, 1f), startX = -390f, endX = 390f)
    val lowTop = Brush.verticalGradient(0f to c(40, 20, 62, .62f), .58f to c(40, 20, 62, .56f), 1f to c(40, 20, 62, 0f), startY = 0f, endY = 360f)
    val noonTop = Brush.verticalGradient(0f to c(10, 38, 104, .62f), .55f to c(10, 38, 104, .56f), 1f to c(10, 38, 104, 0f), startY = 0f, endY = 360f)
}

private fun DrawScope.ellipse(brush: Brush, rx: Float, ry: Float, x: Float, y: Float, alpha: Float, blend: BlendMode) {
    if (alpha <= 0f) return
    translate(x, y) { scale(1f, ry / rx, Offset.Zero) { drawCircle(brush, rx, Offset.Zero, alpha.coerceAtMost(1f), blendMode = blend) } }
}
private fun DrawScope.picture(image: ImageBitmap, x: Float, y: Float, w: Float, h: Float, alpha: Float, blend: BlendMode = BlendMode.SrcOver, colours: ColorFilter? = null) {
    if (alpha <= 0f) return
    translate(x, y) { drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha.coerceAtMost(1f), colorFilter = colours, blendMode = blend, filterQuality = FilterQuality.Medium) }
}

/** Where the light lies on the water: narrow under the sun or the moon, wider and more broken the nearer it comes, with single waves that catch it for a moment. */
private fun DrawScope.path(brush: Brush, spark: Color, x: Float, sea: Float, t: Double, live: Float, alpha: Float, broad: Float) {
    if (alpha < .01f) return
    val bands = 54
    for (i in 0 until bands) {
        val a = i / bands.toFloat(); val b = (i + 1) / bands.toFloat(); val from = sea * a.pow(1.7f); val to = sea * b.pow(1.7f)
        val near = from / sea; val sway = live * wave(t, 1.1 - .7 * near, i * 1.9) + .6f * wave(0.0, 1.0, i * 2.7)
        val half = broad * (24 + 150 * near.pow(.8f)) * (1 + .26f * sway); val aside = (2 + 13 * near) * (live * wave(t, .8 - .4 * near, i * 1.3) + .5f * wave(0.0, 1.0, i * 4.1))
        translate(x + aside, 600f + from) { scale(half, 1f, Offset.Zero) { drawRect(brush, Offset(-1f, 0f), Size(2f, to - from + .3f), (alpha * (1 - .62f * near) * (.82f + .18f * sway)).coerceIn(0f, 1f), blendMode = DODGE) } }
    }
    for (i in 0 until 90) {
        val u = frac(i * .6180339887); val near = u.toFloat().pow(1.6f) * .86f; val v = frac(i * .7548776662).toFloat() * 2 - 1
        val shine = (.5f + .5f * wave(t * (.4f + .6f * live), .9 + (i % 7) * .23, i * 2.4)).pow(9)
        val rx = .8f + 6.5f * near; val a = alpha * shine * (1 - v * v) * (.95f - .4f * near); if (a < .02f) continue
        drawOval(spark, Offset(x + v * broad * (26 + 150 * near.pow(.8f)) - rx, 602f + sea * near), Size(2 * rx, .8f + 1.7f * near), a.coerceAtMost(1f), blendMode = BlendMode.Plus)
    }
}

/**
 * One sky and one sea behind every screen. It is never swapped: a new screen only moves the camera and the light.
 * All numbers are the units of the design, 390 across.
 */
@Composable fun World(st: Stage) {
    val m = st.m
    val paints = remember { Paints() }
    val clouds = listOf(R.drawable.cloud_dusk, R.drawable.cloud_dawn, R.drawable.cloud_noon, R.drawable.cloud_night).map { ImageBitmap.imageResource(it) }
    val sea = ImageBitmap.imageResource(R.drawable.sea)
    val sun = ImageBitmap.imageResource(R.drawable.sun_low)
    val moon = ImageBitmap.imageResource(R.drawable.moon)
    val stroke = remember { Stroke(1.5f) }
    fun sea() = 464f + max(0f, st.h - 844f)
    /** A screen may show another light than the hour has. The tint of the hour then stays away. */
    fun fits() = (1 - m[if (((m["hr"] % 24) + 24) % 24 in 5.6f..18.7f) "night" else "noon"]).coerceIn(0f, 1f)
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
                span { drawRect(toneAt(m["hr"]), Offset(0f, -320f), Size(390f, 921f), fits()) }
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
                        // Whoever is calling is laid into the moon, three parts photo to two parts moon, up to its edge.
                        val on = m["face"].coerceIn(0f, 1f); val face = if (on > .01f) st.caller else null
                        if (face != null) { val r = b * .386f; clipPath(Path().apply { addOval(Rect(Offset(mx + shake, my), r)) }) { picture(face, mx + shake - r, my - r, 2 * r, 2 * r, on * .6f) } }
                    }
                } }
                span {
                    // Clouds cross the sky and back, a few units in a minute.
                    val drift = live * 9 * wave(t, .035)
                    clipRect(0f, 0f, 390f, 600f) { listOf(m["dusk"], m["dawn"], m["noon"], m["night"]).forEachIndexed { i, a -> if (a > .004f) picture(clouds[i], drift - 12, 0f, 414f, 600f, a) } }
                    drawRect(Color(0xFF120A16), Offset(0f, 600f), Size(390f, sea()))
                    picture(sea, 0f, 600f, 390f, sea(), 1f, colours = ColorFilter.colorMatrix(ColorMatrix(seaMatrix(m["dawn"], m["noon"], m["night"]))))
                }
            }
        }
        if (st.live > 0f) {
            // One film of one sea, coloured for this very moment, so it moves at every hour and through every change of light.
            val seen by remember { derivedStateOf { m.tick; !(m["day"] > .98f || m["gold"] > .98f || m["scrim"] > .98f || st.covered) } }
            if (seen) Box(Modifier.fillMaxSize().offset(y = 600.dp).graphicsLayer { m.beat; translationY = camera() * density }.height(sea().dp)) { SeaFilm(.4f + 1.2f * st.energy) { m.tick; seaMatrix(m["dawn"], m["noon"], m["night"]) } }
        }
        Canvas(Modifier.fillMaxSize()) {
            m.beat; m.tick
            if (st.covered) { if (m["scrim"] > .995f) drawRect(Color(0xFF050A1E)); return@Canvas }
            val t = m.t; val live = st.live; val wide = size.width / density / 390f; val tall = size.height / density
            scale(density, density, Offset.Zero) {
                translate((size.width / density - 390f) / 2, camera()) { clipRect(-600f, 600f, 1000f, 600f + sea()) {
                    val my = m["moon"] + live * wave(t, .21, 1.0) * 2; val up = ((690 - my) / 120).coerceIn(0f, 1f); val sunny = m["glow"].coerceIn(0f, 1f); val noon = m["noon"].coerceIn(0f, 1f)
                    drawRect(toneAt(m["hr"]), Offset(-600f, 600f), Size(1600f, sea()), fits())
                    val lx = 195 + (if (up > .5f) m["moonx"] else m["sunx"])
                    translate(lx, 600f) { drawRect(paints.shade, Offset(-900f, 0f), Size(1800f, sea()), (.5f * max(up, sunny) * (1 - .8f * noon)).coerceIn(0f, 1f)) }
                    path(paints.sunPath, Color(0xFFFFE2B4), 195 + m["sunx"], sea(), t, live, (sunny * .95f + noon * .3f).coerceAtMost(1f), 1f + .9f * noon)
                    path(paints.moonPath, Color(0xFFF2F4FF), 195 + m["moonx"], sea(), t + 40, live, up * (.86f + .14f * st.beat), .82f)
                    val far = floatArrayOf(1f, m["dawn"], m["noon"], m["night"])
                    translate(0f, 600f) { paints.haze.forEachIndexed { i, brush -> val left = far.drop(i + 1).fold(1f) { all, w -> all * (1 - w.coerceIn(0f, 1f)) } * far[i].coerceIn(0f, 1f); if (left > .004f) drawRect(brush, Offset(-600f, 0f), Size(1600f, 84f), left) } }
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
