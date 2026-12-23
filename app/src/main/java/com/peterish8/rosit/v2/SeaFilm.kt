package com.peterish8.rosit.v2

import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.peterish8.rosit.R

/** The film is the sea at dusk. The other three hours are the same waves in other colours, measured from the pictures frame by frame: red, green, blue and what is added, for each. */
private val DAWN = floatArrayOf(.814f, .327f, -.144f, 3.338f, .328f, .498f, .241f, 10.147f, .406f, -.243f, .745f, 25.432f)
private val NOON = floatArrayOf(-.195f, .778f, .128f, -3.246f, .114f, .547f, .122f, 25.416f, .235f, .373f, .15f, 66.032f)
private val NIGHT = floatArrayOf(-.043f, .67f, -.193f, 2.075f, .087f, .503f, -.124f, 4.683f, .349f, .236f, -.064f, 17.6f)
private val DUSK = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)
/** Android's colour matrix for a mixture of hours, mixed the way the skies lie over each other. */
internal fun seaMatrix(dawn: Float, noon: Float, night: Float): FloatArray = FloatArray(20).also { all ->
    for (i in 0 until 12) { var v = DUSK[i]; for ((other, u) in arrayOf(DAWN to dawn, NOON to noon, NIGHT to night)) v += (other[i] - v) * u.coerceIn(0f, 1f); all[i / 4 * 5 + if (i % 4 == 3) 4 else i % 4] = v }
    all[18] = 1f
}

/** The moving sea, on a loop, over the same sea standing still. If the phone can not play it, the still one stays. */
@Composable internal fun SeaFilm(speed: Float, colours: () -> FloatArray) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    AndroidView(factory = { SeaView(it) }, modifier = Modifier.fillMaxSize(), update = { it.speed(speed); it.colour(colours()) })
}

private class SeaView(context: android.content.Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var ready = false
    private var speed = 1f
    init { isOpaque = false; alpha = 0f; surfaceTextureListener = this; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    fun speed(value: Float) { if (kotlin.math.abs(value - speed) < .04f) return; speed = value; apply() }
    private var seen: FloatArray? = null
    /** Only when it can be told apart, so a steady light costs nothing. */
    fun colour(c: FloatArray) {
        if (seen?.let { old -> c.indices.all { kotlin.math.abs(c[it] - old[it]) < (if (it % 5 == 4) .3f else .003f) } } == true) return
        seen = c; setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(c) })
    }
    private fun apply() { if (ready) runCatching { player?.let { it.playbackParams = it.playbackParams.setSpeed(speed) } } }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        val surface = Surface(texture)
        try {
            player = MediaPlayer().apply {
                setSurface(surface); setVolume(0f, 0f); isLooping = true
                context.resources.openRawResourceFd(R.raw.sea).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) animate().alpha(1f).setDuration(350).start(); false }
                setOnErrorListener { _, _, _ -> alpha = 0f; true }
                setOnPreparedListener { if (it === player) { ready = true; if (place > 0) it.seekTo(place); it.start(); apply() } }
                prepareAsync()
            }
        } catch (_: Exception) { drop() } finally { surface.release() }
    }
    private fun drop() { if (ready) runCatching { player?.let { place = it.currentPosition } }; ready = false; player?.release(); player = null }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { animate().cancel(); drop(); return true }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    private companion object { var place = 0 }
}
