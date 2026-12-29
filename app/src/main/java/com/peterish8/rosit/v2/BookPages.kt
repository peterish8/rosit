package com.peterish8.rosit.v2

import kotlin.math.roundToInt
import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.BookFileEntity
import com.peterish8.rosit.data.BookStore.Companion.FELT
import com.peterish8.rosit.data.BookStore.Companion.SAID
import com.peterish8.rosit.features.meaning.Meaning
import com.peterish8.rosit.features.meaning.Sense
import com.peterish8.rosit.features.meaning.Tier
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max

private const val DELETE_BOOK = "Delete this book"

private val WAITING = Color(0xFF9AA4CC)
private val RED_INK = Color(0xFFFF7A72)
private fun dated(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(day("d MMMM yyyy"))
/** A soft light passes over words that are being worked on. */
private fun Modifier.passing(st: Stage, on: Boolean) = if (!on || st.still) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); st.m.beat; val soft = 70 * density; val x = -soft + ((st.m.t / 1.7) % 1.0).toFloat() * (size.width + 2 * soft)
    drawRect(Brush.linearGradient(0f to Color.Transparent, .5f to Color(0xFFFFE9C4), 1f to Color.Transparent, start = Offset(x - soft, 0f), end = Offset(x + soft, soft / 2)), blendMode = BlendMode.SrcAtop)
}
private fun open(f: Flow) { f.st.reveal = false; f.a.go("books") }

/* ---------- beside the bar ---------- */
/** How far the bar steps aside for the round button. */
internal const val ASIDE = 36f
/** Where the bar is after a pull of [way] from [from], between [low] and [high]: slow, quick, slow, and heavier the further it goes past an end. */
internal fun pulled(from: Float, way: Float, low: Float = 0f, high: Float = 1f): Float {
    val at = from.roundToInt() + way
    if (at < low) return low - .12f * (1 - kotlin.math.exp((at - low) * 1.6f)); if (at > high) return high + .12f * (1 - kotlin.math.exp((high - at) * 1.6f))
    val whole = kotlin.math.floor(at); val part = at - whole
    return whole + part * part * (3 - 2 * part)
}
/**
 * The bar follows the finger, and a round button comes out beside it: books to the right, the other to the left.
 * -1 is the left one out, 1 the right one. With neither there, nothing here exists.
 */
@Composable internal fun Modifier.shelfDrag(st: Stage, open: () -> Unit): Modifier = if (!st.prefs.books && !st.prefs.beside) this else pointerInput(st, st.prefs.books, st.prefs.beside) {
    val low = if (st.prefs.beside) -1f else 0f; val high = if (st.prefs.books) 1f else 0f
    // The finger moves a target, eased in and out along an S with a soft stop past each end. Letting go hands its speed to the spring.
    val speed = VelocityTracker(); var from = 0f; var way = 0f
    fun end(side: Int, push: Float = 0f) { st.reveal = side == 1; st.tucked = side == -1; val on = side != 0; st.m.fling("bk", side.toFloat(), 8f, .46f, if (on) side * (push * side).coerceIn(3f, 4.4f) else if (st.m["bk"] < 0) (push).coerceIn(2.6f, 4.4f) else push.coerceIn(-4.4f, -2.6f)) }
    detectHorizontalDragGestures({ from = st.m["bk"].coerceIn(low, high); way = 0f; speed.resetTracking() }, {
        val push = speed.calculateVelocity().x / 1000; val now = st.m["bk"]; val was = from.roundToInt()
        end((if (push > 2f) was + 1 else if (push < -2f) was - 1 else if (now - was > .3f) was + 1 else if (was - now > .3f) was - 1 else was).coerceIn(low.toInt(), high.toInt()), push)
    }, { end(if (st.reveal) 1 else if (st.tucked) -1 else 0) }) { c, by -> if (st.m.spring("nav").goal > 0) { c.consume(); way -= by / density / 90; speed.addPosition(c.uptimeMillis, Offset(way * 1000, 0f)); st.m.jump("bk", pulled(from, way, low, high)) } }
}.semantics { customActions = listOfNotNull(CustomAccessibilityAction("Open Books") { open(); true }.takeIf { st.prefs.books }, CustomAccessibilityAction("Open Private") { st.a.go("shared"); true }.takeIf { st.prefs.beside }) }

/** The one on the other side: the same round button, mirrored. It says as little as the lock does. */
@Composable fun AsideButton(f: Flow) {
    val st = f.st; val m = st.m; if (!m.seen { m["bk"] < -.01f }) return
    val on = m.seen { m["bk"] < -.6f && m.spring("nav").goal > 0 }
    Tap("Private", { st.tucked = false; f.a.go("shared") }, Modifier.graphicsLayer { m.tick; val u = (-m["bk"]).coerceIn(0f, 1.4f) * m["nav"].coerceIn(0f, 1f); translationX = (45 - (1 - u) * 26) * density; translationY = (754 + st.dy) * density; alpha = ((u - .15f) / .7f).coerceIn(0f, 1f); scaleX = .7f + .3f * u; scaleY = scaleX }.box(60f, 60f), give = false, enabled = on) {
        Box(Modifier.fillMaxSize().drawBehind { drawCircle(Color(60, 42, 58, 150)); drawCircle(Color.White.copy(alpha = .13f), size.minDimension / 2 - density / 2, style = Stroke(density)) }, Alignment.Center) { Glyph(Icon.Lock, 24f) }
    }
}

@Composable fun ShelfButton(f: Flow) {
    val st = f.st; val m = st.m; if (!m.seen { m["bk"] > .01f }) return
    val on = m.seen { m["bk"] > .6f && m.spring("nav").goal > 0 }
    Tap("Books", { open(f) }, Modifier.graphicsLayer { m.tick; val u = m["bk"].coerceIn(0f, 1.4f) * m["nav"].coerceIn(0f, 1f); translationX = (285 + (1 - u) * 26) * density; translationY = (754 + st.dy) * density; alpha = ((u - .15f) / .7f).coerceIn(0f, 1f); scaleX = .7f + .3f * u; scaleY = scaleX }.box(60f, 60f), give = false, enabled = on) {
        Box(Modifier.fillMaxSize().drawBehind { drawCircle(Color(60, 42, 58, 150)); drawCircle(Color.White.copy(alpha = .13f), size.minDimension / 2 - density / 2, style = Stroke(density)) }, Alignment.Center) { Glyph(Icon.Book, 26f) }
    }
}

/* ---------- the shelf, a book, and making one ---------- */
@Composable fun BookPages(f: Flow, save: (() -> Unit) -> Unit) {
    val st = f.st; val a = f.a; val k = a.shelf; val context = LocalContext.current; val sense = Sense.of(context)
    val top = 206f; val keys = WindowInsets.ime.getBottom(LocalDensity.current) / st.density
    var erase by remember(st.s) { mutableStateOf<String?>(null) }
    Kid(st, "shelf-top", 0, on = { it.s == "books" }) { Round(Icon.Back, "Back", 16f) { a.back() }; T("Books", 24f, 48f, Modifier.at(80f, 50f).width(230.dp), track = -.02f, lines = 1, most = 1.1f) }
    Kid(st, "shelf-meaning", 0, on = { it.s == "books" && k.books.isNotEmpty() }) { // Small to look at, still 48 to touch.
        Tap("Search by meaning, ${Meaning.on(context).tier?.title ?: "off"}", { a.go("meaning") }, Modifier.at(330f, 50f).box(48f, 48f)) { Box(Modifier.size(34.dp).background(Color.White.copy(alpha = .13f), CircleShape), Alignment.Center) { Glyph(Icon.Meaning, 17f) } } }
    Kid(st, "shelf-field", 1, Modifier.at(36f, 140f).box(318f, 52f), on = { it.s == "books" && k.books.isNotEmpty() }) { Row(Modifier.fillMaxSize().background(Color.White.copy(alpha = .1f), RoundedCornerShape(26.dp)).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        // While it looks, the glass breathes. Nothing else moves.
        Box(Modifier.graphicsLayer { if (k.looking && !st.still) { st.m.beat; alpha = .62f + .38f * wave(st.m.t, 5.0) } }) { Glyph(Icon.Search, 20f, NIGHT_META) }
        Write(k.query, { k.ask(it.take(120)) }, if (sense.ready) "What it was about, or how it felt" else "A title or a word", Modifier.weight(1f), 18f, 26f, single = true)
        if (k.query.isNotEmpty()) Tap("Clear", { k.ask("") }, Modifier.size(48.dp)) { Glyph(Icon.Close, 18f, NIGHT_META) } } }
    Kid(st, "shelf-body", 1, Modifier.at(0f, top).box(390f, max(120f, st.h + st.foot - top - keys)), on = { it.s == "books" }) {
        val list = k.shown; val rows = (list.size + 2) / 3; val end = st.shelfTop - top + rows * SHELF_ROW
        Column(Modifier.fillMaxSize().verticalScroll(st.scroll("books"))) {
            Box(Modifier.width(390.dp).height(max(if (list.isEmpty()) 150f else 0f, end).dp)) {
                if (k.loaded && list.isEmpty()) T(if (k.query.isBlank()) quiet("The books you read can live here. *Take a photo of one and say what it left with you.*") else quiet("Nothing close to that. *Try other words.*"), 22f, 30f, Modifier.at(36f, 14f).width(318.dp).semantics { liveRegion = LiveRegionMode.Polite }, track = -.015f)
                list.forEachIndexed { i, b -> val (x, y) = st.shelfAt(i); if (st.near(y)) Tap(if (b.row.kept) b.title else "${b.title}, not finished", { k.face = 0; a.go(if (b.row.kept) "book/${b.id}" else "bookedit/${b.id}") }, Modifier.at(x, y - top).box(98f, 190f), RoundedCornerShape(18.dp), align = Alignment.TopStart) {
                    Column(Modifier.padding(top = 142.dp).fillMaxWidth()) { T(b.title, 15f, 19f, lines = 2, most = 1.15f); if (!b.row.kept) T("Not finished", 14f, 18f, weight = 500, color = Color(0xFFFFC98A), lines = 1, most = 1.1f) } } }
            }
            if (k.query.isBlank()) Column(Modifier.padding(horizontal = 36.dp)) {
                k.binned.forEach { b -> val asks = erase == b.id; Row(verticalAlignment = Alignment.CenterVertically) {
                    Entry(if (asks) "Gone for good?" else "Put back ${b.title}", if (asks) "Keep it" else daysLeft(b.row.trashedAt ?: 0, V2Store.binSince(context)).let { if (it == 1) "1 day left" else "$it days left" }, Modifier.weight(1f), arrow = false) { if (asks) erase = null else k.restore(b) }
                    if (asks) Tap("Delete ${b.title} for good", { erase = null; k.erase(b) }, Modifier.padding(start = 10.dp).height(48.dp), RoundedCornerShape(24.dp), Color.White) { T("Delete", 16f, 22f, Modifier.padding(horizontal = 16.dp), color = NIGHT_INK, lines = 1, most = 1.1f) }
                    else Tap("Delete ${b.title} for good. It asks once more", { erase = b.id }, Modifier.size(48.dp)) { Glyph(Icon.Trash, 20f, NIGHT_META) } } }
            }
            Box(Modifier.height((130 + st.foot).dp))
        }
    }

    /* one book */
    val b = held(st.s == "book", k.book(st.id)); var more by remember(st.s, st.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(st.s, b == null, k.loaded) { if (st.s == "book" && k.loaded && k.book(st.id) == null) a.reset("books") }
    val tape = remember { Tape { a.say("This recording could not be played") } }; var heard by remember { mutableStateOf<File?>(null) }
    DisposableEffect(Unit) { onDispose { tape.stop() } }; LaunchedEffect(st.s) { tape.stop(); heard = null }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { tape.pause(); k.hush() }
    fun quiet() { tape.stop(); heard = null }
    @Composable fun Voice(id: String, file: BookFileEntity, sound: File, n: Int, gone: Boolean) = Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { val on = tape.playing && heard == sound
        Tap(if (on) "Stop" else "Hear your voice", { if (heard != sound) { tape.load(sound); heard = sound }; tape.toggle() }, Modifier.height(48.dp), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f), enabled = k.talking == null) { Row(Modifier.padding(start = 14.dp, end = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Glyph(if (on) Icon.Pause else Icon.Play, 20f); val s = remember(sound) { ((sound.length() - WavFile.HEADER) / WavFile.BYTES_PER_SECOND).toInt() }; T((if (n > 0) "And more, " else "Your voice, ") + "${s / 60}:${"%02d".format(s % 60)}", 16f, 22f, lines = 1, tabular = true, most = 1.2f) } }
        if (gone) Tap("Delete this recording", { quiet(); k.remove(id, file.part, file) }, Modifier.size(48.dp), enabled = k.talking == null) { Glyph(Icon.Trash, 19f, RED_INK) } }
    Kid(st, "b-top", 0, on = { it.s == "book" }) { Round(Icon.Back, "Back", 16f) { a.back() }; Round(Icon.Trash, DELETE_BOOK, 268f) { st.sure = true }; Round(Icon.Pen, "Change this book", 326f) { b?.let { a.go("bookedit/${it.id}") } } }
    Kid(st, "b-body", 1, Modifier.at(0f, 116f).box(390f, st.h - 228), on = { it.s == "book" }) { if (b != null) Box(Modifier.fillMaxSize().verticalScroll(st.scroll("book"))) {
        b.photos.forEachIndexed { i, _ -> val p = st.bookPose(i, b.photos.size); if (i != k.face) Tap("Photo ${i + 1} of ${b.photos.size}", { k.face = i }, Modifier.at(p.x, p.y - 116).box(p.w, p.h), RoundedCornerShape(p.r.dp)) { } }
        Column(Modifier.padding(start = 36.dp, end = 36.dp, top = 284.dp)) {
            T(b.title, fits(b.title), 40f, track = -.02f, most = 1.3f)
            T(dated(b.row.createdAt), 16f, 22f, Modifier.padding(top = 4.dp), weight = 500, color = NIGHT_META, most = 1.4f)
            for ((part, name, text) in listOf(Triple(SAID, "What it said", b.row.said), Triple(FELT, "What you felt", b.row.felt)) + b.notes.map { Triple(it.part, dated(it.createdAt), it.text) }) androidx.compose.runtime.key(part) { val voices = b.files.filter { it.part == part }; val wide = more == part; if (text.isNotBlank() || voices.isNotEmpty()) {
                Row(Modifier.padding(top = 13.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(name, 16f, 22f, Modifier.weight(1f), color = NIGHT_META, most = 1.4f)
                    Tap(if (wide) "Close" else "Change or delete. $name", { more = if (wide) null else part }, Modifier.size(48.dp)) { Glyph(if (wide) Icon.Close else Icon.More, 20f, NIGHT_META) } }
                AnimatedVisibility(wide, enter = if (st.still) EnterTransition.None else fadeIn(tween(ms(260), ms(80))) + expandVertically(tween(ms(320), easing = EASE)), exit = if (st.still) ExitTransition.None else fadeOut(tween(ms(120))) + shrinkVertically(tween(ms(280), easing = EASE))) { Row(Modifier.padding(top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                    Pill("Change", size = 16f, fill = Color.White.copy(alpha = .14f)) { k.revise(b.id, part); a.go("bookedit/${b.id}") }
                    Tap(null, { quiet(); more = null; k.remove(b.id, part) }, Modifier.heightIn(min = 48.dp), RoundedCornerShape(28.dp), Color.White.copy(alpha = .14f)) { T("Delete", 16f, 24f, Modifier.padding(horizontal = 22.dp, vertical = 10.dp), color = RED_INK) } } }
                if (text.isNotBlank()) T(text, 20f, 31f, weight = 500, most = 1.8f)
                voices.forEachIndexed { n, v -> b.file(v)?.let { Voice(b.id, v, it, n, wide) } } } }
            Box(Modifier.height(30.dp))
        }
    } }

    /* making or changing one */
    LaunchedEffect(st.s, st.id, k.loaded) { if (st.s == "bookedit" && k.loaded) st.id?.let(k::edit) else if (st.s.isNotEmpty() && st.s !in setOf("bookedit", "lock")) k.leave() }
    var into by rememberSaveable { mutableStateOf<String?>(null) }; var shot by rememberSaveable { mutableStateOf<String?>(null) }; var asked by rememberSaveable { mutableStateOf(SAID) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(BOOK_PHOTOS)) { all -> into?.let { k.add(it, all) } }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val file = shot?.let(::File); shot = null; if (ok && file != null && file.length() > 0) into?.let { k.add(it, listOf(Uri.fromFile(file)), file) } else file?.discard() }
    fun camera() { val file = File(context.cacheDir, "camera/${System.currentTimeMillis()}.jpg"); file.parentFile?.run { mkdirs(); listFiles()?.forEach { it.discard() } }; shot = file.path; into = st.id
        runCatching { take.launch(FileProvider.getUriForFile(context, "${context.packageName}.keepsakes.files", file)) }.onFailure { a.say("No camera app could be opened. Choose a photo instead.") } }
    val see = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) camera() else a.say("The camera is off for Rosit. Choose a photo instead.") }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) { quiet(); k.talk(asked) } else a.say("The microphone is off for Rosit. You can write instead.") }
    fun done() = k.keep { if (a.route.startsWith("bookedit")) a.back() }
    if (st.s == "bookedit") save { done() }
    val w = held(st.s == "bookedit", k.making)
    Kid(st, "w-top", 0, on = { it.s == "bookedit" }) { Round(Icon.Back, "Back", 16f) { a.back() }; T(if (held(st.s == "bookedit", k.note) != null) (if (k.fresh) "A new thought" else "Change this") else if (w?.row?.kept == true) "Change this book" else "A book you read", 24f, 48f, Modifier.at(80f, 50f).width(286.dp), track = -.02f, lines = 1, most = 1.1f) }
    Kid(st, "w-body", 1, Modifier.at(0f, 126f).box(390f, max(120f, st.h + st.foot - 126 - keys - if (keys > 0) 0f else 112f + st.foot)), on = { it.s == "bookedit" && w != null }) { if (w != null) Box(Modifier.fillMaxSize().verticalScroll(st.scroll("bookedit"))) {
        w.photos.forEachIndexed { i, p -> val at = st.makePose(i); Tap("Take out photo ${i + 1}", { k.drop(p) }, Modifier.at(at.x, at.y - 126).box(at.w, at.h), RoundedCornerShape(18.dp), align = Alignment.TopEnd) { Box(Modifier.padding(5.dp).size(22.dp).background(Color(6, 9, 28, 190), CircleShape), Alignment.Center) { Glyph(Icon.Close, 12f) } } }
        val rows = (w.photos.size + 3) / 4
        Column(Modifier.padding(start = 36.dp, end = 36.dp, top = (20 + rows * MAKE_ROW).dp)) {
            val one = held(st.s == "bookedit", k.note)
            if (one == null || k.fresh) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val room = w.photos.size < BOOK_PHOTOS
                Pill("Take a photo", size = 16f, fill = Color.White.copy(alpha = .14f), enabled = room) { into = st.id; if (allowed(context, Manifest.permission.CAMERA)) camera() else see.launch(Manifest.permission.CAMERA) }
                Pill("From your phone", size = 16f, fill = Color.White.copy(alpha = .14f), enabled = room) { into = st.id; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
            val sentence = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            if (one != null) T(w.title, 27f, 36f, Modifier.padding(top = 20.dp), track = -.02f, lines = 2, most = 1.3f) else Write(w.row.title, { k.title(it.replace("\n", " ").take(120)) }, "Its name", Modifier.padding(top = 20.dp).fillMaxWidth(), 27f, 36f, 600, single = true, track = -.02f, options = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            for ((part, question) in (listOf(SAID to "What did it say?", FELT to "What did you feel?") + w.notes.map { it.part to if (it.part == one && k.fresh) "What do you feel?" else dated(it.createdAt) }).filter { one == null || it.first == one }) {
                val on = k.talking == part; val wait = k.hearing == part
                Row(Modifier.padding(top = 18.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    T(question, 18f, 26f, Modifier.weight(1f), color = NIGHT_META, most = 1.3f)
                    if (one == null && part != SAID && part != FELT) Tap("Delete the thought of $question", { quiet(); k.remove(w.id, part) }, Modifier.size(48.dp), enabled = !on && !wait) { Glyph(Icon.Trash, 19f, NIGHT_META) }
                    Tap(if (on) "Done talking" else "Talk. $question", { if (on) k.hush() else { asked = part; if (allowed(context, Manifest.permission.RECORD_AUDIO)) { quiet(); k.talk(part) } else mic.launch(Manifest.permission.RECORD_AUDIO) } }, Modifier.height(48.dp), RoundedCornerShape(24.dp), if (on) Color.White else Color.White.copy(alpha = .14f), enabled = !wait && (on || k.talking == null && k.hearing == null)) {
                        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { val ink = if (on) NIGHT_INK else if (wait) WAITING else if (k.talking != null || k.hearing != null) DIM else Color.White; val loud by animateFloatAsState(if (on) k.level else 0f, tween(90), label = "loud")
                            Box(Modifier.graphicsLayer { scaleX = 1 + .3f * loud.coerceIn(0f, 1f); scaleY = scaleX }) { Glyph(if (wait) Icon.Pen else Icon.Mic, 20f, ink, Modifier.graphicsLayer { if (wait && !st.still) { st.m.beat; rotationZ = 7 * wave(st.m.t, 6.0); translationX = 1.5f * density * wave(st.m.t, 3.0) } }) }; val sec by remember { derivedStateOf { k.seconds.toInt() } }
                            T(if (on) "Done ${sec / 60}:${"%02d".format(sec % 60)}" else if (wait) "Writing…" else "Talk", 16f, 22f, Modifier.passing(st, wait).semantics { if (wait) liveRegion = LiveRegionMode.Polite }, color = ink, lines = 1, tabular = true, most = 1.15f) } }
                }
                val text = k.words(part)
                if (on || wait) T(listOf(text, k.forming.takeIf { on }.orEmpty()).filter(String::isNotBlank).joinToString(" ").ifBlank { if (wait) "Your voice is safe. The words come next." else "Just talk. The words appear here." }, 20f, 30f, Modifier.padding(top = 4.dp).passing(st, wait).fillMaxWidth().heightIn(min = 60.dp), weight = 500, color = if (wait) WAITING else if (text.isBlank() && k.forming.isBlank()) DIM else Color.White, most = 1.6f)
                else Write(text, { k.answer(part, it) }, if (part == SAID) "The story, or the one idea that stayed" else if (part == FELT) "Laughed, cried, called someone" else "What stayed, what changed, what you did not feel", Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 60.dp), options = sentence)
                w.files.filter { it.part == part }.forEachIndexed { n, v -> w.file(v)?.let { Voice(w.id, v, it, n, !on && !wait) } }
            }
            if (one == null && !w.empty) Tap(DELETE_BOOK, { st.sure = true }, Modifier.padding(top = 30.dp).heightIn(min = 48.dp), RoundedCornerShape(24.dp)) { Row(Modifier.padding(end = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Glyph(Icon.Trash, 20f, RED_INK); T(DELETE_BOOK, 17f, 24f, color = RED_INK, most = 1.3f) } }
            Box(Modifier.height(30.dp))
        }
    } }
    MeaningPage(f)
}

/* ---------- which model finds things ---------- */
@Composable private fun MeaningPage(f: Flow) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val all = remember { Meaning.on(context) }; val best = remember { all.suggestion() }
    var more by remember(st.s == "meaning") { mutableStateOf(false) }; var pick by remember(st.s == "meaning") { mutableStateOf(all.coming ?: all.tier ?: best) }
    Kid(st, "g-top", 0, on = { it.s == "meaning" }) { Round(Icon.Back, "Back", 16f) { a.back() }; T("Search by meaning", 24f, 48f, Modifier.at(80f, 50f).width(286.dp), track = -.02f, lines = 1, most = 1.1f) }
    Kid(st, "g-body", 1, Modifier.at(0f, 138f).box(390f, st.h + st.foot - 138), on = { it.s == "meaning" }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("meaning")).padding(horizontal = 36.dp)) {
        all.changes
        T(quiet("Ask the way you would ask a friend: *the one that made me call home.* It all happens on this phone."), 22f, 30f, Modifier.padding(top = 10.dp), track = -.015f)
        @Composable fun Row(t: Tier, tap: () -> Unit) = Tap(null, tap, Modifier.fillMaxWidth().heightIn(min = 84.dp), RoundedCornerShape(20.dp), give = false, chosen = t == pick, align = Alignment.CenterStart, enabled = all.coming == null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(t.title + if (t == best) ", suggested" else "", 22f, 30f, track = -.02f, most = 1.3f); T(t.line, 16f, 23f, weight = 500, color = NIGHT_META, most = 1.5f)
                    T(if (all.tier == t) "In use" else if (all.here(t)) "On this phone" else Meaning.size(t.bytes), 15f, 22f, weight = 500, color = NIGHT_META, most = 1.4f) }
                Box(Modifier.size(28.dp)) { if (more) { if (t == pick) Glyph(Icon.Check, 26f) } else Glyph(Icon.Down, 24f, NIGHT_META) } } }
        Box(Modifier.padding(top = 18.dp).fillMaxWidth().background(Color.White.copy(alpha = .09f), RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 6.dp)) { Turn(more, st.still) { wide -> Column { if (wide) Tier.entries.forEach { t -> Row(t) { pick = t; more = false } } else Row(pick) { more = true } } } }
        val coming = all.coming
        if (coming != null) {
            Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = .2f), RoundedCornerShape(3.dp))) { Box(Modifier.fillMaxWidth(all.part.coerceIn(0f, 1f)).height(6.dp).background(Color.White, RoundedCornerShape(3.dp))) }
            T(if (all.part >= .999f) "Trying it out" else "Downloading, ${(all.part * 100).toInt()}%", 16f, 24f, Modifier.padding(top = 10.dp), weight = 500, color = NIGHT_META, most = 1.5f)
            Pill("Stop", Modifier.padding(top = 10.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .14f)) { all.stop() }
        } else if (all.tier == pick) {
            all.quicker(pick)?.let { T("On this phone it takes about ${"%.1f".format(all.took(pick) / 1000f)} seconds to answer. ${it.title} would be quicker.", 16f, 24f, Modifier.padding(top = 14.dp), weight = 500, color = Color(0xFFFFC98A), most = 1.5f) }
            Pill("Use words only", Modifier.padding(top = 18.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .14f)) { all.choose(null) }
        } else Pill(if (all.here(pick)) "Use ${pick.title}" else "Download ${pick.title}, ${Meaning.size(pick.bytes)}", Modifier.padding(top = 18.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .2f)) { if (all.here(pick)) all.choose(pick) else all.fetch(pick) }
        all.problem?.let { T(it, 16f, 24f, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = 500, color = Color(0xFFFFC98A), most = 1.5f) }
        T("It comes from Hugging Face, once. What you write is never sent anywhere. Without it, words and titles still find things.", 16f, 24f, Modifier.padding(top = 16.dp), weight = 500, color = NIGHT_META, most = 1.5f)
        Tier.entries.filter { all.here(it) && it != all.tier && coming == null && (all.tier?.models?.containsAll(it.models) != true) }.forEach { t -> Entry("Remove ${t.title} from this phone", arrow = false) { all.remove(t) } }
        Box(Modifier.height((40 + st.foot).dp))
    } }
}
