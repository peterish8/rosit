package com.peterish8.rosit.v2

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPinStore
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.data.ShareImportCoordinator
import com.peterish8.rosit.features.keepsakes.KeepsakeExport
import com.peterish8.rosit.features.sharing.SharedDoor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

private const val KEEP_IT = "Keep it"
private const val IS_LOCKED = "Rosit is locked"

/** What stands between a locked phone and the library. */
@Stable class Gate(val locked: Boolean, val withPin: Boolean, val ask: ((String) -> Unit) -> Unit, val opened: () -> Unit, val shut: () -> Unit)

/**
 * The whole app: one sky, one stage. Screens never replace each other, their pieces travel.
 * [frames] is off in tests, which move time forward themselves.
 */
@Composable fun Rosit(st: Stage, prefs: V2Prefs, settings: RositPreferences, still: Boolean, gate: Gate? = null, incoming: Intent? = null, consumed: () -> Unit = {}, quick: Boolean = false, leave: () -> Unit = {}, frames: Boolean = true, news: Updates? = null) {
    val a = st.a; val c = st.c; val m = st.m; val context = LocalContext.current; val scope = rememberCoroutineScope()
    st.prefs = prefs.copy(movement = if (st.s == "settings") st.prefs.movement else prefs.movement); st.still = still; m.calm = still; m.pace = if (prefs.fast && !still) FAST else 1f
    val hand = LocalView.current; st.feel = { if (prefs.touch) it.on(hand) }
    st.keypad = gate?.withPin ?: true
    val locked = gate?.locked == true
    val f = remember(st) { Flow(st, context, scope, quick, leave) }; val updates = news ?: remember { Updates(scope) }
    val tape = remember { Tape { a.say("This recording could not be played") } }
    DisposableEffect(Unit) { onDispose { tape.stop() } }
    LaunchedEffect(st, prefs.pins) { st.pins = prefs.pins }
    LaunchedEffect(st, prefs.callPhoto, locked) { st.caller = if (locked) null else CallPhoto.read(context, prefs.callPhoto) }
    if (frames) LaunchedEffect(st) {
        var last = withFrameNanos { it }
        while (true) { withFrameNanos { st.step(((it - last) / 1e9f).coerceIn(0f, .05f)); last = it }; if (st.still && m.resting) delay(40) }
    }
    LaunchedEffect(st) { snapshotFlow { if (st.hold || !c.state.recording) 0f else c.level }.collect { st.speaking = it } }

    Doors(f)
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); today = LocalDate.now() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now(); if (st.s == "pick" || st.s == "add") f.recent() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { tape.pause(); if (!quick) { if (c.state.recording) st.hold = true; if (a.route in Flow.MAKING) c.flush() } }

    /* ---------- coming in ---------- */
    var ready by remember { mutableStateOf(quick) }
    if (!quick && !locked && ready) com.peterish8.rosit.features.sharing.ObserveChatEdits()
    if (!quick) LaunchedEffect(locked) { if (!locked) { a.open(); a.whenRead(); c.resume(); c.ready.await(); f.rejoin(); ready = true } }
    LaunchedEffect(incoming, a.library.loaded, a.library.problem, ready, locked) {
        if (locked || !ready || !a.library.loaded || a.library.problem != null || incoming == null) return@LaunchedEffect
        consumed(); val uri = incoming.data
        fun go() { when {
            incoming.action == Intent.ACTION_SEND || incoming.action == Intent.ACTION_SEND_MULTIPLE -> {
                val reader = ShareImportCoordinator(context, RositData.database(context), RositData.repository(context))
                val photos = runCatching { reader.sharedUris(incoming).filter { reader.isAllowedExternalUri(it) } }.getOrDefault(emptyList())
                val text = if (incoming.action == Intent.ACTION_SEND && incoming.type == "text/plain")
                    runCatching { incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }.getOrNull() else null
                when {
                    !text.isNullOrBlank() -> f.receiveText(text)
                    photos.isNotEmpty() -> f.receive(photos)
                    else -> a.say("That could not be opened. Try sharing it again.")
                }
            }
            uri?.scheme != "rosit" -> Unit
            uri.host == "keepsakes" -> a.tab("days")
            uri.host == "talk" -> f.speak()
            uri.host == "draft" -> { a.reset("drafts") }
            uri.host == "ring" -> if (!NightCall.over(incoming)) f.ring(NightCall.journalDay(context))
            // Only the call Rosit itself placed may start listening; the same link from anywhere else just rings.
            uri.host == "call" -> if (!NightCall.over(incoming)) {
                if (NightCall.placed(context, incoming)) { f.ring(NightCall.journalDay(context)); f.answer() } else f.ring()
            }
        } }
        // Already talking: what is being said goes on, and nothing starts over it.
        if (c.state.recording || c.state.finishing || c.state.saving || c.state.adding > 0) {
            a.say("Finish this memory before opening another.")
            return@LaunchedEffect
        }
        // Whatever is being made is safe in Drafts before anything else opens.
        if (a.route in Flow.MAKING && (!c.state.empty || c.state.said.isNotBlank())) {
            c.saveDraft { if (!st.locked) go() }
        } else go()
    }
    // Reads what is new for finding by meaning, only while Rosit is open and unlocked, and only once a model is here.
    val sense = com.peterish8.rosit.features.meaning.Sense.of(context)
    val may = !quick && !locked && sense.ready
    LaunchedEffect(may, sense.changes, a.library.memories, a.library.loaded, a.library.problem, a.shelf.books, a.shelf.loaded) { if (may) { delay(400); if (a.shelf.loaded) sense.learn("book", a.shelf.books.map { it.entry() }); if (a.library.loaded && a.library.problem == null) sense.learn("memory", a.entries()) } }
    LaunchedEffect(sense.learned) { if (sense.learned > 0) a.shelf.again() }
    LaunchedEffect(c.state.adding, c.origin.size) { f.settle() }
    if (!quick) LaunchedEffect(locked) { if (!locked && com.peterish8.rosit.data.LibraryFolderBackup.failed(context)) a.say("The last copy to your folder did not work", "Fix it") { a.go("backup") } }
    LaunchedEffect(c.state.problem, st.s) { val text = c.state.problem; if (text != null && !locked && st.s !in setOf("talk", "call", "write")) { a.say(text); c.calm() } }
    LaunchedEffect(today) { st.say = null }
    LaunchedEffect(st.s, st.last, st.say, a.library, st.guest, st.recordingIndex) { tape.load(when (st.s) { "home" -> st.saying()?.memory?.voice; "letter" -> st.open?.voice; else -> null }) }
    BackHandler(!locked && (quick || a.stack.size > 1 || st.showing != null || st.view || st.menu || st.tale.open || st.sure || st.ask != null || st.adding != null || st.selecting)) { f.back() }

    /* ---------- the lock ---------- */
    val pad = remember(st) { Pad(scope, st, { V2Store.now(context).pinLength }, { RositPinStore(context).verify(it) }) { pin -> V2Store.update(context) { it.copy(pinLength = pin.length) }; enter(st, gateOf) } }
    SideEffect { gateOf = gate }
    LaunchedEffect(locked) { if (locked) pad.clear() }
    var refused by remember { mutableStateOf<String?>(null) }
    fun unlock() { refused = null; gate?.ask { problem -> if (problem.isEmpty()) enter(st, gate) else refused = problem } }
    LaunchedEffect(locked, gate?.withPin) { if (locked && gate?.withPin == false) unlock() }

    var save by remember { mutableStateOf({}) }
    fun send() = share(st, context, scope)

    CompositionLocalProvider(LocalStage provides st) { BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0509))) {
        val real = LocalDensity.current; val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        // Drawn in the units of the design. On a wide screen the stage stays a phone in the middle and only the sky widens.
        val k = min(w / 390f, h / 690f).coerceAtLeast(.1f); val foot = max(0f, WindowInsets.navigationBars.getBottom(real) / k - 24)
        st.density = k; st.edge = (w - 390 * k) / 2; SideEffect { st.size(h / k - foot, foot) }
        val units: @Composable (@Composable () -> Unit) -> Unit = { CompositionLocalProvider(LocalDensity provides Density(k, 1f), LocalText provides real.fontScale, LocalCalm provides still, LocalPace provides m.pace, content = it) }
        units {
            Placer(st, locked); Decode(st)
            World(st); Listening(st)
            Box(Modifier.align(Alignment.TopCenter).width(390.dp).fillMaxSize().letterDrag(st).homeDrag(st).then(if (st.ask != null) Modifier.clearAndSetSemantics { } else Modifier)) {
                SheetLayer(st); DayRing(st)
                PhotoLayer(st)
                val e = held(st.s == "letter" || st.s == "share", st.open)
                NameLayer(st, e?.letter.orEmpty(), e?.at?.format(day("EEEE d MMMM")).orEmpty())
                if (!quick) {
                    Home(f, today); JournalPage(f, today); StoriesPage(f); SuggestedPage(f); Wall(f); LookBack(f, today); LetterPage(f, tape); SharePage(f, ::send)
                    CallPages(f, prefs, nightly(a)); AddPage(f); PickPage(f)
                    SettingsPage(f, prefs, updates) { gate?.shut?.invoke() }; UpdatePage(f, updates); ListPages(f); WordsPage(f, prefs); HearingPage(f); BackupPage(f); PrivacyPage(f) { answer -> gate?.ask?.invoke(answer) ?: answer(IS_LOCKED) }; OpeningPage(f) { answer -> gate?.ask?.invoke(answer) ?: answer(IS_LOCKED) }; EditPage(f) { save = it }; BucketPages(f) { save = it }; BookPages(f) { save = it }; FilePage(f); TalkPage(f)
                    if (gate != null) {
                        PadPage(st, pad, if (st.dawn) "Good to see you" else pad.say ?: "Enter your PIN", { it.s == "lock" && !it.dawn && it.keypad }, "lock")
                        Kid(st, "lock-other", 1, Modifier.at(24f, 92f).width(342.dp), on = { it.s == "lock" && !it.dawn && !it.keypad }) { T(refused ?: IS_LOCKED, 27f, 36f, Modifier.align(Alignment.Center), track = -.02f, align = androidx.compose.ui.text.style.TextAlign.Center) }
                    }
                }
                CamPage(f); ReadPage(f)
                val books = { a.go("books") }; NavPill(st, { a.tab("home") }, { a.tab("days") }, books); if (!quick) { ShelfButton(f); AsideButton(f) }; PauseButton(st) { if (st.chooseWords) f.type() else if (st.s == "talk" || st.s == "call") f.pause() }
                val n = st.chosen.size; val call = c.state.call
                val pick = if (call) (if (n > 1) "Add these $n" else if (n == 1) "Add this one" else "No photos tonight") else if (st.chooseWords) "Talk" else if (n <= 1 || c.state.videos.isNotEmpty()) "Done" else "Done, $n photos"
                val add = if (n > 1) "Add these $n" else if (n == 1) "Add this photo" else "No photos tonight"
                val name = when (st.s) { "pick" -> pick; "add" -> add; "cam" -> "Take photo"; "how" -> "Talk"; "talk" -> "Done talking"; "call" -> "Hang up"; "read" -> KEEP_IT; "calltime" -> "Ring me now"; "ring" -> "Answer"; "later" -> "Okay"; "edit", "bucketedit" -> "Save"; "bucketnew" -> "Make this bucket"; "books" -> "New book"; "book" -> "Add a thought"; "bookedit" -> if (a.shelf.making?.row?.kept == true) "Save" else KEEP_IT; "file" -> "Done"; "update" -> updates.button; "lock" -> "Unlock"; "share" -> if (st.sent) "Shared" else "Share this card"; else -> "New memory" }
                BigButton(st, name, !(st.s == "read" && (c.state.saving || st.tale.busy)) && !(st.s == "update" && updates.busy) && !st.sent, {
                    when (st.s) { "pick" -> if (st.chooseWords) f.talk() else f.pickDone(); "cam" -> f.shoot(); "how" -> f.talk(); "talk", "call" -> f.done(); "read" -> f.keep(); "calltime" -> f.ring(); "ring" -> f.answer(); "add" -> f.addDone(); "later" -> a.reset(); "share" -> send(); "edit", "bucketedit", "bucketnew", "bookedit" -> save(); "books" -> a.go("bookedit/${a.shelf.begin()}"); "book" -> st.id?.let { a.shelf.think(it); a.go("bookedit/$it") }; "file" -> a.back(); "update" -> updates.press(context); "lock" -> unlock(); "home", "all", "days", "buckets", "bucket", "month", "stories" -> f.plus() }
                }, books, remember(pick, add, updates.button) { labels(st, c, pick, add, updates.button) })
                Ripples(st)
                NoteBar(st)
                SurePage(f)
                if (!locked) ClipViewer(f, tape)
            }
        }
        // The shared page lies over the stage. In a conversation it clears, and the one sky and sea show through.
        // What it opens is a page of the stage: the conversation then waits, whole but unseen, until that page is left.
        if ((st.s == "shared" || st.aside && st.s in setOf("letter", "search")) && !quick && !locked) MaterialTheme(darkColorScheme(background = NIGHT_SHEET, surface = NIGHT_SHEET, surfaceContainer = SHARED_RAISED, surfaceContainerHigh = SHARED_RAISED, primary = Color.White, onPrimary = NIGHT_INK), typography = SHARED_TYPE, shapes = SHARED_SHAPES) {
            val live = st.s == "shared" && st.ask == null && !st.menu; val seen = m.seen { m["aside"] < .98f }
            Surface(Modifier.fillMaxSize().layout { what, room -> val p = what.measure(room); layout(p.width, p.height) { if (seen) p.place(0, 0) } }.graphicsLayer { m.tick; alpha = (1 - m["aside"]).coerceIn(0f, 1f) }
                .then(if (live) Modifier else Modifier.clearAndSetSemantics { }).drawBehind {
                m.tick; val open = m["chat"].coerceIn(0f, 1f)
                drawRect(Color.Black, alpha = .34f * open)
            }, color = Color.Transparent, contentColor = Color.White) {
                CompositionLocalProvider(LocalCalm provides still, LocalPace provides m.pace, LocalLive provides live) {
                    Box(Modifier.safeDrawingPadding()) {
                        CompositionLocalProvider(com.peterish8.rosit.features.sharing.LocalChatSky provides { st.chatSky = it }) {
                            LocalShared.current({ st.chatting = it }) { a.back() }
                        }
                    }
                }
            }
        }
        // Its menus and its questions are the app's own, and lie over it.
        if (!locked) units { Box(Modifier.align(Alignment.TopCenter).width(390.dp).fillMaxSize()) { OptionsPage(st); AskPage(st) } }
    } }
}
private var gateOf: Gate? = null
/** The shared page is built from Android’s own controls; they are given the app’s letters. */
private val SHARED_TYPE = androidx.compose.material3.Typography().run {
    fun androidx.compose.ui.text.TextStyle.ours() = copy(fontFamily = hanken, fontWeight = androidx.compose.ui.text.font.FontWeight(if (fontSize.value > 17) 600 else 500), letterSpacing = 0.sp)
    copy(headlineSmall = headlineSmall.ours(), titleLarge = titleLarge.ours(), titleMedium = titleMedium.ours(), bodyLarge = bodyLarge.ours(),
        bodyMedium = bodyMedium.ours(), bodySmall = bodySmall.ours(), labelLarge = labelLarge.ours(), labelMedium = labelMedium.ours(), labelSmall = labelSmall.ours())
}
private val SHARED_RAISED = Color(0xFF17235C)
private val SHARED_SHAPES = androidx.compose.material3.Shapes(extraSmall = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(36.dp))
/** What the shared page is made of. Screen tests put made-up conversations here, so no server is asked. */
internal val LocalShared = androidx.compose.runtime.staticCompositionLocalOf<@Composable ((Boolean) -> Unit, () -> Unit) -> Unit> { { chat, back -> SharedDoor(chat, back) } }
/** The right PIN: the sun comes up, and the day is there. */
private fun enter(st: Stage, gate: Gate?) {
    if (gate == null || !gate.locked) return
    st.a.open()
    st.m.later(.25) { st.dawn = true }; st.m.later(2.1) { gate.opened() }
}

/**
 * While someone talks nobody touches the screen, and a screen that goes dark by itself would lock Rosit and stop the recording.
 * So it stays on while Rosit listens. On a call it goes dark against the ear, as on any phone; Android does not count that as switched off.
 */
@Composable private fun Listening(st: Stage) {
    val c = st.c; val view = LocalView.current; val context = LocalContext.current
    val hears = c.state.recording && !c.state.held || st.a.shelf.talking != null
    DisposableEffect(view, hears) { view.keepScreenOn = hears; onDispose { view.keepScreenOn = false } }
    if (st.s == "call" && c.state.recording) LifecycleStartEffect(Unit) {
        val power = context.getSystemService(PowerManager::class.java); val near = PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK
        val ear = if (power.isWakeLockLevelSupported(near)) power.newWakeLock(near, "rosit:call").apply { setReferenceCounted(false); acquire(3 * 60 * 60 * 1000L) } else null
        // After hanging up it stays dark until the phone has left the ear.
        onStopOrDispose { if (ear?.isHeld == true) ear.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
    }
}

/** Reads what the places depend on, and sets the springs going when any of it changes. Nothing else on screen is composed again for it. */
@Composable private fun Placer(st: Stage, locked: Boolean) {
    st.wants(); val route = st.a.route
    SideEffect { if (st.locked && !locked) st.dawn = false; st.locked = locked; val first = !st.m.knows("hr"); st.route(route); st.place(first) }
}

private fun labels(st: Stage, c: CreateModel, pick: String, add: String, update: String): List<Triple<String, (Stage) -> Boolean, @Composable () -> Unit>> {
    fun on(vararg names: String): (Stage) -> Boolean { val set = names.toSet(); return { it.s in set } }
    @Composable fun Say(text: String) = T(text, 19f, 26f, color = WHITE_INK, lines = 1, most = 1.1f)
    @Composable fun Timed(text: String, ink: Color) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { val sec by remember { derivedStateOf { c.seconds.toInt() } }; Say(text); T("${sec / 60}:${"%02d".format(sec % 60)}", 19f, 26f, weight = 500, color = ink, lines = 1, tabular = true, most = 1.1f) }
    @Composable fun With(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Float, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(icon, size, WHITE_INK); Say(text) }
    return listOf(
        Triple("plus", on("home", "all", "days", "buckets", "bucket", "month", "stories", "books")) { Glyph(Icon.Plus, 28f, WHITE_INK) },
        Triple("pick", on("pick")) { Say(pick) }, Triple("add", on("add")) { Say(add) }, Triple("how", on("how")) { With(Icon.Mic, 24f, "Talk") },
        Triple("calltime", on("calltime")) { With(Icon.Phone, 24f, "Ring me now") }, Triple("ring", on("ring")) { Glyph(Icon.Phone, 36f, WHITE_INK) },
        Triple("call", on("call")) { Glyph(Icon.Phone, 34f, modifier = Modifier.graphicsLayer { rotationZ = 135f }) }, Triple("talk", on("talk")) { Timed("Done", Color(0xFF6B4A60)) },
        Triple("later", on("later")) { Say("Okay") }, Triple("read", on("read")) { Say(if (c.state.saving) "Keeping…" else KEEP_IT) }, Triple("edit", on("edit", "bucketedit")) { Say("Save") }, Triple("book", on("book")) { Say("Add a thought") }, Triple("bookedit", on("bookedit")) { Say(if (st.a.shelf.making?.row?.kept == true) "Save" else KEEP_IT) }, Triple("newbucket", on("bucketnew")) { Say("Make this bucket") }, Triple("update", on("update")) { Say(update) }, Triple("filed", { s: Stage -> s.s == "file" && s.also }) { Say("Done") }, Triple("lock", on("lock")) { Say("Unlock") },
        Triple("share", { s: Stage -> s.s == "share" && !s.sent && !s.solo }) { With(Icon.Share, 22f, "Share") }, Triple("sent", { s: Stage -> s.s == "share" && s.sent }) { Glyph(Icon.Check, 28f, WHITE_INK) })
}

/** One line at the foot of the screen, with one way back. It waits longer when there is something to press. */
@Composable private fun NoteBar(st: Stage) {
    val a = st.a; val problem = a.library.problem; val fault = remember(problem) { problem?.let { Note(it, "Try again", { a.reload() }) } }
    // Under a conversation it could not be read, so it waits.
    val now = if (st.locked || st.s == "shared") null else a.note ?: fault; val shown = held(now != null, now)
    LaunchedEffect(now) { if (now != null && now !== fault) { delay(if (now.action != null) 4500 else 2100 + 30L * max(0, now.text.length - 30)); a.hush(now) } }
    Kid(st, "note", 0, Modifier.width(390.dp).offset(y = (672 + st.dy).dp), on = { now != null }) {
        if (shown != null) {
            val box = Modifier.align(Alignment.Center).widthIn(max = 350.dp).background(Color(6, 9, 28, 240), RoundedCornerShape(28.dp)).padding(start = 22.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }
            @Composable fun Act() { if (shown.action != null) Tap(null, { a.hush(shown); shown.run?.invoke() }, Modifier.padding(vertical = 4.dp), RoundedCornerShape(24.dp)) { T(shown.action, 16f, 24f, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = Color(0xFFFFC98A), lines = 1, most = 1.3f) } }
            @Composable fun Shut() = Tap("Close this message", { a.hush(shown) }, Modifier.size(48.dp)) { Glyph(Icon.Close, 20f, Color.White.copy(alpha = .72f)) }
            // Beside a button a long message would be a narrow column, so its button goes under it.
            if (shown.action != null && shown.text.length > 60) Column(box) {
                Row { T(shown.text, 16f, 23f, Modifier.weight(1f).padding(top = 14.dp), most = 1.4f); Shut() }
                Box(Modifier.offset(x = (-16).dp)) { Act() }
            } else Row(box, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                T(shown.text, 16f, 23f, Modifier.weight(1f, false).padding(vertical = 13.dp), most = 1.4f)
                Act(); Shut()
            }
        }
    }
}

/** Everything Android has to be asked for, each only when its button is pressed. */
@Composable private fun Doors(f: Flow) {
    val a = f.a
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) f.record() else { a.say("The microphone is off for Rosit. You can write instead."); f.type() } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) { if (a.route != "cam") a.go("cam") } else { a.say("The camera is off for Rosit. You can allow it in Android’s settings."); if (f.quick) f.leave() } }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (f.canSee()) f.recent() else a.say("That is fine. “From your phone” still works.") }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { f.chosen(it) }
    // The memory they are for is remembered, even if Android closes Rosit while the photos are being chosen.
    var into by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var exportId by remember { mutableStateOf<String?>(null) }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val id = exportId
        exportId = null
        if (uri != null) {
            val memory = a.library.memories.find { it.id == id }
            if (f.st.locked || memory == null || f.st.s != "letter" || f.st.open?.id != id) {
                a.say("Open the memory and try saving the text again.")
            } else scope.launch {
                try {
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        checkNotNull(f.context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                            it.write(memory.readableLetter())
                        }
                    }
                    a.say("Text file saved")
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { a.say("Could not save the file. Try another folder.") }
            }
        }
    }
    val more = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { uris -> into?.let { a.addPhotos(it, uris) }; into = null }
    // Clips are bound to where they were asked from, so they never land in whatever happens to be open later.
    var clipsFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var forDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val clips = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { uris ->
        val kept = clipsFor; val draft = forDraft; clipsFor = null; forDraft = null
        if (uris.isNotEmpty()) when {
            kept != null -> if (f.st.locked) a.say("Rosit locked before the video was added. Pick it again.") else a.addVideos(kept, uris)
            draft != null -> f.c.addVideos(uris, draft)
        }
    }
    SideEffect {
        f.exportLetter = { id -> exportId = id; document.launch("Memory.txt") }
        f.openMore = { into = it; more.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        f.askMic = { mic.launch(Manifest.permission.RECORD_AUDIO) }; f.askCamera = { camera.launch(Manifest.permission.CAMERA) }
        f.askPhotos = { photos.launch(when { Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES); else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE) }) }
        f.openGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
        f.openVideos = { memory -> clipsFor = memory; forDraft = if (memory == null) f.c.state.draft.id else null; clips.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
    }
    if (f.quick) LaunchedEffect(Unit) { if (!allowed(f.context, Manifest.permission.CAMERA)) f.askCamera() }
}
@Composable private fun nightly(a: AppModel): (Boolean) -> Unit {
    val context = LocalContext.current
    fun set(on: Boolean) { val p = V2Store.now(context); NightCall.set(context, on, p.from, p.until) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) set(true) else a.say("Notifications are off, so Rosit can not ring. You can still talk any time.") }
    return { on -> if (on && Build.VERSION.SDK_INT >= 33 && !allowed(context, Manifest.permission.POST_NOTIFICATIONS)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else set(on) }
}

/** The card leaves the screen while the real one, four times as sharp, is made behind it. */
private fun share(st: Stage, context: Context, scope: CoroutineScope) {
    if (st.sent || st.s != "share") return
    val m = st.m; val e = st.open ?: return; val plan = st.card(); val alone = st.solo
    val photo = (e.reelItems.getOrNull(st.reelIndex) as? MemorySlide.Photo)?.file ?: e.photos.firstOrNull()
    if (alone && photo == null) { st.a.back(); return }
    m.to("gs", .92f, 13f)
    val made = scope.async(Dispatchers.Default) { runCatching {
        val picture = if (photo != null && (alone || plan.photo.o > 0)) decodePhoto(photo) else null
        KeepsakeExport.write(context, if (alone) checkNotNull(picture) else renderCard(plan, picture, e.tint, e.title, e.letter, e.at.format(day("EEEE d MMMM")), TextMeasurer(createFontFamilyResolver(context), Density(1f, 1f), LayoutDirection.Ltr, 0)))
    } }
    m.later(.17) { m.to("gs", 1.04f, 9f, .8f); m.to("gr", 7f, 5f); st.ripple(195f, 320f); st.sent = true }
    m.later(1.55) {
        if (st.s == "share") st.a.back(); m.to("gs", 1f, 7f); m.to("gr", 0f, 7f)
        scope.launch { try { KeepsakeExport.share(context, made.await().getOrThrow()) } catch (x: CancellationException) { throw x } catch (_: Exception) { st.a.say("The card could not be made. Your memory is safe.") } }
    }
}

/** The photo the right way up, small enough to hand to another app. */
internal fun decodePhoto(file: File): Bitmap {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, opts); opts.inJustDecodeBounds = false; opts.inSampleSize = 1
    while (max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 3000) opts.inSampleSize *= 2
    val bitmap = checkNotNull(BitmapFactory.decodeFile(file.path, opts)); val turn = ExifInterface(file).rotationDegrees
    return if (turn == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
}
