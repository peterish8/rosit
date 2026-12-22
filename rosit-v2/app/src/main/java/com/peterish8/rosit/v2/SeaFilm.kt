package com.peterish8.rosit.v2

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.peterish8.rosit.R

/** The moving sea, on a loop, over the same sea standing still. If the phone can not play it, the still one stays. */
@Composable internal fun SeaFilm(phase: Int, speed: Float) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    val raw = listOf(R.raw.sea_dawn, R.raw.sea_dusk, R.raw.sea_noon, R.raw.sea_night)[phase]
    key(raw) { AndroidView(factory = { SeaView(it, raw) }, modifier = Modifier.fillMaxSize(), update = { it.speed(speed) }) }
}

private class SeaView(context: android.content.Context, private val raw: Int) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var ready = false
    private var speed = 1f
    init { isOpaque = false; alpha = 0f; surfaceTextureListener = this; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    fun speed(value: Float) { if (kotlin.math.abs(value - speed) < .04f) return; speed = value; apply() }
    private fun apply() { if (ready) runCatching { player?.let { it.playbackParams = it.playbackParams.setSpeed(speed) } } }
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        val surface = Surface(texture)
        try {
            player = MediaPlayer().apply {
                setSurface(surface); setVolume(0f, 0f); isLooping = true
                context.resources.openRawResourceFd(raw).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) animate().alpha(1f).setDuration(350).start(); false }
                setOnErrorListener { _, _, _ -> alpha = 0f; true }
                setOnPreparedListener { if (it === player) { ready = true; it.start(); apply() } }
                prepareAsync()
            }
        } catch (_: Exception) { drop() } finally { surface.release() }
    }
    private fun drop() { ready = false; player?.release(); player = null }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { animate().cancel(); drop(); return true }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
