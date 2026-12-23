package com.peterish8.rosit.v2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.peterish8.rosit.R
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.roundToInt

/** The hour of the app's light outside the app: the one chosen in Settings, or the clock. */
fun hourNow(prefs: V2Prefs) = hourOf(prefs) ?: (LocalTime.now().toSecondOfDay() / 3600f)

/** The app's sky, sun or moon and sea at one hour, as a still picture with round corners. For places Compose can not draw. */
internal fun skyPicture(context: Context, hour: Float, w: Int, h: Int, round: Float): Bitmap {
    val wide = max(1, w); val tall = max(1, h); val made = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888); val c = Canvas(made)
    val sea = tall * .6f; val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Measured from the horizon: one unit up is the top of the arc, 300 down is well under the water.
    val light = lightAt(hour, 0f, 1f)
    fun fill(from: Float, to: Float, colors: List<Color>, alpha: Float) {
        if (alpha <= .004f) return
        paint.shader = LinearGradient(0f, from, 0f, to, colors.map { it.toArgb() }.toIntArray(), null, Shader.TileMode.CLAMP); paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        c.drawRect(0f, from, wide.toFloat(), to, paint); paint.shader = null; paint.alpha = 255
    }
    val skies = listOf(Skies.Dusk to 1f, Skies.Dawn to light.dawn, Skies.Noon to light.noon, Skies.Night to light.night)
    skies.forEach { (colors, u) -> fill(0f, sea, colors, u) }
    fun place(id: Int, y: Float, x: Float, size: Float) {
        val at = if (y <= 0f) sea - .04f * tall + y * .34f * tall else sea - .04f * tall + y / 300 * tall
        if (at - size * .12f > sea) return
        val picture = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false; inSampleSize = 2 }) ?: return
        val cx = wide / 2f + x / 390f * wide; c.drawBitmap(picture, null, RectF(cx - size / 2, at - size / 2, cx + size / 2, at + size / 2), paint)
    }
    place(R.drawable.sun_low, light.sun, light.sunx, tall * 1.5f)
    place(R.drawable.moon, light.moon + 8, light.moonx, tall * .26f)
    BitmapFactory.decodeResource(context.resources, R.drawable.sea, BitmapFactory.Options().apply { inScaled = false })?.let { water ->
        val deep = (water.width * (tall - sea) / wide).roundToInt().coerceIn(1, water.height)
        paint.colorFilter = ColorMatrixColorFilter(seaMatrix(light.dawn, light.noon, light.night)); c.drawBitmap(water, Rect(0, 0, water.width, deep), RectF(0f, sea, wide.toFloat(), tall.toFloat()), paint); paint.colorFilter = null
    }
    // Far water lies in the same air as the sky, and the near water is dark enough for white words.
    val far = skies.fold(Color.Black) { under, (colors, u) -> lerp(under, colors.last(), u.coerceIn(0f, 1f)) }
    fill(sea, sea + tall * .16f, listOf(far.copy(alpha = .92f), far.copy(alpha = .4f), far.copy(alpha = 0f)), 1f)
    c.drawColor(toneAt(hour).toArgb())
    fill(tall * .45f, tall.toFloat(), listOf(Color(4, 6, 22, 0), Color(4, 6, 22, 170)), 1f)
    val out = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
    paint.shader = BitmapShader(made, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Canvas(out).drawRoundRect(0f, 0f, wide.toFloat(), tall.toFloat(), round, round, paint)
    return out
}
