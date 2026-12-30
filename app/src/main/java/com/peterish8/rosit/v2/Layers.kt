package com.peterish8.rosit.v2

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.sin

/** Graphics-memory pictures draw without a copy; tests need ordinary ones. */
internal var hardwarePictures = true

/** One decoded picture with everything needed to paint it round-cornered in a single pass. */
class Picture(val bitmap: Bitmap) {
    private val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).also { it.shader = shader }
    val ratio = bitmap.width / bitmap.height.toFloat()
    init { bitmap.setHasMipMap(true) }
    /** Paints the box; the picture itself is [cw] wide, its top left at [ox],[oy]. */
    fun paint(canvas: android.graphics.Canvas, w: Float, h: Float, r: Float, cw: Float, ox: Float, oy: Float, alpha: Float) {
        val s = cw / bitmap.width
        matrix.setScale(s, s); matrix.postTranslate(ox, oy); shader.setLocalMatrix(matrix)
        paint.shader = shader; paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
    }
}
private class Fade {
    private val matrix = Matrix(); private var tint = 0; private var shader: LinearGradient? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    fun paint(canvas: android.graphics.Canvas, color: Int, w: Float, h: Float, r: Float, alpha: Float) {
        if (shader == null || tint != color) {
            tint = color; val c = color and 0xFFFFFF; fun a(x: Float) = ((x * 255).roundToInt() shl 24) or c
            shader = LinearGradient(0f, 0f, 0f, 1f, intArrayOf((97 shl 24), 0, a(0f), a(.72f), a(1f), a(1f)), floatArrayOf(0f, .24f, .48f, .76f, .95f, 1f), Shader.TileMode.CLAMP)
        }
        matrix.setScale(1f, h); shader!!.setLocalMatrix(matrix); paint.shader = shader; paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
    }
}

/** Decodes each photo once at the size it is seen, and once more, larger, when it opens. */
@Composable fun Decode(st: Stage) {
    val context = LocalContext.current
    for (p in st.sprites) key(p.key) {
        LaunchedEffect(p.model, p.big, p.mid) {
            val model = p.model ?: run { p.picture = null; return@LaunchedEffect }
            if (model is Bitmap) { p.picture = Picture(model); return@LaunchedEffect }
            val side = if (p.big) 1600 else if (p.mid) 800 else 420
            val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(model).size(side, side).allowHardware(hardwarePictures).build())
            val made = if (result is SuccessResult) runCatching { result.image.toBitmap() }.getOrNull() else null
            if (made != null) { if (p.shownModel != null && p.shownModel != model && p.picture != null) st.swapped(p); p.picture = Picture(made); p.shownModel = model; p.failed = null }
            // Never the photo before it in its place. One that was already here, only smaller, stays.
            else if (p.shownModel != model) { p.picture = null; p.shownModel = null; p.failed = model }
        }
    }
}

/** One movement shared by every piece of the card, turning around its middle. */
fun DrawScope.lean(st: Stage, draw: DrawScope.() -> Unit) {
    val m = st.m; val k = m["sg"]
    if (k < .002f) { draw(); return }
    val live = if (st.still) 0f else 1f; val x = m["gx"]; val cy = 318 + st.dy / 2; val s = 1 + (m["gs"] - 1) * k
    val a = k * (x * .045f + m["gr"] + live * .7f * wave(m.t, .8)); val z = s * (1 - k * min(.06f, abs(x) * .0004f))
    withTransform({
        translate(195 + k * x * .62f, cy + k * (live * 3.2f * wave(m.t, 1.15) - abs(x) * .05f)); rotate(a, Offset.Zero); scale(z, z, Offset.Zero); translate(-195f, -cy)
    }) { draw() }
}
private fun DrawScope.units(draw: DrawScope.() -> Unit) = scale(density, density, Offset.Zero) { draw() }

@Composable fun SheetLayer(st: Stage) {
    val dusk = remember { Brush.verticalGradient(Skies.Dusk, 0f, 844f) }; val night = remember { Brush.verticalGradient(Skies.Night, 0f, 844f) }
    Canvas(Modifier.fillMaxSize()) {
        val m = st.m; m.tick; if (st.s == "share") m.beat
        val o = m["sho"]; if (o < .01f) return@Canvas
        val lift = m["sc"] * (528 + st.ly) * min(1f, m["pf_m:${st.last}"])
        val y = max(min(-40f, m["shy"]), m["shy"] - lift) + 380 * m["vw"] + if (st.s == "home") m["hd"] else 0f
        val size = Size(m["shw"], m["shh"] + lift + st.foot); val r = CornerRadius(max(0f, m["shr"]))
        units { lean(st) { translate(m["shx"], y) {
            val a = o.coerceIn(0f, 1f)
            drawRoundRect(Color((m["sc0"] ).coerceIn(0f, 1f), m["sc1"].coerceIn(0f, 1f), m["sc2"].coerceIn(0f, 1f)), Offset.Zero, size, r, alpha = a)
            if (m["csky"] > .004f) drawRoundRect(dusk, Offset.Zero, size, r, a * m["csky"].coerceIn(0f, 1f))
            if (m["cnight"] > .004f) drawRoundRect(night, Offset.Zero, size, r, a * m["cnight"].coerceIn(0f, 1f))
        } } }
    }
}

private fun DrawScope.inList(st: Stage, list: String?, draw: DrawScope.() -> Unit) {
    if (list != "home") return draw()
    val top = st.recentTop + st.m["hd"]
    clipRect(0f, top, 390f, top + st.recentHeight, block = draw)
}

@Composable fun PhotoLayer(st: Stage) {
    val fade = remember { Fade() }
    val blank = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Canvas(Modifier.fillMaxSize()) {
        val m = st.m; m.tick; if (st.s == "letter" || st.s == "share") m.beat
        // Anything filling the screen is on top; then by the order of its screen.
        units { for (z in 3..9) for (p in st.sprites) if ((if (p.f.x > .02f) 8 else p.z) == z) {
            // A cover slides under the top of its page, like the words beside it. On its way to another page it is whole.
            if (p.top > 0 && p.key.startsWith("k:")) clipRect(-400f, min(p.top, p.y.x), 800f, 4000f) { photo(st, p, fade, blank) } else inList(st, p.list) { photo(st, p, fade, blank) }
        } }
    }
}

private val SPOT = FloatArray(4)
private fun DrawScope.photo(st: Stage, p: Sprite, fade: Fade, blank: Paint) {
    val m = st.m; var o = p.o.x; if (o < .01f) return
    val story = st.s == "stories" && st.storyDetail && p.key == "m:${st.storyFocus?.id}"
    val mine = !story && p.key == "m:${st.last}"
    if (story && st.storyMode == 2) return
    val ff = p.f.x; val up = if (mine) m["sc"] else 0f; val vw = if (mine) m["vw"] else if (story) m["story_open"] else 0f
    val w = max(1f, p.w.x); val h = max(1f, p.h.x); val tall = if (story) h + (st.h + st.foot - h) * vw else h + (st.h + st.foot - 470 - st.ly) * vw * ff
    val x = p.x.x + st.nudgeX(p.key); val y = p.y.x - st.offset(p.list) - (if (story) p.y.x * vw else up * (480 + st.ly)) + if (story) 0f else st.nudgeY(p)
    if (y > st.h + 60 || y + tall < -60) return
    if (p.top > 0 && !p.key.startsWith("k:")) o *= ((y + 24 - p.top) / 24).coerceIn(0f, 1f)
    // Round all the way: the corners only melt once the photo is touching the edges of the screen.
    val gap = (maxOf(x, 390 - x - w, p.y.x) / 46).coerceIn(0f, 1f); val melt = 1 - ff + ff * gap * gap * (3 - 2 * gap); val r = min(p.r.x, w / 2).coerceAtLeast(0f) * melt
    val at = if (st.onCard(p.key)) SPOT.also { it[0] = x + w / 2; it[1] = y + tall / 2; it[2] = 1f; it[3] = 1f } else st.drawn(x + w / 2, y + tall / 2, SPOT); o *= at[3] * st.passing(p.key); if (o < .01f) return; val inX = at[0] - w / 2; val inY = at[1] - tall / 2; val size = at[2]
    lean(st) { withTransform({ translate(inX, inY); if (size < 1f) scale(size, size, Offset(w / 2, tall / 2)); rotate(p.a.x, Offset(w / 2, tall / 2)) }) {
        val canvas = drawContext.canvas.nativeCanvas; val pic = p.picture; val alpha = o.coerceIn(0f, 1f)
        if (pic == null || pic.ratio <= 0f) {
            blank.color = p.tint; blank.alpha = (alpha * 255).roundToInt(); canvas.drawRoundRect(0f, 0f, w, tall, r, r, blank)
            // A memory without a photo is a few lines of writing.
            if (p.model == null && ff < .5f) for (i in 0..2) drawRoundRect(Color.White, Offset(w * .28f, h * (.36f + .12f * i)), Size(w * (if (i == 2) .26f else .44f), max(1.5f, h * .035f)), CornerRadius(4f), alpha = .62f * alpha)
        } else {
            val reel = mine && st.reel
            fun put(q: Picture, a: Float, drift: Float) {
                // In a reel each photo comes slowly closer, the same in the small view and the full one; a pinch takes that over.
                val near = if (reel) 1 + drift * .011f * ff * (1 - (abs(m["zm"] - 1) * 5).coerceAtMost(1f)) else 1f
                val sway = if (reel) 0f else st.live * .03f * wave(m.t, .22)
                val live = if (ff > .01f) max(ff, .6f) * (.045f + sway) * (if (reel) 1 - (abs(m["zm"] - 1) * 5).coerceAtMost(1f) else 1 - vw) else 0f
                if (vw > .001f && ff > .5f) {
                    val cw = max(w, tall * q.ratio) * (1 + (m["zm"] - 1) * vw) * (1 + live) * near; val ch = cw / q.ratio
                    if (cw < w - .5f || ch < tall - .5f) { blank.color = 0xFF05060C.toInt(); blank.alpha = (a * 255).roundToInt(); canvas.drawRoundRect(0f, 0f, w, tall, r, r, blank) }
                    val iw = min(w, cw); val ih = min(tall, ch); val ix = (w - iw) / 2; val iy = (tall - ih) / 2
                    canvas.save(); canvas.translate(ix, iy); q.paint(canvas, iw, ih, r, cw, (w - cw) / 2 + m["zx"] * vw - ix, (tall - ch) / 2 + m["zy"] * vw - iy, a); canvas.restore()
                } else {
                    val cw = max(w, tall * q.ratio) * (1 + live) * near; q.paint(canvas, w, tall, r, cw, (w - cw) / 2 + (if (reel) m["zx"].coerceIn(-8f, 8f) * ff else 0f), (tall - cw / q.ratio) / 2, a)
                }
            }
            val mix = if (p.before != null) m["mix_${p.key}"] else 1f
            val now = if (reel) st.drift else 0f
            if (mix < .99f) p.before?.let { put(it, alpha, p.was + now) } else { p.before = null; p.softBefore = null }
            put(pic, alpha * mix.coerceIn(0f, 1f), now)
        }
        val shade = ff * (1 - vw)
        if (shade > .004f) fade.paint(canvas, p.tint, w, tall + .5f, r, alpha * shade.coerceIn(0f, 1f))
    } }
}

/** Real frost: the photo that is behind, soft, seen through dark glass. Only drawn over the letter's own photo. */
fun Modifier.frost(st: Stage, x: () -> Float, y: () -> Float, radius: () -> Float, tint: Color) = drawBehind {
    val m = st.m; m.tick; if (st.s == "letter") m.beat
    val r = radius() * density; val p = st.sprites.firstOrNull { it.key == "m:${st.last}" }; val soft = p?.soft()
    if (soft != null && p.o.x > .5f && p.w.x > 380f && m["sc"] < .7f) {
        val vw = m["vw"]; val h = p.h.x + (st.h + st.foot - 470 - st.ly) * vw;
        fun put(soft: Picture, a: Float) { val cw = max(p.w.x, h * soft.ratio) * 1.045f * (1 + (m["zm"] - 1) * vw)
        soft.paint(drawContext.canvas.nativeCanvas, size.width, size.height, r, cw * density, ((p.w.x - cw) / 2 + m["zx"] * vw + p.x.x - x()) * density, ((h - cw / soft.ratio) / 2 + m["zy"] * vw + p.y.x - m["sc"] * (480 + st.ly) - y()) * density, a) }
        val old = p.softBefore; if (old != null) put(old, 1f); put(soft, if (old != null) m["mix_${p.key}"].coerceIn(0f, 1f) else 1f)
    }
    drawRoundRect(tint, cornerRadius = CornerRadius(r))
    drawRoundRect(Color.White.copy(alpha = .16f), Offset(density / 2, density / 2), Size(size.width - density, size.height - density), CornerRadius(r - density / 2), Stroke(density))
}

private val TITLE = style(34f, 42f, track = -.02f)
@Composable fun NameLayer(st: Stage, words: String, date: String) {
    val measurer = rememberTextMeasurer(64); val unit = remember { Density(1f, 1f) }
    for (n in st.names) key(n.key) { val made = remember(n.text) { measurer.measure(n.text, TITLE, TextOverflow.Clip, false, 1, density = unit) }; SideEffect { n.layout = made } }
    val plan = if (st.s == "share") st.card() else null
    val kept = remember { arrayOfNulls<Any>(2) }
    if (plan != null) { val w = plan.words.w; val n = plan.words.n
        kept[0] = remember(words, w, n) { measurer.words(words, w, n, unit) }; kept[1] = remember(date) { measurer.measure(date, style(13f, 18f, 500), maxLines = 1, softWrap = false, density = unit) } }
    val ink = plan?.ink ?: Color.White; val soft = plan?.soft ?: Color.White
    Canvas(Modifier.fillMaxSize()) {
        val m = st.m; m.tick; if (st.s == "share") m.beat
        units {
            for (n in st.names) {
                val made = n.layout ?: continue; val o = n.o.x * st.passing(n.key); if (o < .01f) continue
                val mine = n.key == "m:${st.last}"
                val y = n.y.x - st.offset(n.list) - (if (mine) m["sc"] * (290 + st.ly) - m["vw"] * 480 else 0f) + if (st.s == "home") m["hd"] else 0f
                if (y > st.h + 50 || y < -60) continue
                val wide = made.size.width.toFloat(); val fit = min(1f, max(.62f, n.room / wide)); val s = n.s.x / 34 * fit
                val seen = if (n.list != null) ((y - 128) / 20).coerceIn(0f, 1f) else 1f
                inList(st, n.list) { lean(st) { withTransform({ translate(n.x.x + st.nudgeX(n.key), y + (1 - fit) * 21 * n.s.x / 34); scale(s, s, Offset.Zero) }) {
                    val color = if (mine && plan != null) ink else Color.White; val alpha = (o * seen).coerceIn(0f, 1f); val room = n.room / fit
                    if (wide <= room + 1) drawText(made, color, alpha = alpha)
                    else drawText(made, Brush.horizontalGradient(0f to color, .88f to color, 1f to color.copy(alpha = 0f), startX = 0f, endX = room), alpha = alpha)
                } } }
            }
            (kept[0] as? TextLayoutResult)?.let { if (m["wdo"] > .01f) lean(st) { translate(m["wdx"], m["wdy"]) { drawText(it, ink, alpha = m["wdo"].coerceIn(0f, 1f)) } } }
            (kept[1] as? TextLayoutResult)?.let { if (m["dto"] > .01f) lean(st) { translate(m["dtx"], m["dty"]) { drawText(it, soft, alpha = m["dto"].coerceIn(0f, 1f)) } } }
        }
    }
}
private fun TextMeasurer.words(text: String, w: Float, n: Int, unit: Density) = measure(text, style(14f, 20f, 500), TextOverflow.Ellipsis, true, n, Constraints(maxWidth = w.roundToInt()), density = unit)

/** The card itself, four times as sharp as on screen, from the same plan that draws it there. */
fun renderCard(plan: CardPlan, photo: Bitmap?, tint: Int, title: String, words: String, date: String, measurer: TextMeasurer): Bitmap {
    val k = 4f; val out = Bitmap.createBitmap((plan.w * k).roundToInt(), (plan.h * k).roundToInt(), Bitmap.Config.ARGB_8888); val unit = Density(1f, 1f)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(unit, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(out)), Size(out.width.toFloat(), out.height.toFloat())) {
        scale(k, k, Offset.Zero) { translate(-plan.x, -plan.y) {
            val box = Size(plan.w, plan.h); val at = Offset(plan.x, plan.y); val r = CornerRadius(plan.r)
            drawRoundRect(plan.color, at, box, r)
            if (plan.sky > 0) translate(plan.x, plan.y) { drawRoundRect(Brush.verticalGradient(if (plan.sky == 1) Skies.Dusk else Skies.Night, 0f, 844f), Offset.Zero, box, r) }
            val p = plan.photo
            if (photo != null && p.o > 0) withTransform({ translate(p.x, p.y); rotate(p.a, Offset(p.w / 2, p.h / 2)) }) {
                val pic = Picture(photo); val canvas = drawContext.canvas.nativeCanvas; val cw = max(p.w, p.h * pic.ratio)
                pic.paint(canvas, p.w, p.h, p.r, cw, (p.w - cw) / 2, (p.h - cw / pic.ratio) / 2, 1f)
                if (p.f > 0) Fade().paint(canvas, tint, p.w, p.h, p.r, 1f)
            }
            if (plan.title.o > 0) { val made = measurer.measure(title, TITLE, softWrap = false, maxLines = 1, density = unit); val s = plan.title.s / 34 * min(1f, max(.62f, plan.title.w * 34 / plan.title.s / made.size.width))
                val room = plan.title.w / s; val short = if (made.size.width > room) measurer.measure(title, TITLE, TextOverflow.Ellipsis, false, 1, Constraints(maxWidth = room.roundToInt()), density = unit) else made
                withTransform({ translate(plan.title.x, plan.title.y); scale(s, s, Offset.Zero) }) { drawText(short, plan.ink) } }
            if (plan.words.o > 0) translate(plan.words.x, plan.words.y) { drawText(measurer.words(words, plan.words.w, plan.words.n, unit), plan.ink) }
            if (plan.date.o > 0) translate(plan.date.x, plan.date.y) { drawText(measurer.measure(date, style(13f, 18f, 500), maxLines = 1, softWrap = false, density = unit), plan.soft) }
        } }
    }
    return out
}

/** A yes or no about the springs. Checked as they move, but composed again only when the answer changes. */
@Composable fun Motion.seen(what: () -> Boolean): Boolean { val now by androidx.compose.runtime.rememberUpdatedState(what); return remember(this) { androidx.compose.runtime.derivedStateOf { tick; now() } }.value }

/** Sizes and places by springs, in the layout step only: nothing is composed again while it moves. */
fun Modifier.spot(m: Motion, x: () -> Float, y: () -> Float, w: () -> Float, h: () -> Float) = layout { measurable, _ ->
    m.tick
    val p = measurable.measure(Constraints.fixed((w() * density).roundToInt().coerceAtLeast(1), (h() * density).roundToInt().coerceAtLeast(1)))
    layout(p.width, p.height) { p.placeWithLayer(0, 0) { translationX = x() * density; translationY = y() * density } }
}

@Composable fun DayRing(st: Stage) = Canvas(Modifier.fillMaxSize()) {
    val m = st.m; m.tick; val o = m["ring"]
    if (o > .01f) units { drawCircle(Color.White, 23.5f, Offset(m["rx"], m["ry"]), o.coerceIn(0f, 1f), Stroke(3f)) }
}

@Composable fun Ripples(st: Stage) = Canvas(Modifier.fillMaxSize()) {
    val m = st.m; m.tick; val flash = m["flash"]
    st.ripple?.let { (x, y, at) -> m.beat; if (!st.still) units { for (i in 0..1) { val u = ((m.trip - at - i * .16) / 1.15).toFloat(); if (u in 0f..1f) drawCircle(Color(0xFFFFD9A0), 59 * (.3f + 2.2f * (1 - (1 - u).pow(3))), Offset(x, y), (1 - u) * (1 - u) * .8f, Stroke(2 * (.3f + 2.2f * (1 - (1 - u).pow(3))))) } } }
    if (flash > .004f) drawRect(Color(0xFFFFF3D6), alpha = flash.coerceIn(0f, 1f))
}

internal val BARS = FloatArray(28) { i -> (10 + abs(sin(i * 1.7f) * 17 + sin(i * .6f) * 11)).roundToInt().toFloat() }
@Composable fun PlayerBar(st: Stage, tape: Tape) {
    if (!st.m.seen { (st.m["po"] > .01f || st.m.spring("po").goal > 0f) && st.m["tl"] < .985f }) return
    val on = st.m.seen { st.m.spring("po").goal > 0f } && !st.tale.open
    val swell = remember { FloatArray(28) { 1f } }
    Row(Modifier.graphicsLayer { st.m.tick; val away = st.m["tl"]; translationX = (24 - 370 * away) * density; translationY = (st.m["pl"] + 170 * st.m["vw"]) * density; alpha = (st.m["po"] * (1 - away * .8f)).coerceIn(0f, 1f) }.size(342.dp, 60.dp)
        .frost(st, { 24f - 370f * st.m["tl"] }, { st.m["pl"] + 170f * st.m["vw"] }, { 30f }, GLASS),
        verticalAlignment = Alignment.CenterVertically) {
        Tap(if (tape.playing) "Pause" else "Play your voice", { tape.toggle() }, Modifier.size(60.dp), fill = Color.White, enabled = on && !st.view) { Glyph(if (tape.playing) Icon.Pause else Icon.Play, 28f, WHITE_INK) }
        // The waves are the whole recording from left to right: touch or drag them to be at that moment.
        val live = on && !st.view
        // A screen reader is told the place once a second; the picture follows every frame.
        var place by remember { mutableStateOf(0f) }; androidx.compose.runtime.LaunchedEffect(tape.playing, tape.at) { do { place = tape.progress; kotlinx.coroutines.delay(1000) } while (tape.playing) }
        Canvas(Modifier.offset(16.dp).size(224.dp, 60.dp).then(if (!live) Modifier else Modifier
            .semantics { contentDescription = "Place in your voice"; stateDescription = "${(place * 100).roundToInt()} percent"; progressBarRangeInfo = ProgressBarRangeInfo(place, 0f..1f); setProgress { tape.go(it); true } }
            .pointerInput(tape) { awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false); var dragging = false; val slop = viewConfiguration.touchSlop
                try { while (true) {
                    val point = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (point == null || point.isConsumed) break
                    val u = point.position.x / size.width; val way = point.position - down.position
                    if (!point.pressed) { point.consume(); st.feel(Touch.Tick); tape.go(u); break }
                    // Up and down belongs to the letter, or to Home.
                    if (!dragging && abs(way.y) > slop && abs(way.y) > abs(way.x)) break
                    if (!dragging && abs(way.x) > slop) { dragging = true; st.feel(Touch.Tick) }
                    if (dragging) { point.consume(); tape.hold(u) }
                } } finally { tape.drop() }
            } })) {
            if (tape.playing) st.m.beat
            val done = tape.progress
            for (i in 0 until 28) {
                val v = if (tape.playing && !st.still) .45f + .7f * abs(wave(st.m.t, 4.2, i * 1.3) * wave(st.m.t, 2.3, i * .7)) else 1f; swell[i] += (v - swell[i]) * .2f
                val h = BARS[i] * swell[i] * density; drawRoundRect(Color.White, Offset(i * 8 * density, (size.height - h) / 2), Size(3 * density, h), CornerRadius(2 * density), alpha = if (done > 0 && i / 28f <= done) 1f else .5f)
            }
        }
    }
}

@Composable fun NavPill(st: Stage, home: () -> Unit, look: () -> Unit, books: () -> Unit) {
    if (!st.m.seen { st.m["nav"] > .01f || st.m.spring("nav").goal > 0f }) return
    val on = st.m.seen { st.m.spring("nav").goal > 0 }
    Box(Modifier.graphicsLayer { st.m.tick; val n = st.m["nav"]; translationX = (87 - ASIDE * st.m["bk"]) * density; translationY = (750 + st.dy + (1 - n) * 40) * density; alpha = n.coerceIn(0f, 1f); scaleX = .9f + .1f * n; scaleY = scaleX }.size(216.dp, 68.dp).shelfDrag(st, books)
        .drawBehind {
            drawRoundRect(Color(60, 42, 58, 150), cornerRadius = CornerRadius(34 * density)); drawRoundRect(Color.White.copy(alpha = .13f), Offset(density / 2, density / 2), Size(size.width - density, size.height - density), CornerRadius(33.5f * density), Stroke(density))
            st.m.tick; drawCircle(Color.White.copy(alpha = .16f), 26 * density, Offset((38 + st.m["act"] * 140) * density, 34 * density))
        }) {
        Tap("Home", home, Modifier.at(10f, 6f).box(56f, 56f), enabled = on) { Glyph(Icon.Home, 26f) }
        Tap("Look back", look, Modifier.at(150f, 6f).box(56f, 56f), enabled = on) { Glyph(Icon.Calendar, 26f) }
    }
}

/** The screens that have the bar. */
private val BARRED = setOf("home", "all", "days", "buckets", "bucket", "month")
/** The one white button. It never leaves: it stretches, moves and changes its words. */
@Composable fun BigButton(st: Stage, name: String, enabled: Boolean, onClick: () -> Unit, books: () -> Unit, labels: List<Triple<String, (Stage) -> Boolean, @Composable () -> Unit>>) {
    val m = st.m
    // Where it is not shown it is not there either: a finger reaches what lies under it, like the voice of a letter.
    val gone = m.seen { m["bo"] < .01f && m.spring("bo").goal <= 0f }
    Box(Modifier.spot(m, { m["bx"] - ASIDE * m["bk"] }, { m["by"] }, { max(2f, m["bw"]) }, { max(2f, m["bh"]) }).then(if (!gone && st.s in BARRED) Modifier.shelfDrag(st, books) else Modifier).graphicsLayer { m.tick; if (st.s == "ring") m.beat; alpha = m["bo"].coerceIn(0f, 1f); val s = 1 + st.live * .05f * st.beat; scaleX = s; scaleY = s }.then(if (gone) Modifier.layout { what, room -> val p = what.measure(room); layout(p.width, p.height) { } } else Modifier)) {
        val on = m.seen { m.spring("bo").goal > .5f } && enabled && st.s.isNotEmpty()
        Tap(name, onClick, Modifier.fillMaxSize(), RoundedCornerShape(50), Color.White, give = false, enabled = on) {
            // Answered, the same button turns red: now it hangs up.
            Box(Modifier.fillMaxSize().drawBehind { m.tick; val red = m["cut"].coerceIn(0f, 1f); if (red > .01f) drawRect(Color(0xFFE5484D), alpha = red) })
            for ((id, shown, what) in labels) key(id) {
                val here = shown(st); val s = m.spring("lab$id")
                androidx.compose.runtime.SideEffect { m.to(s, if (here) 1f else 0f, if (here) 9f else 16f, 1f, if (here) .12f else 0f) }
                if (m.seen { s.x > .01f } || here) Box(Modifier.layout { measurable, c -> val p = measurable.measure(Constraints()); layout(p.width.coerceAtMost(c.maxWidth), p.height.coerceAtMost(c.maxHeight)) { p.place((min(p.width, c.maxWidth) - p.width) / 2, (min(p.height, c.maxHeight) - p.height) / 2) } }
                    .graphicsLayer { m.tick; alpha = s.x.coerceIn(0f, 1f); scaleX = .86f + .14f * s.x; scaleY = scaleX }) { what() }
            }
        }
    }
}

@Composable fun PauseButton(st: Stage, onClick: () -> Unit) {
    val m = st.m
    if (!m.seen { m["ho"] > .02f || m.spring("ho").goal > 0f }) return
    val on = st.chooseWords || st.s == "talk" || st.s == "call"
    // Before talking it is the other choice, Write; it then draws in to become Pause.
    var pen by remember { mutableStateOf(false) }; androidx.compose.runtime.SideEffect { if (st.chooseWords) pen = true else if (st.hold) pen = false }
    val write = st.chooseWords || pen && !st.hold
    // On a call it is the mute button of any phone: round, and white while nobody is heard.
    if (st.c.state.call) return Box(Modifier.spot(m, { 75f }, { 660 + st.dy + (1 - m["ho"]) * 14 }, { 76f }, { 76f }).graphicsLayer { m.tick; alpha = m["ho"].coerceIn(0f, 1f) }) {
        Tap(if (st.hold) "Unmute" else "Mute", onClick, Modifier.fillMaxSize(), enabled = on) {
            Box(Modifier.fillMaxSize().drawBehind { m.tick; drawRect(lerp(Color(58, 68, 112, 224), Color.White, m["hz"].coerceIn(0f, 1f))) }, Alignment.Center) {
                Glyph(Icon.Mic, 32f, modifier = Modifier.graphicsLayer { m.tick; alpha = (1 - m["hz"]).coerceIn(0f, 1f) })
                Glyph(Icon.Mute, 32f, NIGHT_INK, Modifier.graphicsLayer { m.tick; alpha = m["hz"].coerceIn(0f, 1f) })
            }
        }
    }
    Box(Modifier.spot(m, { 24f }, { 744 + st.dy + (1 - m["ho"]) * 14 }, { 64 + 104 * m["hz"] }, { 64f }).graphicsLayer { m.tick; alpha = m["ho"].coerceIn(0f, 1f) }) {
        Tap(if (st.chooseWords) "Write" else if (st.hold) "Resume talking" else "Pause and think", onClick, Modifier.fillMaxSize(), RoundedCornerShape(32.dp), enabled = on) {
            // Frosted: the colour the sea has just here, without blurring it again on every frame.
            Box(Modifier.fillMaxSize().drawBehind { m.tick; drawRect(lerp(Color(100, 42, 24, 224), Color(24, 30, 62, 224), m["night"].coerceIn(0f, 1f))); drawRoundRect(Color.White.copy(alpha = .18f), Offset(density / 2, density / 2), Size(size.width - density, size.height - density), CornerRadius(31.5f * density), Stroke(density)) }, Alignment.Center) {
                Glyph(Icon.Pause, 28f, modifier = Modifier.graphicsLayer { m.tick; val z = m["hz"]; alpha = (1 - z * 2.2f).coerceIn(0f, 1f); scaleX = 1 - .4f * z; scaleY = scaleX })
                Row(Modifier.layout { measurable, c -> val p = measurable.measure(Constraints()); layout(min(p.width, c.maxWidth), p.height) { p.place((min(p.width, c.maxWidth) - p.width) / 2, 0) } }.graphicsLayer { m.tick; alpha = ((m["hz"] - .4f) * 1.9f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
                    Glyph(if (write) Icon.Pen else Icon.Mic, 24f); T(if (write) "Write" else "Resume", 19f, 26f, Modifier.offset(10.dp), lines = 1, most = 1.15f)
                }
            }
        }
    }
}
