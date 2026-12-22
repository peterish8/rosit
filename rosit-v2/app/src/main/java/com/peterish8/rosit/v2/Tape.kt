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
    val progress: Float get() = if (!ready) 0f else runCatching { player?.let { it.currentPosition / it.duration.coerceAtLeast(1).toFloat() } }.getOrNull() ?: 0f

    fun load(next: File?) { if (next == file) return; stop(); file = next }
    fun toggle() {
        if (playing) { pause(); return }
        val now = player
        if (now != null && ready) { now.start(); playing = true; return }
        if (now != null) return
        val source = file ?: return
        player = MediaPlayer().apply {
            setOnCompletionListener { playing = false; it.seekTo(0) }
            setOnErrorListener { _, _, _ -> stop(); failed(); true }
            setOnPreparedListener { if (it === player) { ready = true; it.start(); playing = true } }
            try { setDataSource(source.path); prepareAsync() } catch (_: Exception) { stop(); failed() }
        }
    }
    fun pause() { runCatching { player?.pause() }; playing = false }
    fun stop() { player?.release(); player = null; ready = false; playing = false }
}
