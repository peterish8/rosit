package com.peterish8.rosit.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** What was said, word for word. The other styles are 0 a diary, 1 a text and 2 just the facts. */
const val EXACT = 3
/** Words that match none of the styles, such as a letter written by hand. */
const val MINE = -1
private val NAMES = listOf("Diary", "Text", "Facts", "My words")
internal data class SavedRewrite(val memoryId: String, val text: String, val original: String)

/** The same spoken words, told another way. It only shows; the page decides when anything is kept. */
@Stable class Retell(private val m: Motion) {
    private var key: Any? = null
    /** Every version seen here, with whatever was changed by hand, so going back and forth loses nothing. */
    private val told = HashMap<Int, String>()
    private val askedOnline = HashSet<Int>()
    private data class SavedVersions(val key: SavedRewrite, val versions: Map<Int, String>, val asked: Set<Int>)
    private val saved = LinkedHashMap<String, SavedVersions>(8, .75f, true)
    private var showing = MINE
    private var initial = MINE
    private var job: Job? = null
    var style by mutableIntStateOf(MINE); private set
    var busy by mutableStateOf(false); private set
    /** From the tap until the last new word is there. */
    var moving by mutableStateOf(false); private set
    var before by mutableStateOf(""); private set
    /** When the new words started to take over; below 0 while they are still being written. */
    var turned by mutableStateOf(-1.0); private set
    var written by mutableStateOf(true); private set
    /** A kept memory: the row beside the voice is open, and what it would look like. */
    var open by mutableStateOf(false)
    var preview by mutableStateOf<String?>(null)
    val mine get() = key != null && (MINE in told || showing == MINE)

    fun begin(key: Any, said: String, now: String, known: Int = MINE, preserveOriginal: Boolean = false) {
        if (this.key == key) return
        clear(keepSaved = true); this.key = key
        if (key is SavedRewrite) {
            val previous = saved[key.memoryId]
            if (previous?.key == key) { told.putAll(previous.versions); askedOnline.addAll(previous.asked) }
            else saved.remove(key.memoryId)
        }
        showing = if (known != MINE) known else if (preserveOriginal) { if (now == said) EXACT else MINE } else if (now.trim() == said.trim()) EXACT else if (now.startsWith("Dear Diary", true)) 0 else MINE
        style = showing
        initial = showing
        if (preserveOriginal) told[EXACT] = said
    }
    fun clear(keepSaved: Boolean = false) {
        job?.cancel()
        val current = key
        if (!keepSaved) saved.clear()
        else if (current is SavedRewrite) {
            saved[current.memoryId] = SavedVersions(current, told.toMap(), askedOnline.toSet())
            if (saved.size > 8) saved.remove(saved.keys.first())
        }
        key = null; told.clear(); askedOnline.clear(); showing = MINE; style = MINE
        busy = false; moving = false; before = ""; turned = -1.0; open = false; preview = null
    }

    internal fun tell(to: Int, said: String, now: String, scope: CoroutineScope, online: LetterWriter?, failed: (String) -> Unit = {}, apply: (String) -> Unit) {
        if (said.isBlank() || busy && to == style) return
        // Only tidied words can be written properly once there is somebody to ask. Anything else is left as it is.
        val seen = if (to == style) now else told[to]
        val redo = online != null && to in 0..2 && to !in askedOnline && seen?.trim() == plainLetter(said, to).body.trim()
        if (to == style && !redo) return
        job?.cancel(); if (showing != EXACT || EXACT !in told) told[showing] = now; before = now; style = to; turned = -1.0; moving = true
        val known = if (to == EXACT) told[EXACT] ?: said.trim() else if (redo) null else told[to]
        if (known != null) { busy = false; land(to, known, to != EXACT, apply); return }
        busy = true
        job = scope.launch {
            val from = m.trip
            val text = try { LetterWriters.restyle(said, to, online).body.trim() }
                catch (e: CloudProblem) { busy = false; moving = false; style = showing; failed(e.reason); return@launch }
            // Long enough to be seen happening, even when the phone is quick.
            if (!m.calm) delay(((900 - (m.trip - from) * 1000) / m.pace).toLong().coerceIn(0, 900))
            if (online != null && to in 0..2) askedOnline += to
            busy = false; land(to, text, true, apply)
            if (online == null && to != EXACT && text == plainLetter(said, to).body.trim()) failed("off")
        }
    }
    private fun land(to: Int, text: String, pen: Boolean, apply: (String) -> Unit) {
        told[to] = text; showing = to; written = pen; turn(); apply(text)
    }
    private fun turn() { val at = m.trip; turned = at; moving = true; if (m.calm) moving = false else m.later(if (written) LONGEST else QUICK) { if (turned == at) moving = false } }
    /** Puts the row away. A version that was not kept goes with it. */
    fun close() {
        open = false; val shown = preview; if (shown == null) { if (busy) { job?.cancel(); busy = false; moving = false; style = showing }; return }
        job?.cancel(); busy = false; before = shown; preview = null; written = false
        showing = initial; style = initial; turn()
    }

    companion object { const val QUICK = .4; const val LONGEST = 2.2 }
}

/** The words change places: a soft lit edge runs along each line, the old ones go ahead of it and the new ones stay behind. */
internal fun DrawScope.retelling(r: Retell, m: Motion, old: TextLayoutResult, new: TextLayoutResult, lines: Int) {
    val wide = 350f; val soft = 90f
    if (r.turned < 0) {
        // Still being written: the old words wait, dimmed, and a light passes over them.
        drawText(old, alpha = .42f)
        val x = -200 + ((m.t / 1.5) % 1.0).toFloat() * (wide + 400)
        drawText(old, Brush.linearGradient(0f to Color.Transparent, .5f to Color(0xFFFFE9C4), 1f to Color.Transparent, start = Offset(x - 90, 0f), end = Offset(x + 90, 70f)))
        return
    }
    val t = (m.trip - r.turned).toFloat()
    if (!r.written) { val u = (t / Retell.QUICK.toFloat()).coerceIn(0f, 1f); drawText(old, alpha = 1 - u); drawText(new, alpha = u); return }
    val n = min(lines, max(old.lineCount, new.lineCount)).coerceAtLeast(1); val step = min(.1f, 1.3f / n)
    for (i in 0 until n) {
        val u = ((t - i * step) / .8f).coerceIn(0f, 1f); val edge = (u * u * (3 - 2 * u)) * (wide + 2 * soft)
        fun line(of: TextLayoutResult, brush: Brush) { if (i < of.lineCount) clipRect(-24f, of.getLineTop(i), wide + 16, of.getLineBottom(i)) { drawText(of, brush) } }
        if (u < 1f) line(old, Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.White, startX = edge - soft, endX = edge))
        if (u > 0f) line(new, Brush.horizontalGradient(0f to Color.White, .5f to Color(0xFFFFDFA6), 1f to Color.Transparent, startX = edge - 2 * soft, endX = edge - soft * .6f))
    }
}

/** The same change on a page whose words are in a box to type in. */
@Composable fun RetellOver(st: Stage, now: String, wide: Int, size: Float, line: Float) {
    val r = st.tale; if (!r.moving) return
    val k = min(LocalText.current, 1.6f); val measurer = rememberTextMeasurer(4); val unit = remember { Density(1f, 1f) }
    @Composable fun measured(text: String) = remember(text, k) { measurer.measure(text, style(size * k, line * k, 500), constraints = Constraints(maxWidth = wide), density = unit) }
    val old = measured(r.before); val new = measured(now)
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) { st.m.beat; clipRect { scale(density, density, Offset.Zero) { retelling(r, st.m, old, new, (this@Canvas.size.height / density / (line * k)).toInt()) } } }
}

/** The ways to tell it, in one row. */
@Composable fun Styles(
    r: Retell,
    modifier: Modifier = Modifier,
    typed: Boolean = false,
    pick: (Int) -> Unit,
) = Row(modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    NAMES.forEachIndexed { i, name -> Chip(if (typed && i == EXACT) "Original" else name, r.style == i, ink = NIGHT_INK, side = if (typed) 10.dp else 12.dp) { pick(i) } }
    if (r.mine) Chip(if (typed) "Saved" else "As it was", r.style == MINE, ink = NIGHT_INK, side = 12.dp) { pick(MINE) }
}

/** Beside the voice: three dots. The voice slides away to the left and the ways to tell it come in from the right. */
@Composable fun TellBar(st: Stage, tape: Tape, begin: () -> Unit, pick: (Int) -> Unit) {
    val m = st.m; val r = st.tale
    val memory = st.open ?: return
    if (st.s != "letter" || st.view || memory.guest != null) return
    val on = !st.menu && st.showing == null
    fun Modifier.beside(x: Float) = graphicsLayer {
        m.tick
        translationX = x * density
        translationY = (754f + st.dy + 170 * m["vw"]) * density
    }
    if (r.open || m.seen { m["tl"] > .01f }) androidx.compose.runtime.CompositionLocalProvider(LocalLive provides (on && r.open)) {
        if (memory.writtenLetter.isBlank()) {
            Tap("Add words", { r.close(); st.a.go("edit/${memory.id}") }, Modifier.beside(24f).size(180.dp, 48.dp), fill = Color.White.copy(.16f)) {
                T("Add words", 17f, 24f)
            }
        } else Box(Modifier.beside(24f).width(296.dp)) { Styles(r, Modifier.graphicsLayer { m.tick; val u = m["tl"]; translationX = (1 - u) * 110 * density; alpha = ((u - .25f) / .75f).coerceIn(0f, 1f) },
            typed = st.open?.record?.sourceText != null, pick = pick) }
    }
    Tap(if (r.open) "Close, and leave it as it was" else "Tell it another way", { if (r.open) r.close() else { tape.pause(); begin(); r.open = true } }, Modifier.beside(326f).size(48.dp), enabled = on) {
        Glyph(Icon.More, 24f, modifier = Modifier.graphicsLayer { m.tick; val u = m["tl"].coerceIn(0f, 1f); alpha = 1 - u; rotationZ = 90 * u })
        Glyph(Icon.Close, 24f, modifier = Modifier.graphicsLayer { m.tick; val u = m["tl"].coerceIn(0f, 1f); alpha = u; rotationZ = -90 * (1 - u) })
    }
}
