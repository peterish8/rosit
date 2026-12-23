package com.peterish8.rosit.v2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The movement of the approved design, value for value. Every number on screen has a place, a speed and
 * somewhere to be, so anything can change its mind halfway without a jump.
 */
class Motion {
    internal class Next(val g: Float, val w: Float, val z: Float, val at: Double)
    /** One moving number. Hold on to it where it is read every frame; it stays the same object for its whole life. */
    class Spring internal constructor(x: Float) {
        var x = x; internal set
        internal var v = 0f; internal var g = x; internal var q = x; internal var w = 8f; internal var z = 1f
        internal var next: Next? = null; internal var awake = false
        val goal get() = next?.g ?: g
    }
    private class Later(val at: Double, val run: () -> Unit)

    private val springs = HashMap<String, Spring>()
    /** Only what is travelling is worked out; a still screen costs nothing. */
    private val awake = ArrayList<Spring>()
    private var jobs = listOf<Later>()
    /** Real seconds: the sea, the sky, the reel and anything a person waits for. */
    var t = 0.0; private set
    /** How fast things travel. Their time runs faster, so every curve keeps its exact shape and only takes less long. */
    var pace = 1f
    /** Seconds as the travelling pieces feel them. Whatever is timed together with a spring counts in these. */
    var trip = 0.0; private set
    /** Reduced motion: values arrive at once. */
    var calm = false
    /** Moves only while something travels; read it wherever a spring is read. */
    var tick by mutableLongStateOf(0L); private set
    /** Moves every frame, for the sea and the sky. */
    var beat by mutableLongStateOf(0L); private set
    private var dirty = false

    fun spring(key: String): Spring = springs.getOrPut(key) { Spring(0f) }
    private fun wake(s: Spring) { dirty = true; if (!s.awake) { s.awake = true; awake += s } }

    fun to(key: String, goal: Float, w: Float = 8f, z: Float = 1f, delay: Float = 0f) {
        val s = springs[key] ?: run { springs[key] = Spring(goal); dirty = true; return }
        to(s, goal, w, z, delay)
    }
    fun to(s: Spring, goal: Float, w: Float = 8f, z: Float = 1f, delay: Float = 0f) {
        if (s.goal == goal) return
        if (calm) { set(s, goal); return }
        if (delay > 0f) s.next = Next(goal, w, z, trip + delay) else { s.next = null; s.g = goal; s.w = w; s.z = z }
        wake(s)
    }
    fun jump(key: String, x: Float) = set(spring(key), x)
    fun set(s: Spring, x: Float) { s.x = x; s.q = x; s.g = x; s.v = 0f; s.next = null; dirty = true }
    /** Moves the frame of reference without stopping the spring. */
    fun shift(s: Spring, by: Float) { s.x += by; s.q += by; wake(s) }
    /** Let go of by a finger: straight on to [goal] with the speed [v] it had, so it always goes a little too far before it settles. */
    fun fling(key: String, goal: Float, w: Float, z: Float, v: Float) { to(key, goal, w, z); if (!calm) spring(key).let { it.q = goal; it.v = v; wake(it) } }
    fun kick(key: String, by: Float) { val s = spring(key); s.v += by; wake(s) }
    operator fun get(key: String): Float = springs[key]?.x ?: 0f
    fun knows(key: String) = key in springs
    fun forget(key: String) { springs.remove(key) }
    fun later(sec: Double, run: () -> Unit) { jobs = jobs + Later(trip + if (calm) min(sec, .35) else sec, run) }
    fun cancel() { jobs = emptyList() }

    fun step(dt: Float) {
        val go = dt * pace; val n = max(1, ceil(go / .0045f).toInt()); val h = go / n
        val moved = awake.isNotEmpty()
        var i = 0
        while (i < awake.size) {
            val s = awake[i]
            s.next?.let { if (trip >= it.at) { s.g = it.g; s.w = it.w; s.z = it.z; s.next = null } }
            if (s.x != s.g || s.v != 0f) {
                val w = s.w * 1.35f; val lead = 1 - exp(-s.w * 1.15f * h)
                repeat(n) { s.q += (s.g - s.q) * lead; s.v += (w * w * (s.q - s.x) - 2 * s.z * w * s.v) * h; s.x += s.v * h }
                if (abs(s.x - s.g) < .0008f && abs(s.v) < .004f) { s.x = s.g; s.q = s.g; s.v = 0f }
            }
            if (s.next == null && s.x == s.g && s.v == 0f) { s.awake = false; awake[i] = awake[awake.size - 1]; awake.removeAt(awake.size - 1) } else i++
        }
        t += dt; trip += go
        if (jobs.any { trip >= it.at }) { val due = jobs.filter { trip >= it.at }; jobs = jobs.filter { trip < it.at }; due.forEach { it.run() }; dirty = true }
        if (moved || dirty) { tick++; dirty = false }
        beat++
    }
    val resting get() = !dirty && jobs.isEmpty() && awake.isEmpty()
}

/** Where the light is at one hour of the day. Sun from sunrise to sunset, then the moon, both left to right. */
data class Light(val dusk: Float = 1f, val dawn: Float = 0f, val noon: Float = 0f, val night: Float = 0f, val glow: Float = 0f, val after: Float = 0f,
    val sun: Float = 780f, val sunx: Float = 0f, val moon: Float = 770f, val moonx: Float = 0f)

const val RISE = 6f
const val SET = 18.4f

fun lightAt(hour: Float, y: Float, lift: Float, mid: Boolean = false): Light {
    val h = ((hour % 24) + 24) % 24
    fun e(a: Float, b: Float): Float { val u = ((h - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }
    val night = max(1 - e(4.5f, 6f), e(18.6f, 20f)); val noon = min(e(6.9f, 9.6f), 1 - e(14.8f, 17.5f))
    val day = h > RISE - 1.2f && h < SET + 1.2f; val late = if (h < 12) h + 24 else h
    val p = ((h - RISE) / (SET - RISE)).coerceIn(0f, 1f); val n = ((late - SET) / (24 + RISE - SET)).coerceIn(0f, 1f)
    fun arc(u: Float) = y - lift * sin(PI.toFloat() * u)
    fun x(u: Float) = if (mid) 0f else -140 + 280 * u
    // The sun slips under the water before the moon comes up out of it; the warm light lingers a little after.
    val under = 300 * max(0f, max(RISE - h, h - SET)); val rise = 300 * if (h < 12) e(4.6f, 5.9f) else 1 - e(18.7f, 20.2f)
    return Light(if (h < 12) 0f else 1f, if (h < 12) 1f else 0f, noon, night,
        if (h < 12) e(5f, 6.2f) * (1 - e(7f, 9f)) else e(15.6f, 17.6f) * (1 - e(18.3f, 19.3f)),
        if (h < 12) e(4.4f, 5.3f) * (1 - e(5.6f, 6.6f)) else e(18f, 18.9f) * (1 - e(19.2f, 20.4f)),
        if (day) min(780f, arc(p) + under) else 780f, x(p), if (h > 6 && h < SET) 770f else min(770f, arc(n) - 8 + rise), x(n))
}

/** The slider under the sky: the day takes four fifths of it, the night the rest. */
fun hourToSlide(h: Float) = if (h in RISE..SET) (h - 6) / 12.4f * .8f else .8f + .2f * min(1f, ((if (h < 12) h + 24 else h) - 18.4f) / 10.1f)
fun slideToHour(u: Float) = (if (u < .8f) 6 + 12.4f * (u / .8f) else 18.4f + 10.1f * ((u - .8f) / .2f)) % 24

internal fun wave(t: Double, speed: Double, phase: Double = 0.0) = sin(t * speed + phase).toFloat()
internal fun frac(x: Double) = (x - floor(x)).toFloat()
