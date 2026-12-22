package com.peterish8.rosit.features.keepsakes

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.peterish8.rosit.R
import java.io.File
import java.util.UUID

/** Its own provider class so it cannot collide with another FileProvider declaration. */
class KeepsakeFileProvider : FileProvider()

/** One picture on a page. Either part may be absent: a text-only month is drawn as paper excerpts. */
data class KeepsakeTile(val photo: File?, val caption: String)

data class KeepsakePage(val title: String, val message: String, val tiles: List<KeepsakeTile>)

/**
 * Renders a page to a bitmap. The preview shows this exact bitmap and sharing writes this exact
 * bitmap, so the crop and any truncation are visible before anything leaves the app.
 * Only pixels are exported: original files and their metadata (including location) are not.
 */
object KeepsakeExport {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    const val MAX_TILES = 4

    private const val INK = 0xFF38272E.toInt()
    private const val PORCELAIN = 0xFFFFFCF8.toInt()
    private const val PLACEHOLDER = 0xFFF5DCE3.toInt()
    private const val GAP = 14f
    private const val TITLE_MAX = 76f
    private const val TITLE_MIN = 40f
    private const val MESSAGE_MAX = 54f
    private const val MESSAGE_COMFORT = 36f
    private const val MESSAGE_MIN = 28f
    private const val CAPTION = 30f

    /**
     * [outputWidth] smaller than [WIDTH] draws the very same card scaled down, for thumbnails.
     * [stickers] are drawn last, with the same code the decorate editor uses.
     */
    fun render(
        context: Context,
        template: KeepsakeTemplate,
        page: KeepsakePage,
        stickers: List<StickerPlacement> = emptyList(),
        outputWidth: Int = WIDTH,
    ): Bitmap {
        val scale = outputWidth / WIDTH.toFloat()
        val bitmap = Bitmap.createBitmap(outputWidth, (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        val style = PostcardStyles.of(template)
        val fonts = Fonts(font(context, R.font.fraunces), font(context, R.font.dm_sans), font(context, R.font.caveat))
        val tiles = page.tiles.take(MAX_TILES)
        val slots = layout(style, page, fonts.body)

        style.background.invoke(canvas, slots)
        canvas.save()
        canvas.rotate(style.tilt, WIDTH / 2f, HEIGHT / 2f)
        slots.photo?.let { pictures(canvas, style, it, tiles, fonts.body, scale) }
        slots.title?.let {
            val face = if (style.face == TitleFace.Hand) fonts.hand else Typeface.create(fonts.display, Typeface.BOLD)
            fitted(canvas, page.title, it, face, style.titleInk, TITLE_MAX, TITLE_MIN, 2, style.centred, centreVertically = true)
        }
        slots.message?.let {
            fitted(canvas, page.message, it, fonts.body, style.ink, MESSAGE_MAX, MESSAGE_MIN, Int.MAX_VALUE, style.centred, centreVertically = slots.photo == null || style.centred)
        }
        canvas.restore()
        style.foreground.invoke(canvas, slots)
        StickerArt.drawAll(canvas, stickers)
        return bitmap
    }

    private class Fonts(val display: Typeface, val body: Typeface, val hand: Typeface)

    /**
     * Gives unused space to what is there: no title, no message or no picture each hand their room to
     * a neighbour, and a long message takes up to 40% of the picture before it is ever shortened.
     */
    internal fun layout(style: PostcardStyle, page: KeepsakePage, face: Typeface = Typeface.DEFAULT): Slots {
        val hasPhoto = page.tiles.any { it.photo != null || it.caption.isNotBlank() }
        var photo: RectF? = if (hasPhoto) RectF(style.photo) else null
        var title: RectF? = if (page.title.isNotBlank()) RectF(style.title) else null
        var message: RectF? = if (page.message.isNotBlank()) RectF(style.message) else null

        if (photo == null) {
            val all = RectF(style.photo).apply { union(style.title); union(style.message) }
            // Keep to the text column and leave breathing room where the picture would have been.
            val area = RectF(style.message.left, maxOf(all.top, 190f), style.message.right, minOf(all.bottom, 1170f))
            if (title != null && message != null) {
                title = RectF(area.left, area.top, area.right, area.top + style.title.height() * 1.6f)
                message = RectF(area.left, title.bottom + 24f, area.right, area.bottom)
            } else if (title != null) {
                title = area
            } else if (message != null) {
                message = area
            }
            return Slots(null, title, message)
        }

        if (title == null && message != null) {
            // The message inherits the title's room when they are neighbours, else the picture does.
            if (style.title.bottom <= style.message.top && style.title.top >= style.photo.centerY()) {
                message.top = style.title.top
            } else if (style.title.bottom <= style.message.top && style.title.bottom > style.photo.bottom - 1f) {
                message.top = style.title.top
            } else {
                absorb(photo, style.title)
            }
        }
        if (message == null) {
            absorb(photo, style.message)
            if (title == null) absorb(photo, style.title)
            else if (style.title.top >= style.photo.bottom) {
                // Slide a title that sits under the picture down to the bottom of the card.
                val shift = style.message.bottom - title.bottom
                title.offset(0f, shift)
                photo = RectF(style.photo).apply { bottom += shift }
            }
        }
        val words = message
        if (words != null) {
            val needed = textLayout(page.message, face, 0, MESSAGE_COMFORT, words.width().toInt(), Int.MAX_VALUE, false).height
            val extra = minOf(needed - words.height(), photo.height() * 0.4f)
            if (extra > 0f) {
                if (words.top >= photo.centerY()) {
                    if (title != null && title.top >= photo.centerY()) title.offset(0f, -extra)
                    photo.bottom -= extra
                    words.top -= extra
                } else {
                    words.bottom += extra
                    photo.top += extra
                }
            }
        }
        return Slots(photo, title, message)
    }

    /** Stretches the picture into the room [freed] leaves, above or below it. */
    private fun absorb(photo: RectF, freed: RectF) {
        if (freed.top >= photo.centerY()) photo.bottom = maxOf(photo.bottom, freed.bottom)
        else if (freed.bottom <= photo.centerY()) photo.top = minOf(photo.top, freed.top)
    }

    private fun cells(area: RectF, count: Int): List<RectF> {
        val midX = area.centerX()
        val midY = area.centerY()
        val half = GAP / 2
        return when (count) {
            0, 1 -> listOf(area)
            2 -> if (area.width() >= area.height()) {
                listOf(RectF(area.left, area.top, midX - half, area.bottom), RectF(midX + half, area.top, area.right, area.bottom))
            } else {
                listOf(RectF(area.left, area.top, area.right, midY - half), RectF(area.left, midY + half, area.right, area.bottom))
            }
            3 -> listOf(
                RectF(area.left, area.top, midX - half, area.bottom),
                RectF(midX + half, area.top, area.right, midY - half),
                RectF(midX + half, midY + half, area.right, area.bottom),
            )
            else -> listOf(
                RectF(area.left, area.top, midX - half, midY - half),
                RectF(midX + half, area.top, area.right, midY - half),
                RectF(area.left, midY + half, midX - half, area.bottom),
                RectF(midX + half, midY + half, area.right, area.bottom),
            )
        }
    }

    private fun pictures(canvas: Canvas, style: PostcardStyle, area: RectF, tiles: List<KeepsakeTile>, face: Typeface, scale: Float) {
        val shown = tiles.filter { it.photo != null || it.caption.isNotBlank() }
        // Captioned pages (stories and recaps) keep square corners so no words are cut off.
        val captioned = shown.any { it.caption.isNotBlank() }
        if (captioned) {
            cells(area, shown.size).forEachIndexed { index, cell -> captionedCell(canvas, cell, shown[index], face, scale) }
            return
        }
        val clip = PostcardStyles.clip(style, area)
        if (style.border > 0f) {
            canvas.drawPath(clip, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.borderColor
                this.style = Paint.Style.STROKE
                strokeWidth = style.border * 2
                strokeJoin = Paint.Join.ROUND
            })
        }
        // A saved layer gives the shaped edge anti-aliasing, which clipPath does not.
        val layer = canvas.saveLayer(RectF(area).apply { inset(-40f, -40f) }, null)
        canvas.drawPath(clip, fill(PORCELAIN))
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
        cells(area, shown.size).forEachIndexed { index, cell -> shown[index].photo?.let { photo(canvas, it, cell, scale, mask) } }
        canvas.restoreToCount(layer)
    }

    private fun captionedCell(canvas: Canvas, cell: RectF, tile: KeepsakeTile, face: Typeface, scale: Float) {
        canvas.drawRoundRect(cell, 16f, 16f, fill(PORCELAIN))
        val inner = RectF(cell).apply { inset(14f, 14f) }
        val photo = tile.photo
        if (photo == null) {
            fitted(canvas, tile.caption, inner, face, INK, 40f, 24f, Int.MAX_VALUE, centred = true, centreVertically = true)
            return
        }
        val words = if (tile.caption.isBlank()) 0f else minOf(CAPTION * 3.2f, inner.height() * 0.3f)
        photo(canvas, photo, RectF(inner.left, inner.top, inner.right, inner.bottom - words), scale)
        if (words > 0f) {
            fitted(canvas, tile.caption, RectF(inner.left, inner.bottom - words + 8f, inner.right, inner.bottom), face, INK, CAPTION, 24f, 2, centred = true, centreVertically = true)
        }
    }

    /** Call only from an explicit share action. */
    /** Writing the picture takes long enough to be felt, so it never happens while the screen is moving. */
    fun write(context: Context, bitmap: Bitmap): File {
        val directory = File(context.cacheDir, "keepsake_exports").apply { mkdirs() }
        val stale = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        directory.listFiles()?.filter { it.lastModified() < stale }?.forEach { it.delete() }
        val file = File(directory, "rosit-keepsake-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Export failed" } }
        return file
    }
    fun share(context: Context, bitmap: Bitmap) = share(context, write(context, bitmap))
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.keepsakes.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)

        context.startActivity(Intent.createChooser(send, "Share keepsake"))
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun font(context: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT

    /** Wrapped text. System font fallback covers Tamil, with taller lines where it needs them. */
    internal fun textLayout(value: String, face: Typeface, color: Int, size: Float, width: Int, maxLines: Int, centred: Boolean): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color }
        val builder = StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(if (centred) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.08f)
        if (maxLines != Int.MAX_VALUE) builder.setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
        if (Build.VERSION.SDK_INT >= 28) builder.setUseLineSpacingFromFallbacks(true)
        return builder.build()
    }

    /** The largest size from [max] down to [min] that fits [box]; at [min] the rest is ellipsized. */
    private fun fitted(
        canvas: Canvas, value: String, box: RectF, face: Typeface, color: Int,
        max: Float, min: Float, maxLines: Int, centred: Boolean, centreVertically: Boolean,
    ) {
        if (value.isBlank()) return
        val width = box.width().toInt()
        var size = max
        var layout = textLayout(value, face, color, size, width, Int.MAX_VALUE, centred)
        while (size > min && (layout.height > box.height() || layout.lineCount > maxLines)) {
            size -= 2f
            layout = textLayout(value, face, color, size, width, Int.MAX_VALUE, centred)
        }
        if (layout.height > box.height() || layout.lineCount > maxLines) {
            var lines = 0
            while (lines < layout.lineCount && layout.getLineBottom(lines) <= box.height()) lines++
            layout = textLayout(value, face, color, size, width, lines.coerceIn(1, maxLines), centred)
        }
        canvas.save()
        canvas.translate(box.left, box.top + if (centreVertically) maxOf(0f, (box.height() - layout.height) / 2) else 0f)
        layout.draw(canvas)
        canvas.restore()
    }

    /** Centre-crops a downsampled, upright copy of [file] into [target]. */
    private fun photo(canvas: Canvas, file: File, target: RectF, outputScale: Float, paint: Paint = Paint()) {
        paint.isFilterBitmap = true
        val bitmap = decode(file, (target.width() * outputScale).toInt(), (target.height() * outputScale).toInt())
        if (bitmap == null) {
            paint.color = PLACEHOLDER
            canvas.drawRect(target, paint)
            return
        }
        val scale = maxOf(target.width() / bitmap.width, target.height() / bitmap.height)
        val w = (target.width() / scale).toInt()
        val h = (target.height() / scale).toInt()
        val source = Rect((bitmap.width - w) / 2, (bitmap.height - h) / 2, (bitmap.width + w) / 2, (bitmap.height + h) / 2)
        canvas.drawBitmap(bitmap, source, target, paint)
        bitmap.recycle()
    }

    private fun decode(file: File, width: Int, height: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = maxOf(width, height)
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longest) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val orientation = runCatching {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { if (it !== bitmap) bitmap.recycle() }
    }
}
