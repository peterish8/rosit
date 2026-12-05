package com.peterish8.rosit.features.keepsakes

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.peterish8.rosit.R
import com.peterish8.rosit.ui.LockSession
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

    private const val PAPER = 0xFFFFF8F0.toInt()
    private const val PORCELAIN = 0xFFFFFCF8.toInt()
    private const val INK = 0xFF38272E.toInt()
    private const val CHERRY = 0xFFA8324B.toInt()
    private const val PINK = 0xFFF5DCE3.toInt()
    private const val MARGIN = 72f

    fun render(context: Context, template: KeepsakeTemplate, page: KeepsakePage): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (template == KeepsakeTemplate.Letter) PINK else PAPER)
        val display = font(context, R.font.fraunces)
        val body = font(context, R.font.dm_sans)
        val tiles = page.tiles.take(MAX_TILES)
        val width = WIDTH - MARGIN * 2
        when (template) {
            KeepsakeTemplate.Letter -> {
                canvas.drawRoundRect(RectF(36f, 36f, WIDTH - 36f, HEIGHT - 36f), 28f, 28f, fill(PORCELAIN))
                var y = MARGIN + 12f
                y += text(canvas, page.title, MARGIN, y, width, 58f, display, CHERRY, 2) + 28f
                tiles.firstOrNull()?.photo?.let {
                    photo(canvas, it, RectF(MARGIN, y, MARGIN + width, y + 620f))
                    y += 660f
                }
                val message = page.message.ifBlank { tiles.firstOrNull()?.caption.orEmpty() }
                text(canvas, message, MARGIN, y, width, 40f, body, INK, ((HEIGHT - MARGIN - y) / 54f).toInt())
            }
            KeepsakeTemplate.Polaroid -> {
                val frame = RectF(90f, 110f, WIDTH - 90f, HEIGHT - 110f)
                canvas.save()
                canvas.rotate(-1.5f, WIDTH / 2f, HEIGHT / 2f)
                canvas.drawRoundRect(frame, 14f, 14f, fill(PORCELAIN))
                val window = RectF(frame.left + 40f, frame.top + 40f, frame.right - 40f, frame.top + 820f)
                val image = tiles.firstOrNull()?.photo
                if (image != null) photo(canvas, image, window) else canvas.drawRect(window, fill(PINK))
                var y = window.bottom + 32f
                y += text(canvas, page.title, window.left, y, window.width(), 46f, display, INK, 1) + 16f
                text(canvas, page.message.ifBlank { tiles.firstOrNull()?.caption.orEmpty() }, window.left, y, window.width(), 32f, body, INK, 4)
                canvas.restore()
            }
            KeepsakeTemplate.Scrapbook -> {
                var y = MARGIN
                y += text(canvas, page.title, MARGIN, y, width, 58f, display, CHERRY, 2) + 12f
                if (page.message.isNotBlank()) y += text(canvas, page.message, MARGIN, y, width, 34f, body, INK, 3) + 12f
                y += 12f
                val columns = if (tiles.size > 1) 2 else 1
                val rows = (tiles.size + columns - 1) / columns
                if (rows > 0) {
                    val gap = 28f
                    val cellWidth = (width - gap * (columns - 1)) / columns
                    val cellHeight = (HEIGHT - MARGIN - y - gap * (rows - 1)) / rows
                    tiles.forEachIndexed { index, tile ->
                        val left = MARGIN + (index % columns) * (cellWidth + gap)
                        val top = y + (index / columns) * (cellHeight + gap)
                        canvas.drawRoundRect(RectF(left, top, left + cellWidth, top + cellHeight), 14f, 14f, fill(PORCELAIN))
                        var textTop = top + 24f
                        var lines = ((cellHeight - 48f) / 42f).toInt()
                        tile.photo?.let {
                            val bottom = top + cellHeight - 110f
                            photo(canvas, it, RectF(left + 18f, top + 18f, left + cellWidth - 18f, bottom))
                            textTop = bottom + 14f
                            lines = 2
                        }
                        text(canvas, tile.caption, left + 24f, textTop, cellWidth - 48f, 30f, body, INK, lines)
                    }
                    // One strip of tape.
                    canvas.drawRect(WIDTH / 2f - 90f, y - 18f, WIDTH / 2f + 90f, y + 22f, fill(0xB3F7E8BB.toInt()))
                }
            }
        }
        return bitmap
    }

    /** Call only from an explicit share action. */
    fun share(context: Context, bitmap: Bitmap) {
        val directory = File(context.cacheDir, "keepsake_exports").apply { mkdirs() }
        val stale = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        directory.listFiles()?.filter { it.lastModified() < stale }?.forEach { it.delete() }
        val file = File(directory, "rosit-keepsake-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Export failed" } }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.keepsakes.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        LockSession.shared.expectExternal()
        context.startActivity(Intent.createChooser(send, "Share keepsake"))
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun font(context: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT

    /** Draws wrapped, ellipsized text and returns the height used. System fallback covers Tamil. */
    private fun text(canvas: Canvas, value: String, x: Float, y: Float, width: Float, size: Float, face: Typeface, color: Int, maxLines: Int): Float {
        if (value.isBlank() || maxLines < 1) return 0f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color }
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    /** Centre-crops a downsampled, upright copy of [file] into [target]. */
    private fun photo(canvas: Canvas, file: File, target: RectF) {
        val bitmap = decode(file, target.width().toInt(), target.height().toInt())
        if (bitmap == null) {
            canvas.drawRect(target, fill(PINK))
            return
        }
        val scale = maxOf(target.width() / bitmap.width, target.height() / bitmap.height)
        val w = (target.width() / scale).toInt()
        val h = (target.height() / scale).toInt()
        val source = Rect((bitmap.width - w) / 2, (bitmap.height - h) / 2, (bitmap.width + w) / 2, (bitmap.height + h) / 2)
        canvas.drawBitmap(bitmap, source, target, Paint(Paint.FILTER_BITMAP_FLAG))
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
