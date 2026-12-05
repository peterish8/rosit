package com.peterish8.rosit.features.keepsakes

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Every postcard style: a layout (where title, photos and message sit) plus original procedural art.
 * All coordinates are on the 1080 x 1350 card. Text always sits on a solid [PostcardStyle.panel]
 * colour or on a background of that colour, so it stays readable.
 */

internal enum class PhotoShape { Rounded, Oval, Heart, Arch, Wave }

internal enum class TitleFace { Display, Hand }

/** Where each part goes for one render. [photo] is null when the card has no picture. */
internal data class Slots(val photo: RectF?, val title: RectF?, val message: RectF?)

internal class PostcardStyle(
    val title: RectF,
    val photo: RectF,
    val message: RectF,
    val ink: Int,
    val titleInk: Int,
    /** The solid colour behind the text, for contrast. */
    val panel: Int,
    /** The solid colour behind the title when it differs from [panel]. */
    val titlePanel: Int = panel,
    val shape: PhotoShape = PhotoShape.Rounded,
    val radius: Float = 24f,
    /** Border drawn around the picture; zero width for none. */
    val border: Float = 0f,
    val borderColor: Int = Color.WHITE,
    val centred: Boolean = true,
    val face: TitleFace = TitleFace.Display,
    /** The whole card content leans by this many degrees. */
    val tilt: Float = 0f,
    val background: Canvas.(Slots) -> Unit,
    /** Drawn above photos and text; must stay clear of text. */
    val foreground: Canvas.(Slots) -> Unit = {},
)

private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

private fun stroke(color: Int, width: Float) = paint(color).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
}

private fun Canvas.box(rect: RectF, radius: Float, color: Int) = drawRoundRect(rect, radius, radius, paint(color))

private fun rect(l: Int, t: Int, r: Int, b: Int) = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())

private fun RectF.grown(by: Float) = RectF(left - by, top - by, right + by, bottom + by)

/** The area behind title and message together. */
private fun Slots.textArea(): RectF? {
    val parts = listOfNotNull(title, message)
    if (parts.isEmpty()) return null
    return RectF(parts.first()).apply { parts.forEach(::union) }
}

private fun Canvas.sticker(kind: StickerKind, x: Float, y: Float, size: Float, rotation: Float = 0f, flipped: Boolean = false) {
    StickerArt.draw(this, StickerPlacement("art", kind, x / KeepsakeExport.WIDTH, y / KeepsakeExport.HEIGHT, size / StickerArt.BASE_SIZE, rotation, flipped), KeepsakeExport.WIDTH.toFloat(), KeepsakeExport.HEIGHT.toFloat())
}

private fun Canvas.gradient(top: Int, bottom: Int) {
    drawRect(0f, 0f, KeepsakeExport.WIDTH.toFloat(), KeepsakeExport.HEIGHT.toFloat(), Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, KeepsakeExport.HEIGHT.toFloat(), top, bottom, Shader.TileMode.CLAMP)
    })
}

/** Evenly scattered dots/shapes; the seed keeps every export identical. */
private fun scatter(seed: Int, count: Int, draw: (x: Float, y: Float, random: Random) -> Unit) {
    val random = Random(seed)
    repeat(count) { draw(random.nextFloat() * KeepsakeExport.WIDTH, random.nextFloat() * KeepsakeExport.HEIGHT, random) }
}

private fun Canvas.ruled(area: RectF, gap: Float, color: Int) {
    var y = area.top + gap
    while (y < area.bottom) {
        drawLine(area.left, y, area.right, y, stroke(color, 2f))
        y += gap
    }
}

private fun Canvas.tape(cx: Float, cy: Float, width: Float, degrees: Float, color: Int) {
    save()
    rotate(degrees, cx, cy)
    drawRect(cx - width / 2, cy - 24f, cx + width / 2, cy + 24f, paint(color))
    var x = cx - width / 2 + 18f
    while (x < cx + width / 2 - 10f) {
        drawLine(x, cy + 20f, x + 20f, cy - 20f, stroke(0x55FFFFFF, 8f))
        x += 40f
    }
    restore()
}

internal object PostcardStyles {
    private const val W = 1080f
    private const val H = 1350f
    private const val INK = 0xFF38272E.toInt()
    private const val CHERRY = 0xFF9E2A47.toInt()
    private const val PORCELAIN = 0xFFFFFCF8.toInt()
    private const val CREAM = 0xFFFFF6E3.toInt()
    private const val NAVY = 0xFF1B2350.toInt()
    private const val CHARCOAL = 0xFF24212B.toInt()

    fun of(template: KeepsakeTemplate): PostcardStyle = when (template) {
        KeepsakeTemplate.Letter -> letter
        KeepsakeTemplate.Polaroid -> polaroid
        KeepsakeTemplate.Scrapbook -> scrapbook
        KeepsakeTemplate.StrawberryMilk -> strawberryMilk
        KeepsakeTemplate.SunnyDay -> sunnyDay
        KeepsakeTemplate.MintSoda -> mintSoda
        KeepsakeTemplate.LavenderDream -> lavenderDream
        KeepsakeTemplate.BlueberryNight -> blueberryNight
        KeepsakeTemplate.PeachPicnic -> peachPicnic
        KeepsakeTemplate.Airmail -> airmail
        KeepsakeTemplate.ConfettiParty -> confettiParty
        KeepsakeTemplate.CherryBlossom -> cherryBlossom
        KeepsakeTemplate.FilmStrip -> filmStrip
        KeepsakeTemplate.HeartFrame -> heartFrame
        KeepsakeTemplate.StickerBomb -> stickerBomb
    }

    private val letter by lazy {
        PostcardStyle(
            title = rect(110, 110, 970, 230), photo = rect(110, 260, 970, 870), message = rect(110, 910, 970, 1170),
            ink = INK, titleInk = CHERRY, panel = PORCELAIN, centred = false, radius = 18f,
            background = {
                drawColor(0xFFF2C9D5.toInt())
                box(rect(48, 48, 1032, 1302), 30f, PORCELAIN)
                drawRoundRect(rect(70, 70, 1010, 1280), 18f, 18f, stroke(0xFFEAB8C6.toInt(), 3f))
            },
            foreground = {
                sticker(StickerKind.WaxSeal, 905f, 1215f, 130f, -8f)
                sticker(StickerKind.Leaf, 150f, 1235f, 90f, 60f)
            },
        )
    }

    private val polaroid by lazy {
        PostcardStyle(
            title = rect(135, 940, 945, 1040), photo = rect(135, 145, 945, 915), message = rect(135, 1050, 945, 1215),
            ink = INK, titleInk = INK, panel = PORCELAIN, radius = 6f, face = TitleFace.Hand, tilt = -2f,
            background = {
                drawColor(0xFFC98F86.toInt())
                scatter(11, 140) { x, y, r -> drawCircle(x, y, 4f + r.nextFloat() * 6f, paint(0x33FFFFFF)) }
                save()
                rotate(-2f, W / 2, H / 2)
                box(rect(97, 117, 1001, 1265), 16f, 0x40000000)
                box(rect(90, 100, 990, 1250), 16f, PORCELAIN)
                restore()
            },
            foreground = {
                tape(540f, 112f, 280f, -4f, 0xD9F7D978.toInt())
                sticker(StickerKind.Heart, 975f, 1235f, 110f, 14f)
            },
        )
    }

    private val scrapbook by lazy {
        PostcardStyle(
            title = rect(130, 100, 950, 220), photo = rect(100, 270, 980, 890), message = rect(130, 955, 950, 1240),
            ink = INK, titleInk = CHERRY, panel = CREAM, radius = 8f, border = 18f, borderColor = PORCELAIN, centred = false,
            background = { slots ->
                drawColor(0xFFC8A47A.toInt())
                scatter(3, 900) { x, y, r -> drawCircle(x, y, 1.5f + r.nextFloat() * 2f, paint(0x30583A1E)) }
                if (slots.photo == null) {
                    slots.textArea()?.let { box(it.grown(40f), 10f, CREAM) }
                } else {
                    slots.title?.let { box(it.grown(28f), 8f, CREAM) }
                    slots.message?.let { box(it.grown(36f), 8f, CREAM) }
                }
            },
            foreground = { slots ->
                val top = slots.photo?.top ?: slots.textArea()?.top?.minus(30f) ?: 100f
                tape(180f, top - 6f, 190f, -38f, 0xD9A8D8C8.toInt())
                tape(900f, top - 6f, 190f, 38f, 0xD9F4A9BC.toInt())
                sticker(StickerKind.Leaf, 1000f, 1280f, 130f, 20f)
                sticker(StickerKind.Daisy, 78f, 1282f, 120f)
            },
        )
    }

    private val strawberryMilk by lazy {
        PostcardStyle(
            title = rect(120, 905, 960, 995), photo = rect(100, 100, 980, 810), message = rect(120, 1005, 960, 1240),
            ink = INK, titleInk = CHERRY, panel = PORCELAIN, radius = 60f, border = 18f,
            background = { slots ->
                drawColor(0xFFFFE9EF.toInt())
                for (i in 0..8) drawRect(i * 135f, 0f, i * 135f + 67f, H, paint(0x55EF7A9C))
                for (i in 0..10) drawRect(0f, i * 135f, W, i * 135f + 67f, paint(0x55EF7A9C))
                slots.textArea()?.let { box(RectF(70f, it.top - 36f, 1010f, it.bottom + 40f), 54f, PORCELAIN) }
            },
            foreground = { slots ->
                val top = (slots.textArea()?.top ?: 1300f) - 38f
                sticker(StickerKind.Strawberry, 96f, top, 130f, -18f)
                sticker(StickerKind.Strawberry, 990f, top + 6f, 108f, 20f)
            },
        )
    }

    private val sunnyDay by lazy {
        PostcardStyle(
            title = rect(150, 85, 930, 185), photo = rect(165, 230, 915, 980), message = rect(120, 1045, 960, 1255),
            ink = INK, titleInk = 0xFF8A3B00.toInt(), panel = PORCELAIN, shape = PhotoShape.Oval, border = 22f,
            background = { slots ->
                drawColor(0xFFFFD45C.toInt())
                val fan = RectF(-600f, 605f - 1140f, W + 600f, 605f + 1140f)
                for (i in 0 until 24 step 2) drawArc(fan, i * 15f, 15f, true, paint(0xFFFFB347.toInt()))
                if (slots.photo == null) {
                    slots.textArea()?.let { box(it.grown(44f), 60f, PORCELAIN) }
                } else {
                    slots.title?.let { box(it.grown(20f), 70f, PORCELAIN) }
                    slots.message?.let { box(it.grown(38f), 50f, PORCELAIN) }
                }
            },
            foreground = {
                sticker(StickerKind.Sun, 960f, 262f, 170f, 8f)
                sticker(StickerKind.Daisy, 92f, 940f, 140f)
            },
        )
    }

    private val mintSoda by lazy {
        PostcardStyle(
            title = rect(125, 880, 955, 975), photo = rect(0, 0, 1080, 800), message = rect(125, 985, 955, 1240),
            ink = 0xFF17443A.toInt(), titleInk = 0xFF0F5C49.toInt(), panel = PORCELAIN, shape = PhotoShape.Wave,
            background = { slots ->
                drawColor(0xFFC3EEDD.toInt())
                for (i in 0..9) drawRect(i * 120f, 0f, i * 120f + 56f, H, paint(0xFFA6E3CC.toInt()))
                scatter(21, 46) { x, y, r ->
                    val radius = 10f + r.nextFloat() * 30f
                    drawCircle(x, y, radius, paint(0x66FFFFFF))
                    drawCircle(x, y, radius, stroke(0xCCFFFFFF.toInt(), 4f))
                    drawCircle(x - radius * 0.3f, y - radius * 0.3f, radius * 0.18f, paint(Color.WHITE))
                }
                slots.textArea()?.let { box(RectF(70f, it.top - 34f, 1010f, it.bottom + 44f), 90f, PORCELAIN) }
            },
            foreground = {
                sticker(StickerKind.Leaf, 1010f, 835f, 120f, -20f)
                sticker(StickerKind.Sparkle, 80f, 830f, 120f)
            },
        )
    }

    private val lavenderDream by lazy {
        PostcardStyle(
            title = rect(135, 950, 945, 1040), photo = rect(180, 95, 900, 890), message = rect(135, 1050, 945, 1245),
            ink = 0xFF33264F.toInt(), titleInk = 0xFF5A3E9B.toInt(), panel = PORCELAIN, shape = PhotoShape.Arch, border = 18f,
            background = { slots ->
                gradient(0xFFB9A3E8.toInt(), 0xFFF6CFE3.toInt())
                scatter(5, 40) { x, y, r -> drawPath(sparklePath(x, y, 8f + r.nextFloat() * 20f), paint(Color.WHITE)) }
                val cloud = paint(0xFFEDE4FB.toInt())
                for (i in 0..9) drawCircle(i * 125f, 915f + (i % 3) * 22f, 95f, cloud)
                drawRect(0f, 915f, W, H, cloud)
                slots.textArea()?.let { box(RectF(90f, it.top - 36f, 990f, it.bottom + 42f), 60f, PORCELAIN) }
            },
            foreground = {
                sticker(StickerKind.Moon, 130f, 170f, 150f, -14f)
                sticker(StickerKind.Star, 955f, 300f, 100f, 12f)
                sticker(StickerKind.Star, 105f, 720f, 74f, -12f)
            },
        )
    }

    private val blueberryNight by lazy {
        PostcardStyle(
            title = rect(100, 95, 830, 220), photo = rect(100, 260, 980, 900), message = rect(100, 950, 980, 1255),
            ink = CREAM, titleInk = 0xFFFFE08A.toInt(), panel = NAVY, radius = 28f, border = 8f, borderColor = 0xFFFFD56B.toInt(),
            centred = false,
            background = { slots ->
                drawColor(NAVY)
                scatter(8, 130) { x, y, r -> drawCircle(x, y, 1.5f + r.nextFloat() * 3f, paint(0xCCFFFFFF.toInt())) }
                scatter(9, 14) { x, y, r -> drawPath(sparklePath(x, y, 10f + r.nextFloat() * 14f), paint(0xFFFFE08A.toInt())) }
                // A calm patch so stars never run through the words.
                if (slots.photo == null) slots.textArea()?.let { box(it.grown(36f), 36f, NAVY) }
                else {
                    slots.title?.let { box(it.grown(12f), 20f, NAVY) }
                    slots.message?.let { box(it.grown(24f), 28f, NAVY) }
                }
                drawRoundRect(rect(36, 36, 1044, 1314), 36f, 36f, stroke(0xFF4A57A0.toInt(), 5f))
            },
            foreground = {
                sticker(StickerKind.Moon, 940f, 150f, 150f, 16f)
                sticker(StickerKind.Cloud, 960f, 1290f, 130f)
            },
        )
    }

    private val peachPicnic by lazy {
        PostcardStyle(
            title = rect(175, 860, 905, 950), photo = rect(170, 170, 910, 825), message = rect(175, 960, 905, 1180),
            ink = INK, titleInk = 0xFFA0431F.toInt(), panel = CREAM, radius = 200f, border = 10f, borderColor = 0xFFFFAD85.toInt(),
            background = {
                drawColor(0xFFFFC3A0.toInt())
                for (i in 0..15) if (i % 2 == 0) drawRect(i * 72f, 0f, i * 72f + 72f, H, paint(0x55F26B4E))
                for (i in 0..19) if (i % 2 == 0) drawRect(0f, i * 72f, W, i * 72f + 72f, paint(0x55F26B4E))
                val cream = paint(CREAM)
                box(rect(110, 110, 970, 1240), 20f, CREAM)
                for (i in 0..11) {
                    val x = 110f + i * (860f / 11)
                    drawCircle(x, 110f, 44f, cream)
                    drawCircle(x, 1240f, 44f, cream)
                }
                for (i in 0..14) {
                    val y = 110f + i * (1130f / 14)
                    drawCircle(110f, y, 44f, cream)
                    drawCircle(970f, y, 44f, cream)
                }
            },
            foreground = {
                sticker(StickerKind.Strawberry, 160f, 1240f, 120f, -16f)
                sticker(StickerKind.RositFlower, 920f, 1240f, 120f)
                sticker(StickerKind.Leaf, 930f, 120f, 100f)
            },
        )
    }

    private val airmail by lazy {
        PostcardStyle(
            title = rect(100, 115, 760, 245), photo = rect(100, 300, 980, 890), message = rect(100, 935, 980, 1245),
            ink = 0xFF1F2F52.toInt(), titleInk = 0xFF1F4E96.toInt(), panel = CREAM, radius = 6f, border = 6f,
            borderColor = 0xFF1F2F52.toInt(), centred = false,
            background = { slots ->
                drawColor(CREAM)
                var x = -H
                var red = true
                while (x < W + H) {
                    val stripe = path { moveTo(x, 0f); lineTo(x + 46f, 0f); lineTo(x + 46f - H, H); lineTo(x - H, H); close() }
                    drawPath(stripe, paint(if (red) 0xFFD9475B.toInt() else 0xFF3E73C4.toInt()))
                    x += 84f
                    red = !red
                }
                box(rect(44, 44, 1036, 1306), 10f, CREAM)
                slots.message?.let { ruled(RectF(it.left, it.top, it.right, it.bottom + 20f), 78f, 0x2E1F2F52) }
            },
            foreground = {
                sticker(StickerKind.Stamp, 920f, 170f, 175f, 5f)
                val mark = stroke(0x99405070.toInt(), 5f)
                drawCircle(815f, 205f, 56f, mark)
                for (i in 0..3) {
                    val y = 175f + i * 20f
                    drawPath(path { moveTo(770f, y); quadTo(795f, y - 14f, 815f, y); quadTo(838f, y + 14f, 862f, y) }, mark)
                }
            },
        )
    }

    private val confettiParty by lazy {
        PostcardStyle(
            title = rect(110, 180, 970, 300), photo = rect(130, 345, 950, 955), message = rect(120, 1020, 960, 1250),
            ink = INK, titleInk = 0xFF6B34B8.toInt(), panel = PORCELAIN, radius = 34f, border = 20f, borderColor = 0xFF9B6BE8.toInt(),
            background = { slots ->
                drawColor(0xFFFFF4C7.toInt())
                val colors = intArrayOf(0xFFEF476F.toInt(), 0xFF3A86FF.toInt(), 0xFF06C18F.toInt(), 0xFFFF9F1C.toInt(), 0xFF9B6BE8.toInt())
                scatter(2, 260) { x, y, r ->
                    val color = paint(colors[r.nextInt(colors.size)])
                    save()
                    rotate(r.nextFloat() * 180f, x, y)
                    if (r.nextBoolean()) drawRect(x - 14f, y - 6f, x + 14f, y + 6f, color) else drawCircle(x, y, 8f, color)
                    restore()
                }
                if (slots.photo == null) {
                    slots.textArea()?.let { box(it.grown(44f), 40f, PORCELAIN) }
                } else {
                    slots.title?.let { box(it.grown(16f), 70f, PORCELAIN) }
                    slots.message?.let { box(it.grown(34f), 40f, PORCELAIN) }
                }
                // Bunting.
                drawPath(path { moveTo(0f, 28f); quadTo(W / 2, 120f, W, 28f) }, stroke(0xFF5A4A66.toInt(), 5f))
                for (i in 0..8) {
                    val t = (i + 0.5f) / 9f
                    val x = t * W
                    val y = 28f + 184f * t * (1f - t)
                    drawPath(path { moveTo(x - 44f, y - 4f); lineTo(x + 44f, y - 4f); lineTo(x, y + 80f); close() }, paint(colors[i % colors.size]))
                }
            },
            foreground = {
                sticker(StickerKind.PartyHat, 118f, 350f, 170f, -24f)
                sticker(StickerKind.Balloon, 990f, 940f, 190f, 10f)
            },
        )
    }

    private val cherryBlossom by lazy {
        PostcardStyle(
            title = rect(130, 200, 950, 305), photo = rect(150, 600, 930, 1260), message = rect(130, 315, 950, 560),
            ink = 0xFF4A2433.toInt(), titleInk = CHERRY, panel = 0xFFFFF0F4.toInt(), shape = PhotoShape.Arch, border = 16f,
            background = {
                drawColor(0xFFFFF0F4.toInt())
                scatter(14, 60) { x, y, r ->
                    // Petals stay at the edges, away from the words.
                    if (x < 100f || x > 980f || y > 580f) {
                        save()
                        rotate(r.nextFloat() * 360f, x, y)
                        drawOval(RectF(x - 9f, y - 17f, x + 9f, y + 17f), paint(0xFFF7B3C8.toInt()))
                        restore()
                    }
                }
                val bark = stroke(0xFF7A4B45.toInt(), 22f)
                drawPath(path { moveTo(-20f, 120f); cubicTo(160f, 60f, 300f, 170f, 520f, 90f) }, bark)
                drawPath(path { moveTo(200f, 112f); quadTo(250f, 170f, 330f, 170f) }, stroke(0xFF7A4B45.toInt(), 12f))
                drawPath(path { moveTo(1100f, 1330f); quadTo(980f, 1290f, 930f, 1200f) }, bark)
            },
            foreground = {
                sticker(StickerKind.CherryBloom, 90f, 108f, 140f)
                sticker(StickerKind.CherryBloom, 255f, 100f, 100f, 25f)
                sticker(StickerKind.CherryBloom, 350f, 168f, 80f, 40f)
                sticker(StickerKind.CherryBloom, 510f, 92f, 120f, 12f)
                sticker(StickerKind.CherryBloom, 985f, 1260f, 150f, 30f)
                sticker(StickerKind.CherryBloom, 930f, 1185f, 90f)
            },
        )
    }

    private val filmStrip by lazy {
        PostcardStyle(
            title = rect(90, 80, 990, 200), photo = rect(40, 335, 1040, 885), message = rect(90, 1005, 990, 1265),
            ink = CREAM, titleInk = 0xFFFFD56B.toInt(), panel = CHARCOAL, radius = 12f, face = TitleFace.Hand,
            background = { slots ->
                drawColor(CHARCOAL)
                if (slots.photo != null) {
                    val band = RectF(0f, slots.photo.top - 80f, W, slots.photo.bottom + 80f)
                    drawRect(band, paint(0xFF08070A.toInt()))
                    for (i in 0..12) {
                        val x = 14f + i * 84f
                        box(RectF(x, band.top + 18f, x + 48f, band.top + 60f), 9f, CREAM)
                        box(RectF(x, band.bottom - 60f, x + 48f, band.bottom - 18f), 9f, CREAM)
                    }
                } else {
                    for (i in 0..12) {
                        val x = 14f + i * 84f
                        box(RectF(x, 30f, x + 48f, 72f), 9f, CREAM)
                        box(RectF(x, H - 72f, x + 48f, H - 30f), 9f, CREAM)
                    }
                }
            },
            foreground = { slots -> if (slots.photo != null) sticker(StickerKind.Star, 1000f, 250f, 90f, 14f) },
        )
    }

    private val heartFrame by lazy {
        PostcardStyle(
            title = rect(130, 945, 950, 1040), photo = rect(90, 90, 990, 880), message = rect(130, 1050, 950, 1245),
            ink = INK, titleInk = CHERRY, panel = CREAM, shape = PhotoShape.Heart, border = 24f, borderColor = 0xFFFFD3DE.toInt(),
            background = { slots ->
                drawColor(0xFFA32850.toInt())
                for (row in 0..13) for (column in 0..10) {
                    val x = column * 112f + if (row % 2 == 0) 0f else 56f
                    drawPath(heartPath(x, row * 104f, 34f), paint(0xFFC04A6F.toInt()))
                }
                slots.textArea()?.let { box(RectF(80f, it.top - 34f, 1000f, it.bottom + 42f), 44f, CREAM) }
            },
            foreground = {
                sticker(StickerKind.Bow, 540f, 905f, 150f)
                sticker(StickerKind.Sparkle, 960f, 110f, 140f)
            },
        )
    }

    private val stickerBomb by lazy {
        PostcardStyle(
            title = rect(165, 840, 915, 930), photo = rect(160, 175, 920, 810), message = rect(165, 940, 915, 1175),
            ink = INK, titleInk = 0xFF1B57A8.toInt(), panel = PORCELAIN, radius = 30f,
            background = {
                drawColor(0xFF6CC4F5.toInt())
                for (row in 0..19) for (column in 0..15) {
                    drawCircle(column * 72f + if (row % 2 == 0) 0f else 36f, row * 72f, 7f, paint(0x66FFFFFF))
                }
                box(rect(120, 135, 960, 1215), 50f, PORCELAIN)
            },
            foreground = {
                val ring = listOf(
                    StickerKind.Rainbow, StickerKind.Heart, StickerKind.Daisy, StickerKind.Star, StickerKind.Butterfly,
                    StickerKind.Cake, StickerKind.Strawberry, StickerKind.Cloud, StickerKind.Rose, StickerKind.Bow,
                    StickerKind.Sun, StickerKind.Balloon, StickerKind.PawPrint, StickerKind.CherryBloom,
                )
                val spots = listOf(
                    105f to 85f, 325f to 70f, 540f to 62f, 765f to 75f, 975f to 100f,
                    62f to 480f, 1018f to 520f, 60f to 860f, 1020f to 900f,
                    105f to 1255f, 325f to 1280f, 545f to 1285f, 765f to 1275f, 975f to 1250f,
                )
                spots.forEachIndexed { index, (x, y) ->
                    val size = if (x < 100f || x > 1000f) 105f else 140f
                    sticker(ring[index % ring.size], x, y, size, (cos(index * 2.0) * 18).toFloat() + sin(index.toDouble()).toFloat() * 6f)
                }
            },
        )
    }

    /** The clip for the picture area. */
    fun clip(style: PostcardStyle, area: RectF): Path = path {
        when (style.shape) {
            PhotoShape.Rounded -> {
                val radius = minOf(style.radius, area.width() / 2, area.height() / 2)
                addRoundRect(area, radius, radius, Path.Direction.CW)
            }
            PhotoShape.Oval -> {
                val side = minOf(area.width(), area.height()) / 2
                addCircle(area.centerX(), area.centerY(), side, Path.Direction.CW)
            }
            PhotoShape.Heart -> {
                val heart = heartPath(0f, 0f, 200f)
                val bounds = RectF().also { heart.computeBounds(it, true) }
                heart.transform(Matrix().apply { setRectToRect(bounds, area, Matrix.ScaleToFit.FILL) })
                addPath(heart)
            }
            PhotoShape.Arch -> {
                val radius = minOf(area.width() / 2, area.height() / 2)
                val bottom = 28f
                addRoundRect(area, floatArrayOf(radius, radius, radius, radius, bottom, bottom, bottom, bottom), Path.Direction.CW)
            }
            PhotoShape.Wave -> {
                moveTo(area.left, area.top)
                lineTo(area.right, area.top)
                lineTo(area.right, area.bottom - 30f)
                val step = area.width() / 6
                for (i in 0 until 6) {
                    val from = area.right - i * step
                    quadTo(from - step / 2, area.bottom + if (i % 2 == 0) 30f else -80f, from - step, area.bottom - 30f)
                }
                close()
            }
        }
    }
}
