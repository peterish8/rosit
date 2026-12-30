package com.peterish8.rosit.v2

import android.Manifest
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.discard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.exp

internal val WAITING = Color(0xFF9AA4CC)
private val AMBER = Color(0xFFFFC98A)
private const val PHONES = "The phone’s own"
internal const val ROSITS = "Rosit’s own"

/** A soft light passes over words that are being worked on. */
internal fun Modifier.passing(st: Stage, on: Boolean) = if (!on || st.still) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); st.m.beat; val soft = 70 * density; val x = -soft + ((st.m.t / 1.7) % 1.0).toFloat() * (size.width + 2 * soft)
    drawRect(Brush.linearGradient(0f to Color.Transparent, .5f to Color(0xFFFFE9C4), 1f to Color.Transparent, start = Offset(x - soft, 0f), end = Offset(x + soft, soft / 2)), blendMode = BlendMode.SrcAtop)
}

private fun length(seconds: Float) = seconds.toInt().let { "${it / 60}:${"%02d".format(it % 60)}" }

/* ---------- while a voice becomes words ---------- */
/**
 * The same waves the voice has everywhere, lit as far as Rosit has got. Where nobody can say how far that is, a light goes along them.
 * A screen reader is told once what is happening, and can ask how far it is; it is not read every number.
 */
@Composable internal fun WritingDown(st: Stage, now: Flow.Reading, modifier: Modifier = Modifier) {
    val known = now.part >= 0f; val part by animateFloatAsState(if (known) now.part else 0f, tween(ms(500), easing = EASE), label = "read")
    val far = "${length(now.seconds * now.part.coerceAtLeast(0f))} of ${length(now.seconds)}"
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.size(221.dp, 44.dp).semantics { contentDescription = "Your voice"; progressBarRangeInfo = if (known) ProgressBarRangeInfo(now.part, 0f..1f) else ProgressBarRangeInfo.Indeterminate; if (known) stateDescription = far }) {
            val walks = !st.still; if (walks) st.m.beat
            // With a known place the light waits at it. Without one it goes from end to end.
            val at = if (known) part * 28 else if (walks) ((st.m.t / 2.2) % 1.0).toFloat() * 36 - 4 else -9f
            for (i in 0 until 28) {
                val near = exp(-(i - at) * (i - at) / 5f); val h = (BARS[i] * (.8f + .45f * near * if (walks && known) .8f + .2f * wave(st.m.t, 2.4) else 1f)).coerceAtMost(44f) * density
                val lit = if (known) (if (i < at) 1f else .34f + .5f * near) else if (walks) .4f + .6f * near else .7f
                drawRoundRect(if (near > .05f && walks) androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFFFE3B5), near) else Color.White, Offset(i * 8 * density, (size.height - h) / 2), Size(3 * density, h), CornerRadius(2 * density), alpha = lit.coerceIn(0f, 1f))
            }
        }
        T("Writing down your words…", 19f, 27f, Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, track = -.01f, align = TextAlign.Center, most = 1.3f)
        T(if (known) far else "Your voice is safe.", 16f, 23f, Modifier.clearAndSetSemantics { }, weight = 500, color = SOFT, align = TextAlign.Center, tabular = true, most = 1.3f)
    }
}

/** How far a download is. A negative number: on its way, size not known. */
@Composable internal fun Coming(part: Float, what: String, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = .2f), RoundedCornerShape(3.dp))
    .semantics { contentDescription = what; progressBarRangeInfo = if (part < 0f) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(part.coerceIn(0f, 1f), 0f..1f) }) {
    if (part >= 0f) Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(6.dp).background(Color.White, RoundedCornerShape(3.dp)))
}

/* ---------- one sentence, heard both ways ---------- */
/** What one of them made of it: the words, null when it could not, and how long it took. */
internal class Told(val words: String?, val took: Float)
@Stable private class Trial(private val context: Context, private val scope: CoroutineScope, private val say: (String) -> Unit) {
    var talking by mutableStateOf(false); private set
    var writing by mutableStateOf(false); private set
    var level by mutableFloatStateOf(0f); private set
    var seconds by mutableFloatStateOf(0f); private set
    var phones by mutableStateOf<Told?>(null); private set
    var rosits by mutableStateOf<Told?>(null); private set
    private var capture: VoiceCapture? = null; private var job: Job? = null
    private val file = File(context.cacheDir, "hearing-try.wav")
    fun start() {
        if (talking || writing) return
        drop(); level = 0f; seconds = 0f
        val v = VoiceCapture(context, file, { _, _ -> }, { l, s -> level = l; if (s >= 0) seconds = s; if (s >= LONGEST) done() }, { problem -> say(problem); drop() }, words = false)
        try { v.start(); capture = v; talking = true } catch (_: Exception) { file.discard(); say("The microphone is busy. Try again in a moment.") }
    }
    /** One after the other, so neither takes the phone away from the other. */
    fun done() {
        val v = capture ?: return; capture = null; talking = false; writing = true
        v.stop { job = scope.launch {
            try {
                suspend fun by(who: Hearing): Told { val from = SystemClock.elapsedRealtime(); val words = who.words(file); return Told(words, (SystemClock.elapsedRealtime() - from) / 1000f) }
                rosits = by(OwnHearing.on(context)); phones = by(Hearing.phone)
            } finally { writing = false; file.discard() }
        } }
    }
    /** Leaving the page ends it, and nothing of it stays. */
    fun drop() { capture?.abandon(); capture = null; job?.cancel(); job = null; talking = false; writing = false; phones = null; rosits = null; if (file.exists()) file.discard() }
    private companion object { const val LONGEST = 30f }
}

/** Who writes down what is said. Both ways stay on this phone, and the owner can change between them at any time. */
@Composable internal fun HearingPage(f: Flow) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val scope = rememberCoroutineScope()
    val own = remember { OwnHearing.on(context) }
    Sheet(st, "hearing", "Hearing you", back = { a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("hearing")).padding(horizontal = 36.dp)) {
        own.changes; val here = st.s == "hearing"
        var phone by remember { mutableStateOf(Hearing.State.Checking) }; var got by remember { mutableStateOf<Float?>(null) }
        var open by remember(here) { mutableStateOf(own.chosen || own.coming != null) }
        LaunchedEffect(here) { if (here) { phone = Hearing.phone.state(); if (phone == Hearing.State.Missing) open = true } }
        var want by remember(here) { mutableStateOf(own.coming ?: own.tongue) }; var more by remember(here) { mutableStateOf(false) }
        val mine = own.chosen && own.ready
        // Some phones have no pack for finished recordings, and still write words while somebody talks.
        val talks = remember { android.os.Build.VERSION.SDK_INT >= 33 && runCatching { android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false) }
        val without = phone == Hearing.State.Missing && !talks; val works = phone == Hearing.State.Ready || phone == Hearing.State.Missing && talks
        @Composable fun Say(text: String, modifier: Modifier = Modifier, color: Color = NIGHT_META) = T(text, 16f, 24f, modifier, weight = 500, color = color, most = 1.6f)

        T(quiet("Talk the way you talk. *Your words are written down on this phone, and your voice stays here.*"), 22f, 30f, Modifier.padding(top = 10.dp), track = -.015f)
        @Composable fun Way(title: String, line: String, now: String, on: Boolean, enabled: Boolean, tap: () -> Unit) = Tap(null, tap, Modifier.fillMaxWidth().heightIn(min = 84.dp), RoundedCornerShape(20.dp), give = false, chosen = on, align = Alignment.CenterStart, enabled = enabled) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T(title, 22f, 30f, track = -.02f, most = 1.3f, color = if (enabled) Color.White else DIM); Say(line); T(now, 15f, 22f, weight = 500, color = if (on) Color.White else NIGHT_META, most = 1.5f) }
                Box(Modifier.size(28.dp)) { if (on) Glyph(Icon.Check, 26f) } } }
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().background(Color.White.copy(alpha = .09f), RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 6.dp)) {
            Way(PHONES, "Comes with Android, in the phone’s language.", when { got != null -> "On its way"; !mine && works -> "In use"; works -> "On this phone"; phone == Hearing.State.CanDownload -> "Its speech pack is not here yet"; phone == Hearing.State.Downloading -> "On its way"; phone == Hearing.State.Checking -> "Looking"; else -> "Not on this phone" }, !mine && !without, !without) { own.choose(false); open = false }
            Way(ROSITS, "The words appear while you talk. Tamil, Hindi and more.", when { !own.able -> "Not on this phone"; mine -> "In use, ${own.tongue.title}"; own.ready -> "On this phone"; else -> "One small download for a language" }, mine, own.able) { open = true; if (own.ready) own.choose(true) }
        }
        if (!mine && phone == Hearing.State.CanDownload && got == null) Pill("Get the phone’s speech pack", Modifier.padding(top = 14.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .14f)) { scope.launch {
            got = -1f; try { Hearing.phone.download().collect { got = it } } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("The download stopped. Try again.") } finally { got = null }; phone = Hearing.phone.state() } }
        got?.let { Coming(it, "The phone’s speech pack", Modifier.padding(top = 18.dp)); Say(if (it < 0f) "Getting it" else "Getting it, ${(it * 100).toInt()}%", Modifier.padding(top = 10.dp)) }

        if (own.able && (open || own.chosen)) {
            T("The language you talk in", 18f, 26f, Modifier.padding(top = 26.dp).semantics { heading() })
            @Composable fun Row(t: Tongue, wide: Boolean, tap: () -> Unit) = Tap(null, tap, Modifier.fillMaxWidth().heightIn(min = 60.dp), RoundedCornerShape(18.dp), give = false, chosen = if (wide) t == want else null, align = Alignment.CenterStart, enabled = own.coming == null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { T(t.title, 20f, 27f, track = -.01f, most = 1.4f); if (t.own != t.title) Say(t.own) }
                    T(if (own.here(t)) "On this phone" else OwnHearing.mb(own.size(t)), 15f, 22f, weight = 500, color = NIGHT_META, most = 1.4f)
                    Box(Modifier.size(24.dp)) { if (!wide) Glyph(Icon.Down, 22f, NIGHT_META) else if (t == want) Glyph(Icon.Check, 22f) } } }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().background(Color.White.copy(alpha = .09f), RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 4.dp)) { Turn(more, st.still) { wide -> Column {
                if (wide) Tongue.entries.forEach { t -> Row(t, true) { want = t; more = false; if (own.here(t)) { own.speak(t); own.choose(true) } } } else Row(want, false) { more = true } } } }
            val coming = own.coming
            if (coming != null) {
                Coming(own.part, "${coming.title} for Rosit", Modifier.padding(top = 18.dp))
                Say(if (own.part >= .999f) "Unpacking it and trying it out" else "Getting ${coming.title}, ${(own.part * 100).toInt()}%", Modifier.padding(top = 10.dp))
                Say("You can leave this page. It carries on while Rosit is open.", Modifier.padding(top = 2.dp))
                Pill("Stop", Modifier.padding(top = 10.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .14f)) { own.stop() }
            } else if (!own.here(want)) Pill("Get ${want.title}, ${OwnHearing.mb(own.size(want))}", Modifier.padding(top = 14.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .2f)) { own.fetch(want) }
            own.problem?.let { Say(it, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, AMBER) }
            var asked by remember { mutableStateOf<Tongue?>(null) }
            LaunchedEffect(own.coming) { val was = asked; asked = own.coming; if (own.coming == null && was != null && own.here(was) && own.problem == null) { want = was; a.say("Rosit hears ${was.title} by itself now") } }
        }

        if (own.ready && own.coming == null) Difference(f, here)
        Say(if (own.able) "A language comes from GitHub, once. After that Rosit’s own needs no internet. It listens for one language at a time. A few English words in between are fine. For two languages mixed all the way through, the phone’s own or the online way may do better." else "Your voice is kept, also when no words come out of it.", Modifier.padding(top = 22.dp))
        if (own.coming == null) own.mine.forEach { t -> Entry("Remove ${t.title} from this phone", arrow = false) { own.remove(t); if (want == t) more = false } }
        if (own.able) Say("Rosit’s own is made with tinyasr, free and open.", Modifier.padding(top = 10.dp))
        Box(Modifier.height((40 + st.foot).dp))
    } }
}

/** The same few words given to both, side by side, with the time each needed. */
@Composable private fun Difference(f: Flow, here: Boolean) {
    val st = f.st; val context = LocalContext.current; val scope = rememberCoroutineScope(); val trial = remember { Trial(context, scope) { f.a.say(it) } }
    LaunchedEffect(here) { if (!here) trial.drop() }; DisposableEffect(Unit) { onDispose { trial.drop() } }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (here) { if (yes) trial.start() else f.a.say("The microphone is off for Rosit. You can turn it on in the phone’s settings.") } }
    T("Hear the difference", 18f, 26f, Modifier.padding(top = 28.dp).semantics { heading() })
    T("Say a sentence or two. Both write down the same words, then the recording is deleted.", 16f, 24f, Modifier.padding(top = 4.dp), weight = 500, color = NIGHT_META, most = 1.6f)
    val on = trial.talking; val sec by remember { derivedStateOf { trial.seconds.toInt() } }; val loud by animateFloatAsState(if (on) trial.level else 0f, tween(90), label = "loud"); val ink = if (on) NIGHT_INK else if (trial.writing) WAITING else Color.White
    Tap(if (on) "Done talking" else null, { if (on) trial.done() else if (allowed(context, Manifest.permission.RECORD_AUDIO)) trial.start() else mic.launch(Manifest.permission.RECORD_AUDIO) }, Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 52.dp), RoundedCornerShape(28.dp), if (on) Color.White else Color.White.copy(alpha = .2f), enabled = !trial.writing) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { scaleX = 1 + .3f * loud.coerceIn(0f, 1f); scaleY = scaleX }) { Glyph(if (trial.writing) Icon.Pen else Icon.Mic, 20f, ink) }
            T(if (on) "Done 0:${"%02d".format(sec)}" else if (trial.writing) "Writing…" else if (trial.rosits != null) "Try again" else "Talk", 17f, 24f, Modifier.passing(st, trial.writing), color = ink, lines = 1, tabular = true) } }
    if (trial.writing || trial.rosits != null) Column(Modifier.padding(top = 14.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        for ((name, told) in listOf(ROSITS to trial.rosits, PHONES to trial.phones)) Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .09f), RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 14.dp).semantics(mergeDescendants = true) { if (told != null) liveRegion = LiveRegionMode.Polite }) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(name, 16f, 22f, color = NIGHT_META, most = 1.4f); if (told?.words != null) T("${"%.1f".format(told.took)} seconds", 15f, 22f, weight = 500, color = NIGHT_META, tabular = true, most = 1.3f) }
            T(when { told == null -> "Writing…"; told.words == null -> "It could not listen to this one."; told.words.isBlank() -> "It heard no words."; else -> told.words }, 19f, 28f, Modifier.padding(top = 4.dp).passing(st, told == null), weight = 500, color = if (told == null) WAITING else if (told.words.isNullOrBlank()) DIM else Color.White, most = 1.6f)
        }
    }
}
