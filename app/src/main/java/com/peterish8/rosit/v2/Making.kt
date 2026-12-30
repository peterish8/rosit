package com.peterish8.rosit.v2

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.features.sharing.SharedAccount
import java.io.File
import java.time.LocalTime
import kotlin.math.exp
import kotlin.math.abs
import kotlin.math.max
import com.peterish8.rosit.data.discard
import kotlin.math.min

private const val STILL_ADDING = "Adding…"

private fun shown(vararg names: String): (Stage) -> Boolean { val set = names.toSet(); return { it.s in set } }

/* ---------- picking ---------- */
@Composable fun PickPage(f: Flow) {
    val st = f.st; val on = { s: Stage -> s.s == "pick" }
    Kid(st, "p-close", 0, on = shown("pick", "how", "talk", "write")) { Round(Icon.Close, "Close", 326f) { f.close() } }
    Kid(st, "p-grid", 1, Modifier.at(0f, 128f).box(390f, st.h + st.foot - 128), on = on) {
        val glass = Color.White.copy(alpha = .16f); val ask = !f.sees && !f.canSee()
        Box(Modifier.fillMaxSize().verticalScroll(st.scroll("pick"))) {
            Box(Modifier.width(390.dp).height((18f + 146 * ((st.roll.size + 2 + 2 + (if (ask) 1 else 0)) / 3) + if (f.c.state.videos.isEmpty()) 130 else 190).dp)) {
                Tap("Take an instant", { f.camera() }, Modifier.at(24f, 18f).box(110f, 138f), RoundedCornerShape(22.dp), glass) { Glyph(Icon.Camera, 32f) }
                Tap("From your phone", { f.openGallery() }, Modifier.at(140f, 18f).box(110f, 138f), RoundedCornerShape(22.dp), glass) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { Glyph(Icon.Photo, 32f); T("Gallery", 15f, 19f, align = TextAlign.Center, most = 1.15f) } }
                st.roll.forEachIndexed { i, shot ->
                    val (x, y) = st.gridAt(i + 2); val n = st.chosen.indexOf(shot.key)
                    Tap("Photo ${i + 1}" + if (n >= 0) ", picked" else "", { f.choose(shot.key) }, Modifier.at(x, y - 128).box(110f, 138f), RoundedCornerShape(22.dp), give = false) {
                        if (n >= 0) Box(Modifier.align(Alignment.TopEnd).offset((-10).dp, 10.dp).size(28.dp).background(Color.White, CircleShape), Alignment.Center) { T("${n + 1}", 15f, 20f, color = WHITE_INK, tabular = true, most = 1.1f) }
                    }
                }
                if (ask) {
                    val (x, y) = st.gridAt(st.roll.size + 2)
                    Tap("Show my recent photos here", { f.askPhotos() }, Modifier.at(x, y - 128).box(110f, 138f),
                        RoundedCornerShape(22.dp), Color(7, 10, 30, 148)) {
                        T("Show recent photos", 15f, 19f, Modifier.padding(horizontal = 12.dp), align = TextAlign.Center, most = 1.15f)
                    }
                }
            }
        }
    }
    Kid(st, "p-title", 0, Modifier.at(24f, 52f), on = on) {
        T(if (f.c.state.draft.journal == null) "Choose a moment" else "A thought",
            35f, 44f, track = -.025f, lines = 1, most = 1f)
    }
    val dated = held(st.s == "pick", f.c.state.takeIf { it.dated }?.draft?.eventDate)
    Kid(st, "p-day", 1, Modifier.at(24f, 98f), on = { on(it) && it.c.state.dated }) { if (dated != null) T("For ${java.time.Instant.ofEpochMilli(dated).atZone(java.time.ZoneId.systemDefault()).format(day("EEEE d MMMM"))}", 18f, 26f, color = SOFT, lines = 1, most = 1.15f) }
    Kid(st, "p-clips", 2, Modifier.at(0f, 696f + st.dy).width(390.dp), on = { on(it) && !it.c.state.call && (it.c.state.videos.isNotEmpty() || it.c.state.adding > 0 && it.chosen.isEmpty()) }) { Box(Modifier.align(Alignment.Center)) { Clips(f) } }

}

/** The number stays as it was while the button that says it leaves. */
@Composable private fun clipCount(c: Create) = held(c.videos.isNotEmpty() || c.adding > 0, c.videos.size)
/** The clips of the memory being made: how many there are, and the way into them. */
@Composable private fun Clips(f: Flow) {
    val n = clipCount(f.c.state)
    Tap(null, { f.watch(null) }, Modifier.heightIn(min = 48.dp), RoundedCornerShape(28.dp), Color(4, 9, 34, 158), enabled = n > 0) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Glyph(Icon.Play, 16f)
            T(if (n == 0) STILL_ADDING else if (n == 1) "Watch 1 video" else "Watch $n videos", 17f, 24f, lines = 1, most = 1.2f)
        }
    }
}

/* ---------- the camera ---------- */
@Composable fun CamPage(f: Flow) {
    val st = f.st; val on = { s: Stage -> s.s == "cam" }; val cam = remember { Lens() }
    f.shoot = { val stand = Lens.stand; if (stand != null) f.shot(stand()) else cam.take() }; f.lensReady = cam.ready
    if (st.s == "cam") Box(Modifier.at(8f, 96f).box(374f, 468f + st.dy).clip(RoundedCornerShape(38.dp)).background(Color(0xFF05060C)), Alignment.Center) {
        if (!LocalInspectionMode.current) Lens(cam, f)
        if (cam.error.isNotEmpty()) T(cam.error, 18f, 26f, Modifier.padding(28.dp).semantics { liveRegion = LiveRegionMode.Polite }, align = TextAlign.Center)
    }
    Kid(st, "c-title", 0, Modifier.at(24f, 50f), on = on) { T("Camera", 24f, 48f, track = -.02f, most = 1.1f) }
    Kid(st, "c-close", 0, on = on) { Round(Icon.Close, if (f.quick) "Save and close" else "Close", 326f) { if (f.quick) f.close() else f.back() } }
    Kid(st, "c-flip", 1, on = on) { Round(Icon.Flip, "Switch camera", 294f, 670f + st.dy) { cam.front = !cam.front } }
    val taken = max(st.chosen.size, f.c.state.photos.size)
    Kid(st, "c-done", 1, Modifier.at(0f, 764f + st.dy).width(390.dp), on = { on(it) && max(it.chosen.size, it.c.state.photos.size) > 0 }) { Pill(if (taken > 1) "Done, $taken photos" else "Done, 1 photo", Modifier.align(Alignment.Center), Color.White.copy(alpha = .16f), enabled = !cam.busy) { f.shotsDone() } }
}
class Lens {
    var front by mutableStateOf(false); var error by mutableStateOf(""); var ready by mutableStateOf(false); var busy by mutableStateOf(false)
    internal val capture = ImageCapture.Builder().build(); internal var fire: () -> Unit = {}
    fun take() = fire()
    /** Stands in for the camera where there is none, in tests. */
    companion object { internal var stand: (() -> File)? = null }
}
@Composable private fun Lens(cam: Lens, f: Flow) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; val executor = remember { ContextCompat.getMainExecutor(context) }
    val view = remember(context) { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    // Rebind the same preview on a lens flip. A texture keeps the rounded corners during motion.
    val preview = remember(view) { Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider } }
    DisposableEffect(cam.front, owner, preview) {
        var alive = true; val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (alive) runCatching { future.get().bindToLifecycle(owner, if (cam.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, preview, cam.capture); cam.ready = true; cam.error = "" }
                .onFailure { cam.error = "Camera unavailable. Try switching cameras." }
        }, executor)
        cam.fire = fun() {
            if (!cam.ready || cam.busy) return
            if (max(f.c.state.photos.size + f.c.state.adding, f.st.chosen.size) >= MOST_PHOTOS) { f.a.say("One memory holds $MOST_PHOTOS photos"); return }
            cam.busy = true; val file = File(context.cacheDir, "shot-${System.nanoTime()}.jpg")
            cam.capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) { cam.busy = false; if (alive) f.shot(file) else file.discard() }
                override fun onError(e: ImageCaptureException) { file.discard(); cam.busy = false; cam.error = ""; f.a.say("That photo did not take. Try once more.") }
            })
        }
        onDispose { alive = false; cam.ready = false; cam.busy = false; cam.fire = {}; if (future.isDone) runCatching { future.get().unbind(preview, cam.capture) } }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

/* ---------- talking, and what becomes of it ---------- */
private class Word(val text: String, val made: TextLayoutResult) { var x = Float.NaN; var y = 0f; var tx = 0f; var ty = 0f; var row = 0; var lit = 1f }
@Composable fun TalkPage(f: Flow) {
    val st = f.st; val m = st.m; val c = f.c; val on = { s: Stage -> s.s == "talk" || s.s == "call" }
    Kid(st, "t-shade", 0, Modifier.at(0f, 260f).box(390f, 270f), on = { it.s == "talk" || it.s == "how" }) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(40, 14, 40, 0), .4f to Color(40, 14, 40, 107), 1f to Color(40, 14, 40, 0)))) }
    Kid(st, "t-night", 0, Modifier.at(0f, 280f).box(390f, 300f), on = { it.s == "call" }) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(5, 10, 34, 0), .4f to Color(5, 10, 34, 128), 1f to Color(5, 10, 34, 0)))) }
    // On a call the face, the name and the time stand above the words.
    val top = if (c.state.call) 350f else 310f
    Kid(st, "t-who", 1, Modifier.at(24f, 266f).width(342.dp), on = { it.s == "call" }) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        T(st.prefs.callerName, 24f, 32f, track = -.02f, lines = 1, most = 1.1f)
        val sec by remember { derivedStateOf { c.seconds.toInt() } }; val time = "${sec / 60}:${"%02d".format(sec % 60)}"
        T(if (st.hold) "Muted at $time" else time, 17f, 24f, weight = 500, color = SOFT, lines = 1, most = 1.1f, tabular = true)
    } }
    Kid(st, "t-names", 3, Modifier.at(0f, 744f + st.dy).width(390.dp), on = { it.s == "call" }) { Box(Modifier.fillMaxWidth().clearAndSetSemantics { }) { for ((x, text) in listOf(53f to if (st.hold) "Unmute" else "Mute", 217f to "Hang up")) T(text, 16f, 22f, Modifier.at(x, 0f).width(120.dp), weight = 500, lines = 1, most = 1.2f, align = TextAlign.Center) } }
    val measurer = rememberTextMeasurer(256); val unit = remember { Density(1f, 1f) }; val k = min(LocalText.current, 1.3f)
    val list = remember { ArrayList<Word>() }; val line = 30f * k; val clean = remember { intArrayOf(0, 0) }
    val text = if (on(st) || st.s == "write") (c.state.said + " " + c.state.forming).trim().let { live -> f.reading?.said?.takeIf { it.length > live.length } ?: live } else ""
    remember(text, k, top) {
        val parts = if (text.isEmpty()) emptyList() else text.split(Regex("\\s+")); val gap = 4.1f * k
        for (i in parts.indices) if (list.getOrNull(i)?.text != parts[i]) { val w = Word(parts[i], measurer.measure(parts[i], style(22f * k, line, track = -.015f), maxLines = 1, softWrap = false, density = unit)); if (i < list.size) { w.x = list[i].x; w.y = list[i].y; list[i] = w } else list += w }
        while (list.size > parts.size) { m.forget("word${list.size - 1}"); list.removeAt(list.size - 1) }
        var from = 0; var row = 0
        while (from < list.size) {
            var to = from; var wide = 0f
            while (to < list.size) { val w = list[to].made.size.width; if (to > from && wide + gap + w > 334) break; wide += (if (to > from) gap else 0f) + w; to++ }
            var x = 195 - wide / 2; for (i in from until to) { list[i].tx = x; list[i].row = row; x += list[i].made.size.width + gap }
            from = to; row++
        }
        val rows = row; for (w in list) w.ty = top + line * (w.row - max(0, rows - 5)); clean[0] = max(0, rows - 5); clean[1] = rows; rows
    }
    LaunchedEffect(list.size, text) { list.indices.filter { !m.knows("word$it") }.forEachIndexed { n, i -> m.jump("word$i", 0f); m.to("word$i", 1f, 9f, 1f, min(.9f, .05f * n)) } }
    val tags = remember(st.s == "write", c.state.said, c.state.bucketName, k) { if (st.s != "write") emptyList() else noticed(c.state).map { measurer.measure(it.first, style(it.second * k, it.second * 1.3f * k, track = -.02f), maxLines = 1, softWrap = false, density = unit) } }
    val before = remember { doubleArrayOf(0.0) }; val soft = remember { floatArrayOf(0f) }
    if (list.isNotEmpty() || tags.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
        m.beat; val t = m.trip; val dt = (t - before[0]).toFloat().coerceIn(0f, .1f); before[0] = t; val near = if (st.still) 1f else 1 - exp(-dt * 11); val dim = if (st.still) 1f else 1 - exp(-dt * 4)
        val quiet = 1 - .24f * m["hz"].coerceIn(0f, 1f); val fell = f.fell; val low = clean[0]
        // Words that are gone over once more wait in a softer light, with a brighter one passing along them.
        val over = f.reading != null && st.s == "write"; val light = if (over && !st.still) -60 + ((m.t / 1.9) % 1.0).toFloat() * 510 else Float.NaN
        soft[0] += ((if (over) 1f else 0f) - soft[0]) * near; val glow = soft[0]
        scale(density, density, Offset.Zero) {
            for ((i, w) in list.withIndex()) {
                if (w.x.isNaN()) { w.x = w.tx; w.y = w.ty } else { w.x += (w.tx - w.x) * near; w.y += (w.ty - w.y) * near }
                // The last two lines are what is being said now. The older ones step back, and all of it is there again at the end.
                val old = clean[1] - 1 - w.row; w.lit += ((if (!on(st) || old < 2) 1f else if (old == 2) .42f else .24f) - w.lit) * dim
                if (w.row < low - 1) continue
                val inn = m["word$i"]; var a = inn * w.lit * quiet * ((w.y - top + line * .6f) / (line * .6f)).coerceIn(0f, 1f); var y = w.y + (1 - inn) * 10; var s = 1f
                if (fell >= 0) { val u = ((t - fell - .1 - ((i * 53) % 640) / 900.0) / 1.05).toFloat().coerceIn(0f, 1f); val e = u * u * u; a *= 1 - max(0f, (u - .7f) / .3f); y += e * (250 - (i % 9) * 6); s = 1 - .55f * e; if (st.still) a = 0f }
                if (glow > .01f) { val off = (w.x + w.made.size.width / 2f - light) / 62; a *= 1 - glow * if (light.isNaN()) .3f else .42f * (1 - exp(-off * off)) }
                if (a > .01f) translate(w.x, y) { scale(s, s, Offset(w.made.size.width / 2f, line / 2)) { drawText(w.made, alpha = a.coerceIn(0f, 1f)) } }
            }
            if (f.tags >= 0 && st.s == "write") for ((i, made) in tags.withIndex()) {
                val u = ((t - f.tags - i * .24) / 2.1).toFloat(); if (u !in 0f..1f) continue
                val a = if (u < .35f) 1 - (1 - u / .35f).let { it * it * it } else if (u > .86f) (1 - u) / .14f else 1f
                translate(min(TAG[i * 2], 374f - made.size.width), TAG[i * 2 + 1] + (1 - a.coerceIn(0f, 1f)).let { if (u < .35f) it * 70 else 0f } - u * 14) { drawText(made, alpha = a.coerceIn(0f, 1f)) }
            }
        }
    }
    Kid(st, "t-first", 2, Modifier.at(28f, top).width(334.dp), on = { on(it) && (it.c.state.said + it.c.state.forming).isBlank() && (it.c.state.recording || it.c.state.finishing) }) { T(if (st.hold) "Take your time." else "Go on, I’m listening.", 22f, 30f, Modifier.fillMaxWidth(), color = DIM, track = -.015f, align = TextAlign.Center) }
    Kid(st, "t-photo-only", 3, Modifier.at(24f, 390f).width(342.dp), on = { it.s == "how" && (it.chosen.isNotEmpty() || it.c.state.videos.isNotEmpty()) }) {
        val clips = c.state.videos.size
        Pill(when { clips == 0 -> if (st.chosen.size == 1) "Keep just the photo" else "Keep just the photos"; st.chosen.isNotEmpty() -> "Keep just these"; clips == 1 -> "Keep just the video"; else -> "Keep just the videos" },
            Modifier.align(Alignment.Center), enabled = !c.state.saving && c.state.adding == 0) { f.keep() }
    }
    Kid(st, "t-clips", 3, Modifier.at(24f, 450f).width(342.dp), on = { it.s == "how" && (it.c.state.videos.isNotEmpty() || it.c.state.adding > 0) }) { Box(Modifier.align(Alignment.Center)) { Clips(f) } }
    // Rosit's own ears know one language at a time. With more than one here, it is a tap away, right before talking.
    val ears = OwnHearing.on(st.a.getApplication()); val tongues = ears.mine
    Kid(st, "t-tongue", 3, Modifier.at(24f, if (c.state.videos.isNotEmpty() || c.state.adding > 0) 510f else 450f).width(342.dp), on = { it.s == "how" && tongues.size > 1 && ears.chosen && ears.ready }) {
        val next = tongues.getOrNull((tongues.indexOf(ears.tongue) + 1) % tongues.size.coerceAtLeast(1)) ?: ears.tongue
        Tap("You talk in ${ears.tongue.title}. Change to ${next.title}", { st.feel(Touch.Tick); ears.speak(next) }, Modifier.align(Alignment.Center).heightIn(min = 48.dp), RoundedCornerShape(28.dp), Color(4, 9, 34, 158)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Glyph(Icon.Mic, 17f); T("In ${ears.tongue.title}", 17f, 24f, lines = 1, most = 1.2f); Glyph(Icon.Next, 16f, SOFT) } }
    }
    Kid(st, "t-how", 2, Modifier.at(28f, 318f).width(334.dp), on = { it.s == "how" }) { T("Talk or write?", 27f, 36f, Modifier.fillMaxWidth(), track = -.02f, align = TextAlign.Center, most = 1.2f) }
    Kid(st, "t-type", 3, on = on) { Round(Icon.Pen, "Write it instead", 16f) { f.type() } }
    Kid(st, "t-stop", 1, Modifier.at(28f, if (c.state.call) 500f + .6f * st.dy else 560f).width(334.dp), on = { on(it) && !it.c.state.recording && !it.c.state.finishing && it.c.state.problem != null }) { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { T(c.state.problem.orEmpty(), 17f, 25f, align = TextAlign.Center); Pill("Try again") { f.record() } } }
    Kid(st, "w-slow", 2, Modifier.at(28f, 330f).width(334.dp), on = { it.s == "write" && it.c.state.slow }) { Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        T("Still writing. Your letter will be in Drafts.", 22f, 31f, track = -.015f, align = TextAlign.Center); Pill("Finish in background") { f.close() } } }
    val reading = held(f.reading != null, f.reading)
    Kid(st, "w-read", 1, Modifier.at(28f, top + 5 * line + 14f).width(334.dp), on = { it.s == "write" && f.reading != null && f.lasting }) { if (reading != null) WritingDown(st, reading, Modifier.fillMaxWidth()) }
    // The pack is opened while the question is on the screen, so the first words do not wait for it.
    LaunchedEffect(st.s) { if (st.s == "how" || st.s == "ring") OwnHearing.on(st.a.getApplication()).warm() }
    Kid(st, "w-how", 3, Modifier.at(24f, 250f + min(0f, st.dy)).width(342.dp), on = { it.s == "write" && f.asking }) { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        T("How should I write it?", 27f, 36f, Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, track = -.02f, lines = 2, most = 1.15f)
        (STYLES + ("My exact words" to c.state.said)).forEachIndexed { i, (name, sample) -> Tap("$name. $sample", { f.answer(i) }, Modifier.fillMaxWidth().heightIn(min = 76.dp), RoundedCornerShape(26.dp), Color.White.copy(alpha = .13f), align = Alignment.CenterStart) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { T(name, 20f, 27f, lines = 1, most = 1.2f); T(sample, 15f, 21f, color = SOFT, lines = 2, most = 1.25f) } } }
    } }
    Kid(st, "w-wait", 2, Modifier.at(28f, 330f).width(334.dp), on = { it.s == "write" && !it.c.state.slow && f.late }) { T("Writing your letter…", 22f, 31f, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, color = SOFT, align = TextAlign.Center) }
}
private val STYLES = listOf("A diary" to "Dear Diary, the long way home was worth it.", "A text" to "took the long way home, nobody complained", "Just facts" to "Went home by the long route. It rained.")
private val TAG = floatArrayOf(36f, 190f, 196f, 262f, 64f, 344f, 132f, 424f)
/** Up to four things Rosit really has, each in the place of the design: never something it only imagined. */
internal fun noticed(s: Create): List<Pair<String, Float>> {
    val names = Regex("""(?<=[\p{Ll},] )\p{Lu}[\p{Ll}]{2,14}""").findAll(s.said).map { it.value }.distinct().firstOrNull()
    val long = s.said.split(Regex("[^\\p{L}\\p{M}’']+")).filter { it.length in 5..14 }.maxByOrNull { it.length }
    val at = java.time.Instant.ofEpochMilli(s.draft.eventDate).atZone(java.time.ZoneId.systemDefault())
    return listOf((plainTitle(s.said).let { if (it.length > 22) it.take(22).substringBeforeLast(' ') else it }.ifBlank { when { s.photos.size == 1 -> "One photo"; s.photos.size > 1 -> "${s.photos.size} photos"; s.videos.size == 1 -> "One video"; s.videos.size > 1 -> "${s.videos.size} videos"; else -> "Your voice" } }) to 28f,
        (names ?: long ?: "Your voice").replaceFirstChar(Char::uppercase) to 34f, clock(at.hour * 60 + at.minute) to 26f, (s.bucketName?.let { "Into ${it.take(16)}" } ?: "Dear Diary") to 30f)
}

/* ---------- reading it back ---------- */
@Composable fun ReadPage(f: Flow) {
    val st = f.st; val c = f.c; val on = { s: Stage -> s.s == "read" }; val s = held(st.s == "read" || st.s == "file", c.state); val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keys = WindowInsets.ime.getBottom(LocalDensity.current) / st.density; val low = if (keys > 0) max(110f, st.h + st.foot - keys - 356 - 10) else 210f + min(0f, st.dy).coerceAtLeast(-60f)
    Kid(st, "r-close", 0, on = on) { Round(Icon.Close, "Leave it in Drafts", 326f) { f.close() } }
    Kid(st, "r-history", 0, Modifier.at(24f, 50f), on = on) {
        if (c.canUndo || c.canRedo) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun active(available: Boolean) = available && !s.saving && !st.tale.busy && !st.tale.moving
            @Composable fun action(name: String, available: Boolean, run: () -> Unit) {
                Tap(null, run, Modifier.height(48.dp), RoundedCornerShape(24.dp),
                    Color.White.copy(alpha = .12f), enabled = active(available)) {
                    T(name, 16f, 22f, Modifier.padding(horizontal = 14.dp), color = if (active(available)) Color.White else NIGHT_META, most = 1.2f)
                }
            }
            action("Undo", c.canUndo, c::undoWords)
            action("Redo", c.canRedo, c::redoWords)
        }
    }
    Kid(st, "r-photos", 2, on = on) {
        if (s.photos.isEmpty() && st.chosen.isEmpty()) Tap(null, { if (f.quick) f.camera() else { f.recent(); f.a.go("pick") } }, Modifier.at(40f, 128f).box(124f, 154f), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Glyph(Icon.Photo, 28f); T("Add a photo", 15f, 20f, Modifier.padding(top = 8.dp), most = 1.2f) } }
        else Tap(max(s.photos.size, st.chosen.size).let { if (it == 1) "1 photo. Change it" else "$it photos. Change them" }, { if (f.quick) f.camera() else { f.recent(); f.a.go("pick") } }, Modifier.at(36f, 122f).box(318f, 168f), RoundedCornerShape(24.dp), give = false) {
            if (st.chosen.size > 4) Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Color(7, 10, 30, 190), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) { T("+${st.chosen.size - 4}", 15f, 22f, most = 1.2f) } }
    }
    if (!f.quick) {
        Kid(st, "r-add-video", 1, Modifier.at(204f, 50f), on = { on(it) && !it.c.state.call }) {
            Tap(null, { f.openVideos(null) }, Modifier.height(48.dp), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f), enabled = !s.saving) { T("Add video", 16f, 22f, Modifier.padding(horizontal = 14.dp), lines = 1, most = 1.15f) }
        }
        // With photos the clips sit on their corner; without, they have a card of their own beside "Add a photo".
        Kid(st, "r-clips", 3, on = { on(it) && it.chosen.isEmpty() && it.c.state.photos.isEmpty() && (it.c.state.videos.isNotEmpty() || it.c.state.adding > 0) }) {
            val n = clipCount(s)
            Tap(if (n == 0) STILL_ADDING else if (n == 1) "1 video. Watch or remove it" else "$n videos. Watch or remove them", { f.watch(null) },
                Modifier.at(178f, 128f).box(124f, 154f), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f), enabled = s.videos.isNotEmpty()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Glyph(Icon.Play, 28f); T(if (n == 0) STILL_ADDING else if (n == 1) "1 video" else "$n videos", 15f, 20f, Modifier.padding(top = 8.dp), most = 1.2f) } }
        }
    }
    val sentence = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    if (!f.quick) Kid(st, "r-title", 4, Modifier.at(36f, 304f).width(318.dp), on = on) { Write(s.draft.title.orEmpty(), { c.edit(title = it.replace("\n", " ").take(120)) }, "Give it a name", Modifier.fillMaxWidth(), fits(s.draft.title), 42f, 600, single = true, track = -.02f, options = sentence) }
    val top = if (f.quick) 304f else 356f
    val waiting = s.voice != null && s.said.isBlank() && s.draft.story.isNullOrBlank() && f.mute && !f.quick
    val typedOnly = s.said.isBlank()
    val ways = !f.quick && !s.draft.story.isNullOrBlank() && keys == 0f; val tale = st.tale
    val writing = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(st.s) { if (st.s == "read" && f.typing) { f.typing = false; kotlinx.coroutines.delay((450 / st.m.pace).toLong()); runCatching { writing.requestFocus() } } }
    LaunchedEffect(st.s, s.said, s.draft.story == null, s.draft.sourceText) { if (st.s == "read") f.retold() }
    Kid(st, "r-words", 5, Modifier.at(36f, top).box(318f, low + 356 - top - if (ways) 58f else 0f).pointerInput(tale.open, tale.style, keys, typedOnly) {
        if ((!tale.open && typedOnly) || keys > 0f) return@pointerInput
        var distance = 0f
        detectHorizontalDragGestures(onDragEnd = {
            if (abs(distance) > 48f * density) {
                val choices = listOf(EXACT, 0, 1, 2)
                val current = choices.indexOf(tale.style).coerceAtLeast(0)
                f.tell(choices[(current + if (distance < 0) 1 else -1).mod(choices.size)])
            }
        }, onHorizontalDrag = { change, delta -> change.consume(); distance += delta })
    }, on = on) {
        Write(s.draft.story.orEmpty(), { c.edit(letter = it) }, if (f.quick) "Say a few words about it" else "Dear Diary,", Modifier.fillMaxSize().focusRequester(writing).graphicsLayer { alpha = if (tale.moving) 0f else 1f }, options = sentence, enabled = !tale.moving)
        RetellOver(st, s.draft.story.orEmpty(), 318, 20f, 30f)
    }
    Kid(st, "r-ways", 6, Modifier.at(36f, low + 356 - 50).width(318.dp), on = { on(it) && ways }) {
        if (typedOnly) Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(if (tale.open) "Close writing styles" else "Change writing style", {
                if (tale.open) tale.open = false else { focus.clearFocus(); tale.open = true }
            }, Modifier.size(48.dp)) { Glyph(if (tale.open) Icon.Close else Icon.More, 22f) }
            if (tale.busy) T("Writing it again…", 16f, 22f, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = SOFT)
            else if (tale.open) Styles(tale, Modifier.weight(1f), typed = true) { f.tell(it) }
            else T("Writing styles", 16f, 22f, color = SOFT)
        } else Styles(tale) { f.tell(it) }
    }
    Kid(st, "r-voice", 5, Modifier.at(36f, 408f).width(318.dp), on = { on(it) && waiting && keys == 0f }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val file = remember(s.voice) { s.voice?.let(c::file) }; val signed = remember(st.s) { SharedAccount(context).currentUser != null }
            val ears = OwnHearing.on(context); val mine = Hearing.of(context) === ears
            var pack by remember { mutableStateOf(Hearing.State.Checking) }; LaunchedEffect(waiting, f.listening, mine, st.s) { if (waiting && !f.listening) pack = Hearing.of(context).state() }
            val online = !BuildConfig.DEBUG && signed && (file?.length() ?: 0) <= LONGEST_ONLINE; val fetch = pack == Hearing.State.CanDownload || pack == Hearing.State.Downloading
            /** This phone has no way of its own to write words, but Rosit can bring one. */
            val offer = pack == Hearing.State.Missing && ears.able
            val read = f.reading; val got = f.fetching
            if (read != null) WritingDown(st, read, Modifier.fillMaxWidth().padding(top = 8.dp))
            else {
                T(when { got != null -> "Getting the speech pack${if (got < 0f) "" else ", ${(got * 100).toInt()}%"}. Your voice is safe in this draft."; f.listening -> "Listening to your recording. It stays in this draft."
                    online && mine -> "Your voice is safe in this draft, but no words came out of it. Listen again, or send it once to Deepgram. Groq is the backup."
                    online -> "Your voice is safe in this draft. Send this recording once to Deepgram for words. Groq is the backup."
                    pack == Hearing.State.Checking -> "Your voice is kept."
                    fetch -> "Your voice is kept. To turn it into words, this phone needs a speech pack from Google. It downloads once."
                    pack == Hearing.State.Ready -> "Your voice is kept, but no words came out of it. Try again, or write them above."
                    offer -> "Your voice is kept. This phone can not write it down by itself, but Rosit can, with one small download."
                    else -> "Your voice is kept, but this phone could not turn it into words. Write them above, or keep it as it is." }, 16f, 24f, Modifier.semantics { if (f.listening) liveRegion = LiveRegionMode.Polite }, weight = 500, color = NIGHT_META, most = 1.25f)
                if (got != null) Coming(got, "The speech pack")
            }
            if (!f.listening) {
                val glass = Color.White.copy(alpha = .14f)
                if (mine && pack == Hearing.State.Ready) Pill("Listen again", fill = glass) { f.hear() }
                if (online) Pill("Send to Deepgram once", fill = glass) { f.transcribe() }
                when { fetch -> Pill(if (online) "Use this phone instead" else "Get it and write my words", fill = glass) { f.hear() }
                    pack == Hearing.State.Ready && !mine -> Pill(if (online) "Use this phone instead" else "Listen again", fill = glass) { f.hear() }
                    offer -> Pill(if (ears.ready) "Let Rosit write it down" else "Let Rosit hear it itself", fill = glass) { if (ears.ready) f.hear(ears) else f.a.go("hearing") } }
            }
        }
    }
    val at = java.time.Instant.ofEpochMilli(s.draft.eventDate).atZone(java.time.ZoneId.systemDefault())
    Kid(st, "r-meta", 8, Modifier.at(36f, 590f + min(0f, st.dy).coerceAtLeast(-60f)).width(318.dp), on = { on(it) && keys == 0f }) { T(whenText(at) + if (s.voice != null) ", with your voice." else ".", 16f, 24f, color = NIGHT_META, lines = 1, most = 1.2f) }
    if (!f.quick) Kid(st, "r-bucket", 4, Modifier.at(36f, 628f + min(0f, st.dy)).width(318.dp), on = { on(it) && keys == 0f }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap("Bucket: ${s.bucketName ?: "none"}. Change it", { f.a.go("file") }, Modifier.weight(1f, false).height(48.dp), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f)) { Row(Modifier.padding(start = 18.dp, end = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(s.bucketName?.take(24) ?: "No bucket", 17f, 24f, Modifier.weight(1f, false), lines = 1, most = 1.2f); Glyph(Icon.Down, 20f) } }
            val n = clipCount(s)
            if (s.videos.isNotEmpty() && (s.photos.isNotEmpty() || st.chosen.isNotEmpty())) Tap(if (n == 1) "1 video. Watch or remove it" else "$n videos. Watch or remove them", { f.watch(null) }, Modifier.height(48.dp), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f)) {
                Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Glyph(Icon.Play, 16f); T(if (n == 1) "1 video" else "$n videos", 17f, 24f, lines = 1, most = 1.2f) } }
        }
    }
    Kid(st, "r-again", 9, Modifier.at(20f, 744f + st.dy), on = on) { Tap(null, { if (f.quick) f.camera() else f.talk() }, Modifier.box(126f, 60f), RoundedCornerShape(30.dp), enabled = !s.saving) { T(if (f.quick) "Another photo" else if (s.voice == null && s.said.isBlank()) "Say it" else "Say it again", 18f, 26f, lines = 1, most = 1f) } }
}

@Composable fun FilePage(f: Flow) {
    val st = f.st; val c = f.c; val a = f.a; val on = { s: Stage -> s.s == "file" }; val which = held(st.s == "file", st.id); val many = which == MANY
    /** What is being filed: one saved memory, several chosen together, or none when it is the draft being made. */
    val all = held(st.s == "file", if (many) st.together() else listOfNotNull(which?.let { st.mem(it) })); val moving = all.firstOrNull()
    val from = held(st.s == "file", a.stack.getOrNull(a.stack.size - 2)?.takeIf { many && it.startsWith("bucket/") }?.substringAfter('/'))
    LaunchedEffect(st.s, many, all.isEmpty(), a.library.loaded) { if (st.s == "file" && which != null && all.isEmpty() && a.library.loaded) a.back() }
    var name by remember(st.s) { mutableStateOf("") }; val calm = LocalCalm.current
    fun within(b: com.peterish8.rosit.data.BucketEntity) = all.isNotEmpty() && all.all { m -> m.buckets.any { it.id == b.id } }
    fun pick(b: com.peterish8.rosit.data.BucketEntity?, new: String?) {
        if (moving != null && st.also) { a.alsoIn(all, b, new, b == null || !within(b)); name = ""; return }
        // Already there and nowhere else: there is nothing to move.
        if (moving != null) { if (new != null || all.any { m -> m.buckets.map { it.id } != listOfNotNull(b?.id) }) { a.move(all, b, new, from); if (many) { st.selecting = false } } } else c.choose(b, new)
        st.m.later(if (calm) 0.0 else .28) { if (st.s == "file") a.back() } }
    Kid(st, "f-back", 0, on = on) { Round(Icon.Back, "Back", 16f) { a.back() } }
    Kid(st, "f-how", 1, Modifier.at(36f, 334f), on = { on(it) && moving != null }) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Move to", !st.also, ink = NIGHT_INK) { st.also = false }; Chip("Also keep in", st.also, ink = NIGHT_INK) { st.also = true } } }
    Kid(st, "f-title", 1, Modifier.at(36f, 362f).width(318.dp), on = { on(it) && moving == null }) { T("Which bucket?", 18f, 26f, color = NIGHT_META, most = 1.3f) }
    if (moving != null) Kid(st, "f-which", 1, Modifier.at(36f, 238f).width(318.dp), on = on) { T(if (all.size > 1) "${number(all.size).replaceFirstChar(Char::uppercase)} memories" else moving.title, 33f, 42f, track = -.02f, lines = 2, most = 1.1f) }
    Kid(st, "f-list", 2, Modifier.at(36f, 398f).box(318f, (if (st.also) 334f else 412f) + st.dy), on = on) {
        Column(Modifier.fillMaxSize().verticalScroll(st.scroll("file"))) {
            @Composable fun row(text: String, chosen: Boolean, go: () -> Unit) = Tap(null, go, Modifier.fillMaxWidth().height(72.dp), RoundedCornerShape(20.dp), give = false, chosen = chosen, align = Alignment.CenterStart) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(text, 28f, 36f, Modifier.weight(1f), track = -.02f, lines = 1, most = 1.15f); if (chosen) Glyph(Icon.Check, 28f) } }
            val signed = !BuildConfig.DEBUG && SharedAccount(LocalContext.current).currentUser != null
            if (moving == null && c.state.photos.isNotEmpty() && signed) {
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("Cloud sees this photo, bucket names and recent titles once.", 14f, 20f, color = NIGHT_META, most = 1.2f)
                    Tap("Suggest a bucket from this photo", { c.suggestWithCloud() }, Modifier.fillMaxWidth().height(52.dp), RoundedCornerShape(20.dp), Color.White.copy(alpha = .14f), enabled = !c.state.visionBusy) {
                        T(if (c.state.visionBusy) "Looking at this photo…" else "Suggest a bucket from this photo", 16f, 22f, Modifier.padding(horizontal = 16.dp), most = 1.2f)
                    }
                    if (c.state.visionLabels.isNotEmpty()) T("Saw: ${c.state.visionLabels.take(4).joinToString(", ")}", 14f, 20f, color = NIGHT_META, most = 1.2f)
                    if (c.state.visionError) T("No suggestion came back. Your photo is still in this draft.", 14f, 20f, color = NIGHT_META, most = 1.2f)
                }
            }
            val fresh = if (moving == null) c.state.newBucket else null
            if (fresh != null) row(fresh, true) { pick(null, fresh) }
            a.library.buckets.forEach { b -> row(b.name, if (moving != null) within(b) else c.state.bucket?.id == b.id) { pick(b, null) } }
            if (!st.also) row(if (from != null) "Out of this bucket" else "No bucket", if (moving != null) all.all { it.buckets.isEmpty() } else c.state.bucketName == null) { pick(null, null) }
            Row(Modifier.fillMaxWidth().height(72.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Write(name, { name = it.take(40) }, "A new bucket", Modifier.weight(1f), 28f, 36f, 600, single = true, track = -.02f, options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                if (name.isNotBlank()) Tap("Use this bucket", { pick(null, name.trim()) }, Modifier.size(48.dp), fill = Color.White) { Glyph(Icon.Check, 24f, NIGHT_INK) }
            }
        }
    }
}

/* ---------- the nightly call ---------- */
@Composable fun AddPage(f: Flow) {
    val st = f.st; val on = { s: Stage -> s.s == "add" }; val glass = Color.White.copy(alpha = .14f); val has = st.chosen.isNotEmpty() || st.offered != null
    Kid(st, "a-close", 0, on = on) { Round(Icon.Close, "Leave it in Drafts", 326f) { f.close() } }
    Kid(st, "a-title", 1, Modifier.at(24f, 92f).width(342.dp), on = on) { T("Photos from today?", 35f, 44f, track = -.025f, most = 1.05f) }
    Kid(st, "a-sub", 2, Modifier.at(24f, 142f).width(342.dp), on = on) { T(if (st.offered != null) "Rosit found one. None is fine too." else "None is fine too.", 17f, 26f, weight = 400, color = SOFT, most = 1.25f) }
    Kid(st, "a-found", 3, on = on) {
        if (has) { val picked = st.chosen.isNotEmpty(); Tap("The latest photo", { f.found() }, Modifier.at(30f, 210f).box(160f, 202f), RoundedCornerShape(28.dp), give = false) { if (picked) Box(Modifier.align(Alignment.TopEnd).offset((-14).dp, 14.dp).size(32.dp).background(Color.White, CircleShape), Alignment.Center) { if (st.chosen.size > 1) T("${st.chosen.size}", 16f, 22f, color = NIGHT_INK) else Glyph(Icon.Check, 20f, NIGHT_INK) } } }
        else if (!f.canSee()) Tap(null, { f.askPhotos() }, Modifier.at(30f, 210f).box(160f, 202f), RoundedCornerShape(28.dp), glass) { T("Let Rosit look for today’s photo", 17f, 24f, Modifier.padding(horizontal = 18.dp), align = TextAlign.Center, most = 1.2f) }
        else Box(Modifier.at(30f, 210f).box(160f, 202f).background(Color.White.copy(alpha = .07f), RoundedCornerShape(28.dp)), Alignment.Center) { T("Nothing from today yet", 17f, 24f, Modifier.padding(horizontal = 18.dp), color = DIM, align = TextAlign.Center, most = 1.2f) }
    }
    Kid(st, "a-more", 4, Modifier.at(200f, 210f), on = on) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((text, icon, go) in listOf(Triple("Gallery", Icon.Photo) { f.openGallery() }, Triple("Camera", Icon.Camera) { f.camera() })) Tap(null, go, Modifier.box(160f, 97f), RoundedCornerShape(28.dp), glass) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(icon, 26f); T(text, 17f, 24f, lines = 1, most = 1.2f) } } } }
}

@Composable fun CallPages(f: Flow, prefs: V2Prefs, nightly: (Boolean) -> Unit) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val on = { s: Stage -> s.s == "calltime" }; val white = Color.White.copy(alpha = .86f)
    fun move(start: Boolean, by: Int) { val (from, until) = shiftWindow(prefs.from, prefs.until, start, by); NightCall.set(context, prefs.nightly, from, until) }
    Kid(st, "n-back", 0, on = on) { Round(Icon.Back, "Back", 16f) { a.back() } }
    Kid(st, "n-title", 1, Modifier.at(24f, 116f).width(326.dp), on = on) { T(quiet("*One call a night, so* today gets told."), 35f, 43f, track = -.025f, most = 1f) }
    Kid(st, "n-text", 2, Modifier.at(24f, 218f).width(330.dp), on = on) { T("It rings once, somewhere in that ${lengthText(prefs.until - prefs.from)}. Nobody is on the other side. You talk, you hang up.", 17f, 26f, weight = 400, color = white, most = 1.12f) }
    Kid(st, "n-on", 3, Modifier.at(24f, 312f), on = on) { Tap(null, { nightly(!prefs.nightly) }, Modifier.height(48.dp), RoundedCornerShape(24.dp), give = false, switch = prefs.nightly) { Row(Modifier.padding(end = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Switch(prefs.nightly, NIGHT_INK); T(if (prefs.nightly) "Ringing tonight".takeIf { prefs.callAt > 0 && java.time.Instant.ofEpochMilli(prefs.callAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now() } ?: "Every night" else "Not ringing", 18f, 26f, lines = 1, most = 1.25f) } } }
    Kid(st, "n-time", 4, Modifier.at(24f, 382f), on = on) { Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { for (start in listOf(true, false)) Column(Modifier.width(162.dp)) {
        val name = if (start) "From" else "Until"; T(name, 17f, 24f, weight = 400, color = white, most = 1.25f)
        Tap("$name, later", { move(start, 15) }, Modifier.offset((-33).dp).box(92f, 48f), RoundedCornerShape(24.dp)) { Glyph(Icon.Up, 26f) }
        T(clock(if (start) prefs.from else prefs.until), 34f, 42f, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, track = -.025f, lines = 1, tabular = true, most = 1.05f)
        Tap("$name, earlier", { move(start, -15) }, Modifier.offset((-33).dp).box(92f, 48f), RoundedCornerShape(24.dp)) { Glyph(Icon.Down, 26f) }
    } } }
    Kid(st, "n-note", 5, Modifier.at(24f, 676f + st.dy).width(342.dp), on = { on(it) && prefs.nightly && NightCall.blocked(context) != null }) { T(NightCall.blocked(context).orEmpty(), 16f, 23f, weight = 500, color = Color(0xFFFFD9A0), most = 1.2f) }

    Kid(st, "g-title", 1, Modifier.at(24f, 112f).width(342.dp), on = { it.s == "ring" }) { T("How was today?", 38f, 46f, Modifier.fillMaxWidth(), track = -.025f, align = TextAlign.Center, most = 1.05f) }
    Kid(st, "g-sub", 3, Modifier.at(24f, 164f).width(342.dp), on = { it.s == "ring" }) { T(if (st.prefs.callName.isBlank()) "Your nightly call" else "${st.prefs.callerName} is calling", 18f, 26f, Modifier.fillMaxWidth(), lines = 1, weight = 400, color = Color.White.copy(alpha = .84f), align = TextAlign.Center) }
    Kid(st, "g-later", 6, Modifier.at(0f, 766f + st.dy).width(390.dp), on = { it.s == "ring" }) { Pill("In ten minutes", Modifier.align(Alignment.Center), size = 18f) { f.later(Again(LocalTime.now().toSecondOfDay() / 60 + 10)) } }
    Kid(st, "g-skip", 0, on = { it.s == "ring" }) { Round(Icon.Close, "Not tonight", 326f) { NightCall.answered(context); a.back() } }

    Kid(st, "o-title", 1, Modifier.at(32f, 190f).width(326.dp), on = { it.s == "later" }) { val again = st.again; T("Okay. " + if (again?.tomorrow == true) "I will ring tomorrow night." else "I will ring again at ${clock(again?.at ?: 0)}.", 38f, 47f, Modifier.fillMaxWidth(), track = -.025f, align = TextAlign.Center, most = 1.05f) }
    Kid(st, "o-now", 4, Modifier.at(0f, 680f + st.dy).width(390.dp), on = { it.s == "later" }) { Pill("Ring me now instead", Modifier.align(Alignment.Center)) { f.ring() } }
}
