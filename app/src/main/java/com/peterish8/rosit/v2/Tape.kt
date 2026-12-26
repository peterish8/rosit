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
    private val marks = linkedMapOf<File, Float>()
    private var changedRate = false
    private var skipOnStart = 0
    var speed by mutableStateOf(1f); private set

    fun skip(seconds: Int) {
        val current = player
        if (current == null || !ready) {
            skipOnStart += seconds
            if (current == null) begin(from)
            return
        }
        seek(current, offset(current, progress, seconds))
    }
    private fun offset(on: MediaPlayer, start: Float, seconds: Int) =
        (start + seconds * 1000f / on.duration.coerceAtLeast(1)).coerceIn(0f, .99f)

    fun changeSpeed() {
        val next = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; else -> 1f }
        val active = player
        if (active != null && ready && playing && !rate(active, next)) return
        if (playing) changedRate = next != 1f
        speed = next
    }
    private fun rate(on: MediaPlayer, value: Float): Boolean = runCatching {
        on.playbackParams = android.media.PlaybackParams().setSpeed(value)
    }.isSuccess
    private fun play(on: MediaPlayer) {
        if ((speed != 1f || changedRate) && !rate(on, speed)) speed = 1f
        changedRate = speed != 1f
        on.start(); playing = true
    }
    /** Where a finger holds it, from 0 to 1. */
    var at by mutableStateOf<Float?>(null); private set
    /** Where to begin once the file is open. */
    private var from = 0f
    val progress: Float get() = at ?: if (!ready) from else runCatching { player?.let { it.currentPosition / it.duration.coerceAtLeast(1).toFloat() } }.getOrNull() ?: 0f

    fun load(next: File?) {
        if (next == file) return
        file?.let { old ->
            if (ready) {
                val pos = progress
                if (pos in 0.01f..0.97f) marks[old] = pos else marks.remove(old)
                if (marks.size > 32) marks.remove(marks.keys.first())
            }
        }
        stop(); file = next
        from = next?.let { marks[it] } ?: 0f
    }
    fun toggle() {
        if (playing) { pause(); return }
        val now = player
        if (now != null && ready) { play(now); return }
        if (now == null) begin(from)
    }
    /** Follows a finger; the sound goes on from there when it lets go. */
    fun hold(u: Float) { at = u.coerceIn(0f, 1f) }
    fun drop() { at = null }
    /** On from here, also when it was not playing yet. */
    fun go(u: Float) {
        at = null; val to = u.coerceIn(0f, .99f); val now = player
        if (now == null) begin(to) else if (!ready) from = to else { seek(now, to); play(now) }
    }
    private fun seek(on: MediaPlayer, to: Float) = on.seekTo((on.duration.coerceAtLeast(0) * to).toLong(), MediaPlayer.SEEK_CLOSEST)
    private fun begin(to: Float) {
        val source = file ?: return; from = to
        MediaPlayer().apply {
            player = this
            setOnCompletionListener { playing = false; it.seekTo(0) }
            setOnErrorListener { _, _, _ -> stop(); failed(); true }
            setOnPreparedListener {
                if (it === player) {
                    ready = true
                    if (skipOnStart != 0) from = offset(it, from, skipOnStart)
                    skipOnStart = 0
                    if (from > 0f) seek(it, from)
                    play(it)
                }
            }
            try { setDataSource(source.path); prepareAsync() } catch (_: Exception) { stop(); failed() }
        }
    }
    fun pause() { if (!ready) { stop(); return }; runCatching { player?.pause() }; playing = false }
    fun stop() { skipOnStart = 0; player?.release(); player = null; ready = false; playing = false; at = null; from = 0f }
}
