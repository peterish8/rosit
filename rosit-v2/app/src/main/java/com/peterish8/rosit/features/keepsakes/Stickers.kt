package com.peterish8.rosit.features.keepsakes

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/*
 * Original full-colour vector pieces authored for rosit: no emoji, no imported art. Each is drawn on
 * a -100..100 square centred on the origin. The decorate editor and the exported bitmap both call
 * [StickerArt.drawAll], so what is placed is what gets shared.
 */

enum class StickerCategory(val label: String) { Flowers("Flowers"), Accessories("Accessories"), Little("Little things") }

/** Enum names are persisted in postcard drafts: never rename, only add. */
enum class StickerKind(val category: StickerCategory, val label: String) {
    Rose(StickerCategory.Flowers, "Rose"),
    Tulip(StickerCategory.Flowers, "Tulip"),
    Daisy(StickerCategory.Flowers, "Daisy"),
    Sunflower(StickerCategory.Flowers, "Sunflower"),
    CherryBloom(StickerCategory.Flowers, "Cherry blossom"),
    Lavender(StickerCategory.Flowers, "Lavender sprig"),
    Bouquet(StickerCategory.Flowers, "Bouquet"),
    Leaf(StickerCategory.Flowers, "Leaf"),
    RositFlower(StickerCategory.Flowers, "Rosit flower"),
    Hibiscus(StickerCategory.Flowers, "Hibiscus"),
    ForgetMeNot(StickerCategory.Flowers, "Forget-me-not"),
    Poppy(StickerCategory.Flowers, "Poppy"),

    Bow(StickerCategory.Accessories, "Bow"),
    Ribbon(StickerCategory.Accessories, "Ribbon"),
    Tiara(StickerCategory.Accessories, "Tiara"),
    FlowerCrown(StickerCategory.Accessories, "Flower crown"),
    Glasses(StickerCategory.Accessories, "Glasses"),
    HeartGlasses(StickerCategory.Accessories, "Heart glasses"),
    PartyHat(StickerCategory.Accessories, "Party hat"),
    Earring(StickerCategory.Accessories, "Earring"),
    Necklace(StickerCategory.Accessories, "Necklace"),
    WashiTape(StickerCategory.Accessories, "Washi tape"),
    Crown(StickerCategory.Accessories, "Crown"),
    Headphones(StickerCategory.Accessories, "Headphones"),

    Heart(StickerCategory.Little, "Heart"),
    Star(StickerCategory.Little, "Star"),
    Sparkle(StickerCategory.Little, "Sparkle"),
    Butterfly(StickerCategory.Little, "Butterfly"),
    Cloud(StickerCategory.Little, "Cloud"),
    Moon(StickerCategory.Little, "Moon"),
    Balloon(StickerCategory.Little, "Balloon"),
    Cake(StickerCategory.Little, "Cake"),
    Envelope(StickerCategory.Little, "Envelope"),
    WaxSeal(StickerCategory.Little, "Wax seal"),
    Stamp(StickerCategory.Little, "Stamp"),
    KissMark(StickerCategory.Little, "Kiss mark"),
    PawPrint(StickerCategory.Little, "Paw print"),
    Rainbow(StickerCategory.Little, "Rainbow"),
    Strawberry(StickerCategory.Little, "Strawberry"),
    Sun(StickerCategory.Little, "Sun"),
}

private const val CHERRY = 0xFFC7365F.toInt()
private const val DEEP = 0xFF8E1F3F.toInt()
private const val PINK = 0xFFF48FB1.toInt()
private const val BLUSH = 0xFFFFC9DA.toInt()
private const val YELLOW = 0xFFFFD54F.toInt()
private const val GOLD = 0xFFF0A92C.toInt()
private const val ORANGE = 0xFFFF8A50.toInt()
private const val RED = 0xFFE5484D.toInt()
private const val GREEN = 0xFF6BAF6B.toInt()
private const val DARK_GREEN = 0xFF3F7D4A.toInt()
private const val MINT = 0xFFA8E0C8.toInt()
private const val BLUE = 0xFF6FA8F5.toInt()
private const val SKY = 0xFFBFE0FF.toInt()
private const val PURPLE = 0xFF9B7EDE.toInt()
private const val LILAC = 0xFFCDB7F2.toInt()
private const val BROWN = 0xFF7A4E2D.toInt()
private const val CREAM = 0xFFFFF4DC.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val INK = 0xFF3A2A33.toInt()

/** A tiny drawing kit. With [halo] set every shape is drawn as a fat white die-cut border instead. */
internal class Pen(val canvas: Canvas, private val halo: Boolean) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun ready(color: Int, stroke: Float?) {
        if (halo) {
            paint.color = WHITE
            paint.style = Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = (stroke ?: 0f) + HALO
        } else {
            paint.color = color
            paint.style = if (stroke == null) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = stroke ?: 0f
        }
    }

    fun fill(path: Path, color: Int) { ready(color, null); canvas.drawPath(path, paint) }
    fun line(path: Path, color: Int, width: Float) {
        ready(color, width)
        if (halo) paint.style = Paint.Style.STROKE
        canvas.drawPath(path, paint)
    }

    fun circle(x: Float, y: Float, radius: Float, color: Int) { ready(color, null); canvas.drawCircle(x, y, radius, paint) }
    fun ring(x: Float, y: Float, radius: Float, color: Int, width: Float) {
        ready(color, width)
        if (halo) paint.style = Paint.Style.STROKE
        canvas.drawCircle(x, y, radius, paint)
    }

    fun oval(l: Float, t: Float, r: Float, b: Float, color: Int) { ready(color, null); canvas.drawOval(RectF(l, t, r, b), paint) }
    fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        ready(color, null)
        canvas.drawRoundRect(RectF(l, t, r, b), radius, radius, paint)
    }

    /** Runs [draw] rotated by [degrees] about ([x], [y]). */
    fun turned(degrees: Float, x: Float = 0f, y: Float = 0f, draw: () -> Unit) {
        canvas.save()
        canvas.rotate(degrees, x, y)
        draw()
        canvas.restore()
    }

    fun shifted(x: Float, y: Float, scale: Float, draw: () -> Unit) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        draw()
        canvas.restore()
    }

    private companion object {
        const val HALO = 16f
    }
}

internal fun path(build: Path.() -> Unit): Path = Path().apply(build)

/** A heart whose point is at the bottom, spanning [size] wide around ([cx], [cy]). */
internal fun heartPath(cx: Float, cy: Float, size: Float): Path = path {
    val r = size / 2f
    moveTo(cx, cy + r * 0.85f)
    cubicTo(cx - r * 0.55f, cy + r * 0.45f, cx - r, cy + r * 0.1f, cx - r, cy - r * 0.32f)
    cubicTo(cx - r, cy - r * 0.72f, cx - r * 0.68f, cy - r * 0.92f, cx - r * 0.45f, cy - r * 0.92f)
    cubicTo(cx - r * 0.22f, cy - r * 0.92f, cx - r * 0.06f, cy - r * 0.78f, cx, cy - r * 0.55f)
    cubicTo(cx + r * 0.06f, cy - r * 0.78f, cx + r * 0.22f, cy - r * 0.92f, cx + r * 0.45f, cy - r * 0.92f)
    cubicTo(cx + r * 0.68f, cy - r * 0.92f, cx + r, cy - r * 0.72f, cx + r, cy - r * 0.32f)
    cubicTo(cx + r, cy + r * 0.1f, cx + r * 0.55f, cy + r * 0.45f, cx, cy + r * 0.85f)
    close()
}

internal fun starPath(cx: Float, cy: Float, outer: Float, inner: Float, points: Int = 5): Path = path {
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) outer else inner
        val angle = -Math.PI / 2 + Math.PI * i / points
        val x = cx + (cos(angle) * radius).toFloat()
        val y = cy + (sin(angle) * radius).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** A four-pointed twinkle. */
internal fun sparklePath(cx: Float, cy: Float, r: Float): Path = path {
    val k = r * 0.16f
    moveTo(cx, cy - r)
    quadTo(cx + k, cy - k, cx + r, cy)
    quadTo(cx + k, cy + k, cx, cy + r)
    quadTo(cx - k, cy + k, cx - r, cy)
    quadTo(cx - k, cy - k, cx, cy - r)
    close()
}

private fun leafPath(length: Float, width: Float): Path = path {
    moveTo(0f, 0f)
    quadTo(width, -length * 0.45f, 0f, -length)
    quadTo(-width, -length * 0.45f, 0f, 0f)
    close()
}

private fun Pen.leaf(x: Float, y: Float, degrees: Float, length: Float, width: Float, color: Int = GREEN) {
    shifted(x, y, 1f) {
        turned(degrees) {
            fill(leafPath(length, width), color)
            line(path { moveTo(0f, -4f); lineTo(0f, -length * 0.8f) }, DARK_GREEN, 3f)
        }
    }
}

/** [count] rounded petals reaching [radius] from the centre. */
private fun Pen.petals(count: Int, radius: Float, width: Float, color: Int, offset: Float = 0f, notch: Boolean = false) {
    val petal = path {
        moveTo(0f, 0f)
        cubicTo(-width, -radius * 0.35f, -width, -radius, -width * 0.25f, -radius)
        if (notch) lineTo(0f, -radius * 0.82f)
        lineTo(width * 0.25f, -radius)
        cubicTo(width, -radius, width, -radius * 0.35f, 0f, 0f)
        close()
    }
    repeat(count) { i -> turned(offset + 360f * i / count) { fill(petal, color) } }
}

private fun Pen.rose(x: Float, y: Float, scale: Float, outer: Int = CHERRY, inner: Int = PINK) = shifted(x, y, scale) {
    petals(5, 88f, 52f, outer)
    circle(0f, 0f, 52f, inner)
    line(path { addArc(RectF(-38f, -38f, 38f, 38f), 200f, 250f) }, DEEP, 7f)
    line(path { addArc(RectF(-24f, -24f, 26f, 26f), 40f, 270f) }, DEEP, 7f)
    line(path { addArc(RectF(-10f, -10f, 12f, 12f), 220f, 270f) }, DEEP, 7f)
}

private fun Pen.daisy(x: Float, y: Float, scale: Float, petal: Int = WHITE, heart: Int = YELLOW) = shifted(x, y, scale) {
    petals(12, 92f, 17f, if (petal == WHITE) 0xFFF3EEF7.toInt() else petal)
    petals(12, 80f, 14f, petal, offset = 15f)
    circle(0f, 0f, 30f, heart)
    circle(-9f, -9f, 7f, 0xFFFFE9A0.toInt())
}

private fun Pen.blossom(x: Float, y: Float, scale: Float, petal: Int, centre: Int) = shifted(x, y, scale) {
    petals(5, 90f, 56f, petal, notch = true)
    repeat(5) { i -> turned(i * 72f + 36f) { line(path { moveTo(0f, 0f); lineTo(0f, -36f) }, centre, 4f); circle(0f, -38f, 6f, centre) } }
    circle(0f, 0f, 13f, YELLOW)
}

private fun Pen.tulip(x: Float, y: Float, scale: Float, color: Int, shade: Int) = shifted(x, y, scale) {
    line(path { moveTo(0f, 10f); quadTo(8f, 55f, 0f, 94f) }, DARK_GREEN, 10f)
    leaf(2f, 88f, -50f, 70f, 28f)
    leaf(2f, 80f, 42f, 56f, 22f)
    fill(path {
        moveTo(-48f, -62f)
        quadTo(-62f, 20f, 0f, 24f)
        quadTo(62f, 20f, 48f, -62f)
        lineTo(24f, -34f)
        lineTo(0f, -80f)
        lineTo(-24f, -34f)
        close()
    }, color)
    fill(path { moveTo(0f, -80f); quadTo(-34f, -30f, 0f, 24f); quadTo(34f, -30f, 0f, -80f); close() }, shade)
}

private fun Pen.butterfly() {
    val upper = path {
        moveTo(0f, -8f)
        cubicTo(26f, -84f, 98f, -86f, 90f, -32f)
        cubicTo(86f, 0f, 40f, 8f, 0f, 4f)
        close()
    }
    val lower = path {
        moveTo(0f, 2f)
        cubicTo(52f, -2f, 80f, 24f, 62f, 56f)
        cubicTo(44f, 82f, 10f, 52f, 0f, 14f)
        close()
    }
    for (side in listOf(1f, -1f)) {
        canvas.save()
        canvas.scale(side, 1f)
        fill(upper, PURPLE)
        fill(lower, PINK)
        circle(58f, -40f, 15f, LILAC)
        circle(40f, 36f, 10f, BLUSH)
        line(path { moveTo(2f, -36f); quadTo(14f, -70f, 32f, -74f) }, INK, 4f)
        circle(33f, -74f, 6f, INK)
        canvas.restore()
    }
    rect(-8f, -40f, 8f, 52f, 8f, INK)
}

private fun Pen.cloud(color: Int) {
    circle(-44f, 14f, 38f, color)
    circle(0f, -10f, 52f, color)
    circle(46f, 12f, 40f, color)
    rect(-80f, 14f, 84f, 52f, 19f, color)
}

private fun bowPaths(): Pair<Path, Path> = path {
    moveTo(-12f, -6f)
    cubicTo(-52f, -64f, -96f, -54f, -88f, 0f)
    cubicTo(-96f, 54f, -52f, 58f, -12f, 8f)
    close()
} to path {
    moveTo(12f, -6f)
    cubicTo(52f, -64f, 96f, -54f, 88f, 0f)
    cubicTo(96f, 54f, 52f, 58f, 12f, 8f)
    close()
}

object StickerArt {
    /** Width of a sticker at scale 1 on the 1080-wide card. */
    const val BASE_SIZE = 240f

    /** Draws every placement, in order, onto a canvas using card pixel coordinates. */
    fun drawAll(canvas: Canvas, stickers: List<StickerPlacement>, width: Float = KeepsakeExport.WIDTH.toFloat(), height: Float = KeepsakeExport.HEIGHT.toFloat()) {
        stickers.forEach { draw(canvas, it, width, height) }
    }

    fun draw(canvas: Canvas, sticker: StickerPlacement, width: Float, height: Float) {
        canvas.save()
        canvas.concat(matrix(sticker, width, height))
        draw(canvas, sticker.kind)
        canvas.restore()
    }

    /** Maps the -100..100 sticker square to card pixels. */
    fun matrix(sticker: StickerPlacement, width: Float, height: Float): Matrix = Matrix().apply {
        val unit = BASE_SIZE * sticker.scale / 200f
        postScale(if (sticker.flipped) -unit else unit, unit)
        postRotate(sticker.rotation)
        postTranslate(sticker.x * width, sticker.y * height)
    }

    /** Draws [kind] with its white die-cut border on the -100..100 square. */
    fun draw(canvas: Canvas, kind: StickerKind) {
        art(Pen(canvas, halo = true), kind)
        art(Pen(canvas, halo = false), kind)
    }

    private fun art(p: Pen, kind: StickerKind): Unit = with(p) {
        when (kind) {
            StickerKind.Rose -> {
                leaf(-40f, 40f, -125f, 62f, 28f)
                leaf(40f, 40f, 125f, 62f, 28f)
                rose(0f, -4f, 0.96f)
            }
            StickerKind.Tulip -> tulip(0f, 0f, 1f, RED, 0xFFFF7A7F.toInt())
            StickerKind.Daisy -> daisy(0f, 0f, 1f)
            StickerKind.Sunflower -> {
                petals(14, 94f, 20f, GOLD)
                petals(14, 84f, 18f, YELLOW, offset = 13f)
                circle(0f, 0f, 42f, BROWN)
                for (ring in listOf(14f to 6, 28f to 11)) repeat(ring.second) { i ->
                    val a = 2 * Math.PI * i / ring.second
                    circle((cos(a) * ring.first).toFloat(), (sin(a) * ring.first).toFloat(), 4.5f, 0xFF4E2F18.toInt())
                }
            }
            StickerKind.CherryBloom -> blossom(0f, 0f, 1f, BLUSH, CHERRY)
            StickerKind.Lavender -> {
                line(path { moveTo(-4f, 92f); quadTo(2f, 20f, 6f, -66f) }, DARK_GREEN, 8f)
                leaf(-2f, 76f, -34f, 62f, 12f)
                leaf(-1f, 70f, 36f, 54f, 11f)
                for (i in 0..5) {
                    val y = -58f + i * 20f
                    val x = 6f - i * 1.4f
                    turned(-28f, x - 14f, y) { oval(x - 27f, y - 9f, x - 1f, y + 9f, if (i % 2 == 0) PURPLE else 0xFF8465C9.toInt()) }
                    turned(28f, x + 14f, y) { oval(x + 1f, y - 9f, x + 27f, y + 9f, if (i % 2 == 0) 0xFF8465C9.toInt() else PURPLE) }
                }
                oval(-4f, -94f, 18f, -62f, LILAC)
            }
            StickerKind.Bouquet -> {
                leaf(0f, 30f, -66f, 92f, 24f)
                leaf(0f, 30f, 66f, 92f, 24f)
                leaf(0f, 30f, 0f, 112f, 20f)
                fill(path { moveTo(-58f, 4f); lineTo(58f, 4f); lineTo(10f, 94f); lineTo(-10f, 94f); close() }, CREAM)
                line(path { moveTo(-58f, 4f); lineTo(10f, 94f) }, 0xFFE8CFA0.toInt(), 5f)
                rose(-34f, -22f, 0.38f)
                daisy(36f, -24f, 0.38f)
                blossom(0f, -56f, 0.38f, LILAC, PURPLE)
                rose(4f, -6f, 0.34f, ORANGE, YELLOW)
                val (left, right) = bowPaths()
                shifted(0f, 56f, 0.3f) { fill(left, CHERRY); fill(right, CHERRY); circle(0f, 0f, 20f, DEEP) }
            }
            StickerKind.Leaf -> {
                fill(path { moveTo(-70f, 72f); cubicTo(-92f, -20f, -14f, -88f, 78f, -78f); cubicTo(88f, 14f, 18f, 90f, -70f, 72f); close() }, GREEN)
                line(path { moveTo(-82f, 86f); quadTo(-10f, 16f, 56f, -56f) }, DARK_GREEN, 7f)
                for (i in 0..2) {
                    val t = -36f + i * 30f
                    line(path { moveTo(t, -t + 4f); lineTo(t + 4f, -t - 30f) }, DARK_GREEN, 4f)
                    line(path { moveTo(t, -t + 4f); lineTo(t + 34f, -t + 2f) }, DARK_GREEN, 4f)
                }
            }
            StickerKind.RositFlower -> {
                val petal = path {
                    moveTo(0f, 0f)
                    cubicTo(-42f, -31f, -39f, -92f, 0f, -92f)
                    cubicTo(39f, -92f, 42f, -31f, 0f, 0f)
                    close()
                }
                repeat(6) { i -> turned(i * 60f) { fill(petal, if (i % 2 == 0) CHERRY else 0xFFD95A7E.toInt()) } }
                circle(0f, 0f, 20f, 0xFFF7E8BB.toInt())
            }
            StickerKind.Hibiscus -> {
                petals(5, 92f, 62f, RED)
                petals(5, 56f, 26f, 0xFFB02A45.toInt())
                line(path { moveTo(0f, 0f); quadTo(18f, -30f, 40f, -54f) }, YELLOW, 8f)
                circle(40f, -54f, 8f, YELLOW); circle(48f, -40f, 6f, YELLOW); circle(28f, -62f, 6f, YELLOW)
            }
            StickerKind.ForgetMeNot -> {
                leaf(0f, 20f, -140f, 78f, 24f)
                blossomSmall(-34f, -30f, 0.5f)
                blossomSmall(38f, -16f, 0.46f)
                blossomSmall(-8f, 36f, 0.52f)
            }
            StickerKind.Poppy -> {
                petals(4, 90f, 74f, ORANGE)
                petals(4, 62f, 44f, 0xFFFFA45C.toInt(), offset = 45f)
                circle(0f, 0f, 24f, INK)
                repeat(8) { i -> turned(i * 45f) { circle(0f, -30f, 5f, INK) } }
            }

            StickerKind.Bow -> {
                val (left, right) = bowPaths()
                fill(path { moveTo(-10f, 8f); lineTo(-54f, 80f); lineTo(-32f, 70f); lineTo(-22f, 90f); lineTo(8f, 14f); close() }, CHERRY)
                fill(path { moveTo(10f, 8f); lineTo(54f, 80f); lineTo(32f, 70f); lineTo(22f, 90f); lineTo(-8f, 14f); close() }, CHERRY)
                fill(left, PINK); fill(right, PINK)
                line(path { moveTo(-20f, 0f); quadTo(-44f, -6f, -64f, -22f) }, CHERRY, 6f)
                line(path { moveTo(20f, 0f); quadTo(44f, -6f, 64f, -22f) }, CHERRY, 6f)
                rect(-18f, -18f, 18f, 20f, 12f, CHERRY)
            }
            StickerKind.Ribbon -> {
                fill(path { moveTo(-26f, 20f); lineTo(-56f, 92f); lineTo(-30f, 80f); lineTo(-12f, 98f); lineTo(6f, 34f); close() }, BLUE)
                fill(path { moveTo(26f, 20f); lineTo(56f, 92f); lineTo(30f, 80f); lineTo(12f, 98f); lineTo(-6f, 34f); close() }, 0xFF4F8AE0.toInt())
                repeat(14) { i -> turned(i * 360f / 14) { circle(0f, -60f + -4f, 18f, BLUE) } }
                circle(0f, -2f, 58f, SKY)
                circle(0f, -2f, 38f, WHITE)
                fill(heartPath(0f, -2f, 44f), CHERRY)
            }
            StickerKind.Tiara -> {
                fill(path {
                    moveTo(-90f, 40f); lineTo(-80f, -10f); lineTo(-50f, 12f); lineTo(-30f, -36f); lineTo(-12f, 2f)
                    lineTo(0f, -62f); lineTo(12f, 2f); lineTo(30f, -36f); lineTo(50f, 12f); lineTo(80f, -10f); lineTo(90f, 40f)
                    quadTo(0f, 6f, -90f, 40f); close()
                }, GOLD)
                line(path { moveTo(-90f, 40f); quadTo(0f, 6f, 90f, 40f) }, 0xFFFFE08A.toInt(), 10f)
                circle(0f, -62f, 10f, PINK); circle(-30f, -36f, 8f, SKY); circle(30f, -36f, 8f, SKY)
                circle(-80f, -10f, 7f, PINK); circle(80f, -10f, 7f, PINK)
                fill(heartPath(0f, 2f, 28f), CHERRY)
            }
            StickerKind.FlowerCrown -> {
                line(path { moveTo(-90f, 24f); quadTo(0f, -34f, 90f, 24f) }, DARK_GREEN, 9f)
                leaf(-62f, 8f, -60f, 42f, 18f); leaf(62f, 8f, 60f, 42f, 18f)
                leaf(-28f, -8f, -20f, 40f, 17f); leaf(28f, -8f, 20f, 40f, 17f)
                blossom(-76f, 20f, 0.24f, LILAC, PURPLE)
                rose(-40f, -2f, 0.3f)
                daisy(0f, -14f, 0.34f)
                rose(40f, -2f, 0.3f, ORANGE, YELLOW)
                blossom(76f, 20f, 0.24f, BLUSH, CHERRY)
            }
            StickerKind.Glasses -> {
                circle(-48f, 0f, 36f, 0x66BFE0FF); circle(48f, 0f, 36f, 0x66BFE0FF)
                ring(-48f, 0f, 38f, INK, 10f); ring(48f, 0f, 38f, INK, 10f)
                line(path { moveTo(-12f, -6f); quadTo(0f, -22f, 12f, -6f) }, INK, 9f)
                line(path { moveTo(-86f, -4f); lineTo(-96f, -20f) }, INK, 9f)
                line(path { moveTo(86f, -4f); lineTo(96f, -20f) }, INK, 9f)
                line(path { moveTo(-66f, -8f); lineTo(-52f, -22f) }, WHITE, 6f)
                line(path { moveTo(30f, -8f); lineTo(44f, -22f) }, WHITE, 6f)
            }
            StickerKind.HeartGlasses -> {
                line(path { moveTo(-12f, -10f); quadTo(0f, -24f, 12f, -10f) }, DEEP, 9f)
                line(path { moveTo(-84f, -14f); lineTo(-97f, -28f) }, DEEP, 9f)
                line(path { moveTo(84f, -14f); lineTo(97f, -28f) }, DEEP, 9f)
                for (x in listOf(-48f, 48f)) {
                    fill(heartPath(x, 4f, 86f), CHERRY)
                    fill(heartPath(x, 2f, 62f), PINK)
                    line(path { moveTo(x - 18f, -6f); lineTo(x - 6f, -18f) }, WHITE, 7f)
                }
            }
            StickerKind.PartyHat -> {
                val cone = path { moveTo(0f, -66f); lineTo(60f, 76f); quadTo(0f, 96f, -60f, 76f); close() }
                fill(cone, PURPLE)
                canvas.save()
                canvas.clipPath(cone)
                for (i in 0..3) line(path { moveTo(-80f, -20f + i * 38f); lineTo(80f, -60f + i * 38f) }, YELLOW, 13f)
                canvas.restore()
                for (i in -3..3) circle(i * 19f, 80f - i * i * 0.9f + 3f, 11f, PINK)
                circle(0f, -72f, 21f, YELLOW)
                fill(sparklePath(0f, -72f, 14f), WHITE)
            }
            StickerKind.Earring -> {
                ring(0f, -72f, 18f, GOLD, 9f)
                line(path { moveTo(0f, -54f); lineTo(0f, -30f) }, GOLD, 7f)
                circle(0f, -20f, 14f, 0xFFF4EFF8.toInt())
                fill(path { moveTo(0f, -6f); cubicTo(14f, 22f, 44f, 40f, 44f, 58f); cubicTo(44f, 84f, 24f, 94f, 0f, 94f); cubicTo(-24f, 94f, -44f, 84f, -44f, 58f); cubicTo(-44f, 40f, -14f, 22f, 0f, -6f); close() }, BLUE)
                oval(-28f, 40f, -10f, 68f, SKY)
            }
            StickerKind.Necklace -> {
                val steps = 17
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val x = -84f + 168f * t
                    val y = -62f + 440f * t * (1f - t)
                    circle(x, y, 11f, 0xFFF6EEF4.toInt())
                    circle(x - 3f, y - 3f, 4f, WHITE)
                    ring(x, y, 11f, 0xFFCBB8C9.toInt(), 2.5f)
                }
                circle(0f, 52f, 7f, GOLD)
                fill(heartPath(0f, 76f, 46f), CHERRY)
            }
            StickerKind.WashiTape -> turned(-8f) {
                val tape = path {
                    moveTo(-94f, -28f)
                    lineTo(94f, -28f); lineTo(86f, -14f); lineTo(94f, 0f); lineTo(86f, 14f); lineTo(94f, 28f)
                    lineTo(-94f, 28f); lineTo(-86f, 14f); lineTo(-94f, 0f); lineTo(-86f, -14f)
                    close()
                }
                fill(tape, MINT)
                canvas.save()
                canvas.clipPath(tape)
                for (i in -6..6) line(path { moveTo(i * 28f - 20f, 34f); lineTo(i * 28f + 20f, -34f) }, 0xFFD8F5E8.toInt(), 9f)
                canvas.restore()
            }
            StickerKind.Crown -> {
                fill(path { moveTo(-78f, 56f); lineTo(-86f, -46f); lineTo(-40f, -8f); lineTo(0f, -70f); lineTo(40f, -8f); lineTo(86f, -46f); lineTo(78f, 56f); close() }, YELLOW)
                rect(-78f, 38f, 78f, 66f, 8f, GOLD)
                circle(-86f, -48f, 11f, GOLD); circle(0f, -72f, 11f, GOLD); circle(86f, -48f, 11f, GOLD)
                circle(0f, 18f, 15f, CHERRY); circle(-44f, 24f, 10f, BLUE); circle(44f, 24f, 10f, BLUE)
            }
            StickerKind.Headphones -> {
                line(path { addArc(RectF(-66f, -72f, 66f, 72f), 180f, 180f) }, PURPLE, 18f)
                for (side in listOf(-1f, 1f)) {
                    rect(side * 66f - 26f, -8f, side * 66f + 26f, 70f, 24f, LILAC)
                    rect(side * 66f - 12f, 8f, side * 66f + 12f, 54f, 12f, PURPLE)
                    fill(heartPath(side * 66f, 31f, 18f), WHITE)
                }
            }

            StickerKind.Heart -> {
                fill(heartPath(0f, 4f, 180f), CHERRY)
                line(path { moveTo(-62f, -22f); quadTo(-58f, -56f, -30f, -56f) }, BLUSH, 13f)
            }
            StickerKind.Star -> {
                fill(starPath(0f, 6f, 94f, 44f), YELLOW)
                line(path { moveTo(-22f, -16f); lineTo(-6f, -50f) }, CREAM, 9f)
                circle(-20f, 12f, 6f, INK); circle(20f, 12f, 6f, INK)
                line(path { addArc(RectF(-12f, 14f, 12f, 32f), 20f, 140f) }, INK, 5f)
                circle(-32f, 26f, 8f, PINK); circle(32f, 26f, 8f, PINK)
            }
            StickerKind.Sparkle -> {
                fill(sparklePath(-12f, 8f, 80f), GOLD)
                fill(sparklePath(-12f, 8f, 48f), YELLOW)
                fill(sparklePath(56f, -50f, 38f), PINK)
                fill(sparklePath(56f, 58f, 28f), BLUE)
            }
            StickerKind.Butterfly -> butterfly()
            StickerKind.Cloud -> {
                cloud(SKY)
                shifted(0f, -4f, 0.9f) { cloud(0xFFEAF5FF.toInt()) }
                circle(-22f, 12f, 6f, INK); circle(22f, 12f, 6f, INK)
                line(path { addArc(RectF(-11f, 14f, 11f, 30f), 20f, 140f) }, INK, 5f)
                circle(-36f, 24f, 8f, BLUSH); circle(36f, 24f, 8f, BLUSH)
            }
            StickerKind.Moon -> {
                val moon = path {
                    moveTo(22f, -88f)
                    cubicTo(-52f, -86f, -90f, -32f, -82f, 14f)
                    cubicTo(-72f, 78f, 10f, 112f, 72f, 62f)
                    cubicTo(10f, 70f, -26f, 30f, -24f, -14f)
                    cubicTo(-22f, -52f, -4f, -76f, 22f, -88f)
                    close()
                }
                fill(moon, YELLOW)
                circle(-52f, 16f, 8f, GOLD); circle(-30f, 52f, 11f, GOLD)
                fill(sparklePath(44f, -34f, 26f), GOLD)
                fill(sparklePath(66f, 10f, 15f), PINK)
            }
            StickerKind.Balloon -> {
                line(path { moveTo(0f, 40f); cubicTo(-22f, 58f, 22f, 74f, -6f, 96f) }, INK, 4f)
                oval(-58f, -94f, 58f, 36f, RED)
                fill(path { moveTo(0f, 30f); lineTo(-14f, 50f); lineTo(14f, 50f); close() }, RED)
                oval(-36f, -70f, -14f, -34f, 0xFFFF9DA0.toInt())
            }
            StickerKind.Cake -> {
                rect(-80f, 60f, 80f, 78f, 9f, LILAC)
                rect(-66f, -2f, 66f, 62f, 10f, 0xFFF2C48D.toInt())
                rect(-66f, 24f, 66f, 38f, 0f, CHERRY)
                rect(-66f, -12f, 66f, 10f, 11f, BLUSH)
                for (i in -2..2) circle(i * 27f, 9f, 11f, BLUSH)
                for ((x, c) in listOf(-32f to BLUE, 0f to GREEN, 32f to PURPLE)) {
                    rect(x - 6f, -50f, x + 6f, -12f, 4f, c)
                    fill(path { moveTo(x, -82f); quadTo(x + 14f, -60f, x, -54f); quadTo(x - 14f, -60f, x, -82f); close() }, ORANGE)
                }
            }
            StickerKind.Envelope -> {
                rect(-88f, -56f, 88f, 62f, 12f, CREAM)
                line(path { moveTo(-82f, 56f); lineTo(-18f, 4f); moveTo(82f, 56f); lineTo(18f, 4f) }, 0xFFE6C78F.toInt(), 6f)
                line(path { moveTo(-84f, -52f); lineTo(0f, 16f); lineTo(84f, -52f) }, 0xFFD9A85C.toInt(), 8f)
                fill(heartPath(0f, 18f, 48f), CHERRY)
            }
            StickerKind.WaxSeal -> {
                repeat(11) { i -> turned(i * 360f / 11) { circle(0f, -64f, 22f + (i % 3) * 3f, DEEP) } }
                circle(0f, 0f, 72f, DEEP)
                circle(0f, 0f, 54f, CHERRY)
                val petal = path { moveTo(0f, 0f); cubicTo(-17f, -12f, -16f, -38f, 0f, -38f); cubicTo(16f, -38f, 17f, -12f, 0f, 0f); close() }
                repeat(6) { i -> turned(i * 60f) { fill(petal, BLUSH) } }
                circle(0f, 0f, 8f, CHERRY)
            }
            StickerKind.Stamp -> {
                rect(-70f, -84f, 70f, 84f, 2f, CREAM)
                for (i in 0..6) {
                    circle(-60f + i * 20f, -84f, 7f, 0xFFE8D8B8.toInt()); circle(-60f + i * 20f, 84f, 7f, 0xFFE8D8B8.toInt())
                }
                for (i in 0..7) {
                    circle(-70f, -70f + i * 20f, 7f, 0xFFE8D8B8.toInt()); circle(70f, -70f + i * 20f, 7f, 0xFFE8D8B8.toInt())
                }
                rect(-54f, -68f, 54f, 68f, 4f, SKY)
                circle(24f, -36f, 18f, YELLOW)
                fill(path { moveTo(-54f, 68f); lineTo(-54f, 30f); quadTo(-22f, -4f, 12f, 36f); quadTo(34f, 14f, 54f, 34f); lineTo(54f, 68f); close() }, GREEN)
                fill(heartPath(-24f, -34f, 36f), CHERRY)
            }
            StickerKind.KissMark -> turned(-12f) {
                fill(path {
                    moveTo(-92f, -2f)
                    cubicTo(-64f, -30f, -38f, -58f, -16f, -46f)
                    quadTo(0f, -34f, 16f, -46f)
                    cubicTo(38f, -58f, 64f, -30f, 92f, -2f)
                    quadTo(46f, 4f, 0f, -4f)
                    quadTo(-46f, 4f, -92f, -2f)
                    close()
                }, RED)
                fill(path {
                    moveTo(-84f, 8f)
                    quadTo(-42f, 14f, 0f, 8f)
                    quadTo(42f, 14f, 84f, 8f)
                    cubicTo(56f, 58f, 24f, 66f, 0f, 66f)
                    cubicTo(-24f, 66f, -56f, 58f, -84f, 8f)
                    close()
                }, CHERRY)
                line(path { moveTo(-28f, 34f); quadTo(-14f, 44f, 6f, 44f) }, PINK, 8f)
            }
            StickerKind.PawPrint -> {
                fill(path {
                    moveTo(0f, 0f)
                    cubicTo(34f, 0f, 68f, 54f, 46f, 74f)
                    cubicTo(28f, 90f, 14f, 68f, 0f, 68f)
                    cubicTo(-14f, 68f, -28f, 90f, -46f, 74f)
                    cubicTo(-68f, 54f, -34f, 0f, 0f, 0f)
                    close()
                }, BROWN)
                for ((x, y, tilt) in listOf(Triple(-66f, -8f, -28f), Triple(-26f, -48f, -9f), Triple(26f, -48f, 9f), Triple(66f, -8f, 28f))) {
                    turned(tilt, x, y) { oval(x - 20f, y - 27f, x + 20f, y + 27f, BROWN) }
                }
                oval(-18f, 30f, 18f, 56f, PINK)
            }
            StickerKind.Rainbow -> {
                for ((i, c) in listOf(RED, ORANGE, YELLOW, GREEN, BLUE, PURPLE).withIndex()) {
                    val r = 86f - i * 11f
                    line(path { addArc(RectF(-r, 36f - r, r, 36f + r), 180f, 180f) }, c, 11.5f)
                }
                shifted(-58f, 40f, 0.42f) { cloud(0xFFEAF5FF.toInt()) }
                shifted(58f, 40f, 0.42f) { cloud(0xFFEAF5FF.toInt()) }
            }
            StickerKind.Strawberry -> {
                fill(path {
                    moveTo(0f, -50f)
                    cubicTo(46f, -70f, 90f, -34f, 72f, 12f)
                    cubicTo(56f, 52f, 22f, 90f, 0f, 90f)
                    cubicTo(-22f, 90f, -56f, 52f, -72f, 12f)
                    cubicTo(-90f, -34f, -46f, -70f, 0f, -50f)
                    close()
                }, RED)
                for ((x, y) in listOf(-40f to -10f, 0f to -18f, 40f to -10f, -22f to 20f, 22f to 20f, -36f to 40f, 0f to 48f, 36f to 40f, 0f to 70f)) {
                    oval(x - 4f, y - 7f, x + 4f, y + 7f, YELLOW)
                }
                for (a in listOf(-100f, -52f, 0f, 52f, 100f)) leaf(0f, -50f, a, 38f, 15f)
                line(path { moveTo(0f, -54f); quadTo(2f, -78f, 14f, -88f) }, DARK_GREEN, 8f)
            }
            StickerKind.Sun -> {
                repeat(10) { i -> turned(i * 36f) { fill(path { moveTo(-13f, -60f); lineTo(0f, -96f); lineTo(13f, -60f); close() }, ORANGE) } }
                circle(0f, 0f, 58f, YELLOW)
                circle(-18f, -6f, 7f, INK); circle(18f, -6f, 7f, INK)
                line(path { addArc(RectF(-18f, -2f, 18f, 26f), 20f, 140f) }, INK, 6f)
                circle(-34f, 14f, 9f, PINK); circle(34f, 14f, 9f, PINK)
            }
        }
    }

    private fun Pen.blossomSmall(x: Float, y: Float, scale: Float) = shifted(x, y, scale) {
        petals(5, 84f, 54f, BLUE)
        circle(0f, 0f, 24f, WHITE)
        circle(0f, 0f, 14f, YELLOW)
    }
}
