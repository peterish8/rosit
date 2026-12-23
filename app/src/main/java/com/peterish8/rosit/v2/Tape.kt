package com.peterish8.rosit.v2

import android.media.MediaPlayer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Plays the voice kept with a memory. One at a time, and it stops with its screen. */
@Stable class Tape(private val failed: () -> Unit) {
    var playing by mutableStateOf(false); private set
    private var file: File? = null
    private var player: MediaPlayer? = null
    private var ready = false
    /** Where a finger holds it, from 0 to 1. */
    var at by mutableStateOf<Float?>(null); private set
    /** Where to begin once the file is open. */
    private var from = 0f
    val progress: Float get() = at ?: if (!ready) from else runCatching { player?.let { it.currentPosition / it.duration.coerceAtLeast(1).toFloat() } }.getOrNull() ?: 0f

    fun load(next: File?) { if (next == file) return; stop(); file = next }
    fun toggle() {
        if (playing) { pause(); return }
        val now = player
        if (now != null && ready) { now.start(); playing = true; return }
        if (now == null) begin(0f)
    }
    /** Follows a finger; the sound goes on from there when it lets go. */
    fun hold(u: Float) { at = u.coerceIn(0f, 1f) }
    fun drop() { at = null }
    /** On from here, also when it was not playing yet. */
    fun go(u: Float) {
        at = null; val to = u.coerceIn(0f, .99f); val now = player
        if (now == null) begin(to) else if (!ready) from = to else { seek(now, to); now.start(); playing = true }
    }
    private fun seek(on: MediaPlayer, to: Float) = on.seekTo((on.duration.coerceAtLeast(0) * to).toLong(), MediaPlayer.SEEK_CLOSEST)
    private fun begin(to: Float) {
        val source = file ?: return; from = to
        player = MediaPlayer().apply {
            setOnCompletionListener { playing = false; it.seekTo(0) }
            setOnErrorListener { _, _, _ -> stop(); failed(); true }
            setOnPreparedListener { if (it === player) { ready = true; if (from > 0f) seek(it, from); it.start(); playing = true } }
            try { setDataSource(source.path); prepareAsync() } catch (_: Exception) { stop(); failed() }
        }
    }
    fun pause() { runCatching { player?.pause() }; playing = false }
    fun stop() { player?.release(); player = null; ready = false; playing = false; at = null; from = 0f }
}
