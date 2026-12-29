package com.peterish8.rosit.v2

import androidx.compose.ui.semantics.onLongClick
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.snap
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.EncryptedBackup
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.data.PinResult
import com.peterish8.rosit.data.RestoreMode
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPinStore
import com.peterish8.rosit.features.sharing.SharedAccount
import com.peterish8.rosit.features.updates.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

private const val PIN_OFF = "pin/off"
private const val PIN_PHONE = "pin/phone"

/* ---------- the PIN ---------- */
/** Takes digits and says when they are right. [length] is how long the PIN is, when Rosit has learnt it. */
@Stable internal class Pad(private val scope: CoroutineScope, private val st: Stage, private val length: () -> Int, private val check: suspend (String) -> PinResult, private val right: (String) -> Unit) {
    var digits by mutableStateOf(""); private set
    var say by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false); private set
    var shake = -9.0; private set
    val spots get() = if (length() in 4..6) length() else max(4, digits.length)
    val asks get() = length() !in 4..6 && digits.length >= 4 && !busy
    fun clear() { digits = ""; st.pin = 0; say = null; busy = false }
    fun key(d: Char) {
        if (busy || digits.length >= 6) return
        say = null; digits += d; st.pin = digits.length
        if (digits.length == (length().takeIf { it in 4..6 } ?: 6)) send()
    }
    fun delete() { if (!busy) { digits = digits.dropLast(1); st.pin = digits.length } }
    fun send() {
        if (busy || digits.length < 4) return
        busy = true; val pin = digits
        scope.launch {
            val answer = runCatching { check(pin) }.getOrElse { if (it is CancellationException) throw it; PinResult.Unavailable }
            when (answer) {
                PinResult.Approved -> { right(pin); busy = false }
                PinResult.Incorrect -> wrong("That is not it. Try again")
                is PinResult.Wait -> wrong("Too many tries. Wait ${if (answer.seconds >= 60) "${(answer.seconds + 59) / 60} min" else "${answer.seconds} s"}")
                PinResult.Unavailable -> wrong("The PIN could not be checked on this phone")
            }
        }
    }
    fun wrong(text: String) { st.feel(Touch.No); shake = st.m.trip; say = text; digits = ""; st.pin = 0; busy = false }
}

@Composable internal fun PadPage(st: Stage, pad: Pad, title: String, on: (Stage) -> Boolean, id: String, help: String? = null) {
    val m = st.m; val dy = st.dy
    Kid(st, "$id-title", 0, Modifier.at(24f, 92f).width(342.dp), on = { on(it) || id == "lock" && it.s == "lock" && it.dawn }) { T(title, 27f, 36f, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }, track = -.02f, align = TextAlign.Center, lines = 2, most = 1.15f) }
    Kid(st, "$id-shade", 0, Modifier.at(0f, 380f + dy).box(390f, 464f + st.foot), on = on) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(4, 8, 23, 0), .14f to Color(4, 8, 23, 128), 1f to Color(4, 8, 23, 168)))) }
    Kid(st, "$id-dots", 1, Modifier.at(0f, 150f).width(390.dp), on = { on(it) || id == "lock" && it.s == "lock" && it.dawn && it.keypad }) {
        Row(Modifier.align(Alignment.Center).semantics { contentDescription = "${pad.digits.length} digits entered" }.graphicsLayer { m.beat; val u = (m.trip - pad.shake).toFloat(); translationX = if (u < .5f && !st.still) kotlin.math.sin(u * 38) * 12 * exp(-u * 6) * density else 0f }, Arrangement.spacedBy(20.dp)) {
            for (i in 0 until pad.spots) { val u by animateFloatAsState(if (i < pad.digits.length || st.dawn) 1f else 0f, tween(ms(180)), label = "dot"); Box(Modifier.size(13.dp).graphicsLayer { alpha = .34f + .66f * u; scaleX = .72f + .28f * u; scaleY = scaleX }.background(Color.White, CircleShape)) }
        }
    }
    if (help != null) Kid(st, "$id-help", 2, Modifier.at(36f, 184f).width(318.dp), on = on) { T(help, 16f, 24f, Modifier.fillMaxWidth(), weight = 400, color = SOFT, align = TextAlign.Center, most = 1.2f) }
    Kid(st, "$id-keys", 2, Modifier.at(33f, 424f + dy), on = on) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (row in listOf("123", "456", "789", " 0<")) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { for (k in row) when (k) {
            ' ' -> if (pad.asks) Tap("Done", { pad.send() }, Modifier.box(96f, 76f), RoundedCornerShape(38.dp)) { Glyph(Icon.Check, 32f) } else Box(Modifier.box(96f, 76f))
            '<' -> Tap("Delete last digit", { pad.delete() }, Modifier.box(96f, 76f).graphicsLayer { alpha = if (pad.digits.isEmpty()) 0f else 1f }, RoundedCornerShape(38.dp), enabled = pad.digits.isNotEmpty()) { Glyph(Icon.Delete, 30f) }
            else -> Tap("$k", { pad.key(k) }, Modifier.box(96f, 76f), RoundedCornerShape(38.dp)) { T("$k", 34f, 44f, weight = 400, most = 1.1f) }
        } }
    } }
}

/** Turning the lock or screenshots on or off always asks for the PIN, in both directions. */
@Composable fun PrivacyPage(f: Flow, ask: ((String) -> Unit) -> Unit) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val scope = rememberCoroutineScope(); val store = remember { RositPinStore(context) }
    val on = { s: Stage -> s.s == "privacy" }; val route = held(st.s == "privacy", a.route); val settings = a.settings ?: return
    val fresh = remember(route, st.s) { !store.isConfigured() }; val change = route == "pin/change"
    var step by remember(route, st.s) { mutableIntStateOf(0) }; var first by remember(route, st.s) { mutableStateOf("") }; var old by remember(route, st.s) { mutableStateOf("") }
    val making = fresh || change && step > 0
    // While the phone's own lock guards Rosit, it has to agree before anything here changes. A new PIN proves nothing.
    val guarded = remember(route, st.s) { settings.appLockEnabled && (!settings.useRositPin || fresh) }; var agreed by remember(route, st.s) { mutableStateOf(false) }
    LaunchedEffect(st.s, route) { if (st.s == "privacy" && guarded) ask { problem -> if (st.s == "privacy" && a.route == route) { if (problem.isEmpty()) agreed = true else { a.say(problem); a.back() } } } }
    fun finish(length: Int) {
        V2Store.update(context) { it.copy(pinLength = length) }
        when { change -> a.say("Your PIN is changed"); route == "screenshots" -> a.set { it.copy(screenshotsAllowed = !settings.screenshotsAllowed) }
            route == PIN_OFF -> a.set { it.copy(appLockEnabled = false) }
            route == PIN_PHONE -> { ask { problem -> if (a.route == route) { if (problem.isEmpty()) a.set { it.copy(appLockEnabled = true, useRositPin = false) } else a.say(problem); a.back() } }; return }
            else -> a.set { it.copy(appLockEnabled = true, useRositPin = true) } }
        a.back()
    }
    val pad = remember(route, st.s) { Pad(scope, st, { if (making) (if (first.isEmpty()) 0 else first.length) else V2Store.now(context).pinLength }, { pin ->
        if (guarded && !agreed) PinResult.Unavailable else if (!making) store.verify(pin) else if (first.isEmpty()) PinResult.Approved else if (pin != first) PinResult.Incorrect else if (change) store.change(old, pin) else store.create(pin) }) { pin -> Unit.also { padRight?.invoke(pin) } } }
    padRight = { pin -> when { !making && change -> { old = pin; step = 1; pad.clear() }; !making -> finish(pin.length); first.isEmpty() -> { first = pin; pad.clear() }; else -> finish(pin.length) } }
    LaunchedEffect(st.s, route) { if (st.s == "privacy") { st.pin = 0 } }
    LaunchedEffect(pad.say) { if (pad.say != null && making && first.isNotEmpty()) { first = ""; pad.say = "Those were not the same. Choose again" } }
    val title = pad.say ?: when { guarded && !agreed -> "Confirm it is you"; making && first.isEmpty() -> if (change) "Choose a new PIN" else "Choose a PIN"; making -> "And once more"; else -> "Enter your PIN" }
    val help = when { guarded && !agreed -> "With the lock you use for this phone."; making && first.isEmpty() -> "Four to six digits, only for Rosit. It can not be looked up if you forget it."; making -> null; change -> "The one you use now."
        route == "screenshots" -> if (settings.screenshotsAllowed) "To block screenshots again." else "To allow screenshots of what is open in Rosit."; route == PIN_OFF -> "To open Rosit without a lock from now on."; route == PIN_PHONE -> "Then your phone's own lock takes over."; else -> "To lock Rosit whenever the screen goes off." }
    Kid(st, "v-back", 0, on = on) { Round(Icon.Back, "Back", 16f) { a.back() } }
    PadPage(st, pad, title, on, "v", help)
}
/** One way in, always: a Rosit PIN, the phone's own lock, or none. Changing it asks for the lock that is on now. */
@Composable fun OpeningPage(f: Flow, ask: ((String) -> Unit) -> Unit) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val settings = a.settings ?: return
    val now = when { !settings.appLockEnabled -> 2; settings.useRositPin -> 0; else -> 1 }
    fun choose(i: Int) {
        if (i == now) return
        if (i == 1 && !context.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) { a.say("Set a screen lock in your phone's settings first"); return }
        when { i == 0 -> a.go("pin/on"); now == 0 -> a.go(if (i == 1) PIN_PHONE else PIN_OFF)
            else -> ask { problem -> if (a.route == "opening") { if (problem.isEmpty()) a.set { it.copy(appLockEnabled = i == 1, useRositPin = false) } else a.say(problem) } } }
    }
    Sheet(st, "opening", "Open Rosit with", back = { a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("opening")).padding(horizontal = 36.dp)) {
        listOf("A Rosit PIN" to "Four to six digits, only for Rosit.", "This phone's lock" to "The fingerprint, face, PIN or pattern you already use.", "No lock" to "Rosit opens straight away for anyone holding this phone.").forEachIndexed { i, (name, what) ->
            Tap(null, { choose(i) }, Modifier.fillMaxWidth().heightIn(min = 92.dp), RoundedCornerShape(20.dp), give = false, chosen = i == now, align = Alignment.CenterStart) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { T(name, 24f, 32f, track = -.02f, most = 1.3f); T(what, 16f, 24f, weight = 500, color = NIGHT_META, most = 1.5f) }
                    Box(Modifier.size(28.dp)) { if (i == now) Glyph(Icon.Check, 28f) } } }
        }
        if (now == 0) Entry("Change your PIN", ink = NIGHT_INK) { a.go("pin/change") }
        Box(Modifier.height((40 + st.foot).dp))
    } }
}
private var padRight: ((String) -> Unit)? = null

/* ---------- settings ---------- */
@Composable fun SettingsPage(f: Flow, prefs: V2Prefs, updates: Updates, lock: () -> Unit) {
    val st = f.st; val a = f.a; val m = st.m; val context = LocalContext.current; val on = { s: Stage -> s.s == "settings" }; val settings = a.settings ?: return
    // Which part is open. It stays open for a page behind it, and is closed again after leaving Settings.
    val hand = androidx.compose.ui.platform.LocalView.current; var open by remember { mutableStateOf<String?>(null) }; LaunchedEffect(st.s) { if (st.s == "home") open = null }
    Kid(st, "x-top", 0, on = on) { Round(Icon.Back, "Back", 16f) { a.back() }; T("Settings", 24f, 48f, Modifier.at(80f, 50f), track = -.02f, most = 1.1f)
        Round(Icon.Search, "Find a setting", 268f) { a.go("findsettings") }
        val seen = settings.appLockEnabled; if (seen) Round(Icon.Lock, "Lock now", 326f, onClick = lock) }
    Sheet(st, "findsettings", "Find a setting", back = { a.back() }) {
        var query by remember { mutableStateOf("") }
        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
        val results = remember(query) { matchingSettings(query) }
        Column(Modifier.fillMaxSize().padding(horizontal = 36.dp)) {
            Box(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .12f), RoundedCornerShape(26.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Write(query, { query = it.take(64) }, "Try backup or vibration", Modifier.fillMaxWidth().focusRequester(focus), 18f, 26f, single = true)
            }
            LaunchedEffect(st.s) { if (st.s == "findsettings") focus.requestFocus() }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
                if (results.isEmpty()) T("No setting found. Try another word.", 18f, 26f, color = NIGHT_META)
                results.forEach { result ->
                    Entry(result.name) {
                        if (result.route != null) a.swap(result.route)
                        else { open = result.group; a.back() }
                    }
                }
            }
        }
    }
    Kid(st, "x-sky", 1, Modifier.at(30f, 100f), on = on) {
        T("Drag across the sky", 17f, 24f, Modifier.at(-6f, 6f), weight = 500, most = 1.2f)
        val slide = hourToSlide(st.dragging ?: st.hour())
        fun keep(h: Float) { V2Store.update(context) { it.copy(light = -1, hour = h) }; st.prefs = V2Store.now(context); st.dragging = null }
        Box(Modifier.at(0f, 40f).box(330f, 216f).semantics { contentDescription = "Light of the app, morning to night"; stateDescription = clock((st.hour() * 60).toInt()); progressBarRangeInfo = ProgressBarRangeInfo(slide, 0f..1f); setProgress { keep(slideToHour(it.coerceIn(0f, 1f))); true } }
            .pointerInput(LocalLive.current) { awaitEachGesture {
                val down = awaitFirstDown(); fun put(x: Float) { st.dragging = slideToHour((x / size.width).coerceIn(0f, .999f)) }
                put(down.position.x); down.consume(); horizontalDrag(down.id) { put(it.position.x); it.consume() }; st.dragging?.let(::keep)
            } })
    }
    val h = st.dragging ?: prefs.hour; val light = if (prefs.light >= 0 && st.dragging == null) prefs.light else if (h > 19.4f || h < 4.5f) 4 else if (h < 9) 1 else if (h > 16.4f) 3 else if (h > 10.5f && h < 14.5f) 2 else -1
    Kid(st, "x-light", 2, Modifier.at(26f, 360f), on = on) { Row(Modifier.background(Color(5, 9, 30, 158), RoundedCornerShape(26.dp)).padding(horizontal = 4.dp, vertical = 2.dp)) {
        listOf("Now" to 54f, "Morning" to 80f, "Noon" to 58f, "Evening" to 78f, "Night" to 60f).forEachIndexed { i, (name, w) ->
            val chosen = i == light; val fill by animateColorAsState(if (chosen) Color.White else Color.Transparent, tween(ms(300)), label = "light"); val ink by animateColorAsState(if (chosen) NIGHT_INK else Color.White, tween(ms(300)), label = "light ink")
            Tap(null, { V2Store.update(context) { it.copy(light = i) } }, Modifier.box(w, 48f), give = false, chosen = chosen) { Box(Modifier.box(w, 44f).background(fill, RoundedCornerShape(22.dp)), Alignment.Center) { T(name, 16f, 22f, color = ink, lines = 1, most = 1.05f) } }
        }
    } }
    Kid(st, "x-list", 2, Modifier.at(0f, 424f).box(390f, st.h + st.foot - 424), on = on) { Column(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).verticalScroll(st.scroll("settings")).padding(start = 24.dp, end = 24.dp, top = 28.dp)) {
        var energy by remember { mutableFloatStateOf(prefs.movement) }; var holding by remember { mutableStateOf(false) }; val quiet = settings.reducedMotionOverride == true
        val shown = if (quiet) 0f else energy; val word = (shown * 100).let { if (it < 3) "Still" else if (it < 38) "Barely" else if (it < 68) "Gentle" else if (it < 88) "Lively" else "Windy" }
        fun put(v: Float) { energy = v; st.prefs = st.prefs.copy(movement = v); if (quiet && v > .02f) a.set { it.copy(reducedMotionOverride = false) } }
        fun keep() { V2Store.update(context) { it.copy(movement = energy) } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("Movement", 18f, 26f); T(word, 18f, 26f, color = Color(0xFFC9BCC7)) }
        val grow by animateFloatAsState(if (holding) 1.14f else 1f, tween(ms(150)), label = "thumb")
        Canvas(Modifier.padding(top = 4.dp).box(342f, 48f).semantics { contentDescription = "How much the sky and water move"; stateDescription = word; progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f); setProgress { put(it.coerceIn(0f, 1f)); keep(); true } }
            .pointerInput(quiet) { awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false); val x0 = down.position; var mine = false; fun at(x: Float) = put(((x / density - 14) / 314).coerceIn(0f, 1f))
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!mine && !c.isConsumed && kotlin.math.abs(c.position.x - x0.x) > 4 * density && kotlin.math.abs(c.position.x - x0.x) > kotlin.math.abs(c.position.y - x0.y)) { mine = true; holding = true }
                    if (c.isConsumed && !mine) break
                    if (c.changedToUp()) { if (!mine) at(c.position.x); c.consume(); break }
                    if (mine) { at(c.position.x); c.consume() } }
                holding = false; keep()
            } }) {
            val d = density; val x = 14 + 314 * shown; drawRoundRect(Color.White.copy(alpha = .2f), Offset(0f, 21 * d), Size(size.width, 6 * d), CornerRadius(3 * d)); drawRoundRect(Color.White, Offset(0f, 21 * d), Size(x * d, 6 * d), CornerRadius(3 * d))
            drawCircle(Color.Black.copy(alpha = .25f), 15 * grow * d, Offset(x * d, 25.5f * d)); drawCircle(Color.White, 14 * grow * d, Offset(x * d, 24 * d))
        }
        Box(Modifier.height(8.dp))
        @Composable fun Part(name: String, inside: String, body: @Composable () -> Unit) = Group(name, inside, open == name, { open = if (open == name) null else name }, body)
        Part("Screen and touch", "Speed and vibration") {
            Entry("Faster screens", switch = prefs.fast, enabled = !st.still) { V2Store.update(context) { it.copy(fast = !it.fast) } }
            if (st.still) T("Reduced motion is on", 15f, 21f, color = Color(0xFFC9BCC7))
            Entry("Small touches", switch = prefs.touch) {
                V2Store.update(context) { it.copy(touch = !it.touch) }
                if (!prefs.touch && !Touch.Kept.on(hand)) a.say("Touch vibration is unavailable. Check your phone's haptic settings.")
            }
            if (prefs.touch) Entry("Try vibration", arrow = false) {
                if (!Touch.Kept.on(hand)) a.say("Touch vibration is unavailable. Check your phone's haptic settings.")
            }
        }
        Part("Nightly call", "Time, photo and name") {
            Entry("Time", NightCall.nextText(prefs)) { a.go("nightly") }
            val calls = rememberCoroutineScope(); val face = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) calls.launch { a.say(if (CallPhoto.choose(context, uri)) "This photo is on your calls now" else "That photo could not be opened") } }
            Entry("Photo on the call", if (prefs.callPhoto == 0L) "The moon" else "Yours") { face.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (prefs.callPhoto != 0L) Entry("Bring back the moon on calls", arrow = false) { CallPhoto.use(context, 0) }
            // The name opens right here, and is kept with every letter typed.
            var naming by remember(st.s) { mutableStateOf(false) }; val pen = remember { androidx.compose.ui.focus.FocusRequester() }; val room = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }; val thick = androidx.compose.ui.platform.LocalDensity.current.density
            Column(Modifier.bringIntoViewRequester(room)) {
                Entry("Name on the call", prefs.callerName, arrow = !naming) { naming = !naming }
                if (naming) {
                    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    Box(Modifier.padding(bottom = 10.dp).fillMaxWidth().background(Color.White.copy(alpha = .1f), RoundedCornerShape(26.dp)).padding(horizontal = 20.dp, vertical = 13.dp)) {
                        Write(prefs.callName, { new -> V2Store.update(context) { it.copy(callName = new.replace("\n", " ").take(24)) } }, "Rosit", Modifier.fillMaxWidth().focusRequester(pen), 18f, 26f, single = true,
                            options = KeyboardOptions(KeyboardCapitalization.Words), actions = KeyboardActions(onDone = { keys?.hide(); naming = false }))
                    }
                    LaunchedEffect(Unit) { delay(120); runCatching { pen.requestFocus() }; delay(350); room.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, 1f, 480 * thick)) }
                }
            }
        }
        Part("Privacy", "Lock, screenshots and camera") {
            Entry("Open Rosit with", when { !settings.appLockEnabled -> "No lock"; settings.useRositPin -> "Your PIN"; else -> "Phone lock" }) { a.go("opening") }
            Entry("Allow screenshots", switch = settings.screenshotsAllowed) { a.go("screenshots") }
            Entry("Quick Camera tile", switch = settings.quickCameraShortcut) { a.set { it.copy(quickCameraShortcut = !it.quickCameraShortcut) } }
        }
        Part("Letters and books", "Writing, search and Books") {
            Entry("How letters are written") { a.go("words") }
            Entry("Search by meaning", com.peterish8.rosit.features.meaning.Meaning.on(context).tier?.title ?: "Off") { a.go("meaning") }
            Entry("Books", switch = prefs.books) { V2Store.update(context) { it.copy(books = !it.books) }; if (!prefs.books) a.say("Swipe the bar at the bottom to the left to find Books") else st.reveal = false }
        }
        Part("Drafts and backup", "Unfinished, saved and deleted") {
            Entry("Memory suggestions") { a.go("suggested") }
            Entry("Drafts", a.library.drafts.size.takeIf { it > 0 }?.toString()) { a.go("drafts") }
            Entry("Backup and restore", LibraryFolderBackup.short(context)) { a.go("backup") }
            Entry("Bin", a.library.trash.size.takeIf { it > 0 }?.toString()) { a.go("bin") }
        }
        // One tap looks for a new Rosit. If there is one, this part grows into a page of its own.
        val next = updates.offer; LaunchedEffect(next) { if (next != null && open == "Updates" && st.s == "settings") { a.go("update"); open = null } }
        Group("Updates", next?.let { "Rosit ${it.version} is ready" } ?: "This is Rosit ${BuildConfig.VERSION_NAME}", open == "Updates", {
            if (next != null) a.go("update") else if (open == "Updates") open = null else { open = "Updates"; if (!updates.busy) updates.press(context) }
        }) { UpdateCard(updates) }
        // The only way to what is shared. It says nothing about what is behind it.
        Box(Modifier.padding(top = 20.dp).fillMaxWidth()) { Held("Private", { a.go("shared") }, Modifier.align(Alignment.Center).size(48.dp)) { Glyph(Icon.Lock, 14f, Color(0x66C9BCC7)) } }
        Box(Modifier.height((40 + st.foot).dp))
    } }
}

/** One part of Settings. A tap makes it larger right where it is, with its choices inside; another tap puts them away. */
@Composable private fun Group(name: String, inside: String, open: Boolean, toggle: () -> Unit, body: @Composable () -> Unit) {
    val calm = LocalCalm.current; val pace = LocalPace.current; val see = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val turn by animateFloatAsState(if (open) 90f else 0f, if (calm) snap() else bounce(.7f, 320f, pace), label = "group")
    LaunchedEffect(open) { if (open) { delay(if (calm) 30 else (320 / pace).toLong()); see.bringIntoView() } }
    Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().bringIntoViewRequester(see).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = .09f))) {
        Tap(null, toggle, Modifier.fillMaxWidth().heightIn(min = 72.dp).semantics { stateDescription = if (open) "Open" else "Closed" }, RoundedCornerShape(24.dp), give = false) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T(name, 19f, 26f, track = -.01f, most = 1.5f); T(inside, 15f, 21f, weight = 500, color = Color(0xFFC9BCC7), most = 1.4f) }
                Glyph(Icon.Next, 20f, Color(0xFFC9BCC7), Modifier.graphicsLayer { rotationZ = turn })
            }
        }
        AnimatedVisibility(open, enter = if (calm) EnterTransition.None else expandVertically(bounce(.86f, 300f, pace), Alignment.Top) + fadeIn(tween(ms(260), ms(90))), exit = if (calm) ExitTransition.None else shrinkVertically(bounce(1f, 380f, pace), Alignment.Top) + fadeOut(tween(ms(130)))) { Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp)) { body() } }
    }
}

/** Looking for a new Rosit, and what came of it. */
@Composable private fun UpdateCard(updates: Updates) {
    val context = LocalContext.current
    Column(Modifier.padding(bottom = 12.dp).fillMaxWidth()) {
        updates.line?.let { T(it, 16f, 24f, Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = 500, color = Color(0xFFC9BCC7), most = 1.5f) }
        Pill(updates.button, Modifier.padding(top = 14.dp).fillMaxWidth(), fill = Color.White.copy(alpha = .16f), enabled = !updates.busy) { updates.press(context) }
    }
}

/** A new Rosit has the whole page: everything that changed, and one big button. */
@Composable fun UpdatePage(f: Flow, updates: Updates) {
    val st = f.st; val next = updates.offer; val on = { s: Stage -> s.s == "update" }
    LaunchedEffect(st.s, next) { if (st.s == "update" && next == null) f.a.back() }
    Kid(st, "update-top", 0, on = on) { Round(Icon.Back, "Back", 16f) { f.a.back() }; T("Update", 24f, 48f, Modifier.at(80f, 50f).width(286.dp), track = -.02f, lines = 1, most = 1.1f) }
    Kid(st, "update-body", 1, Modifier.at(36f, 124f).box(318f, 604f + st.dy), on = on) { if (next != null) Column(Modifier.fillMaxSize()) {
        T("Rosit ${next.version} is ready", 30f, 38f, track = -.025f, most = 1.2f)
        T(listOfNotNull("You have ${BuildConfig.VERSION_NAME}", next.sizeBytes?.let(::formatSize), if (next.apkUrl.endsWith("/$UPGRADE_APK_NAME")) null else "made for this phone").joinToString(", "), 16f, 24f, Modifier.padding(top = 4.dp), weight = 500, color = NIGHT_META, most = 1.3f)
        Column(Modifier.padding(top = 16.dp).weight(1f).fillMaxWidth().verticalScroll(st.scroll("update")), Arrangement.spacedBy(12.dp)) {
            for (line in notesLines(next.notes).ifEmpty { listOf("Small fixes.") }) if (line.startsWith("• ")) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 10.dp).size(6.dp).background(Color(0xFFFFD9A0), CircleShape)); T(line.drop(2), 17f, 26f, Modifier.weight(1f), weight = 500, most = 1.6f)
            } else T(line, 17f, 26f, Modifier.padding(top = 4.dp), color = NIGHT_META, most = 1.6f)
            Box(Modifier.height(12.dp))
        }
        updates.line?.let { T(it, 16f, 24f, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = 500, color = Color(0xFFFFD9A0), most = 1.4f) }
        if (updates.percent >= 0) Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = .2f), RoundedCornerShape(3.dp))) { Box(Modifier.fillMaxWidth(updates.percent / 100f).height(6.dp).background(Color.White, RoundedCornerShape(3.dp))) }
    } }
}

/** Finds, downloads, checks and opens the next Rosit. It keeps going while other screens are open. */
@Stable class Updates(private val scope: CoroutineScope) {
    var offer by mutableStateOf<Upgrade?>(null)
    var line by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    var percent by mutableIntStateOf(-1); private set
    private var ready by mutableStateOf(false)
    val button get() = when { busy && percent >= 0 -> "Downloading, $percent%"; busy -> "Looking"; ready -> "Install it"; offer != null -> "Download"; else -> "Check for updates" }
    private fun work(failed: String, run: suspend () -> Unit) { if (busy) return; busy = true; percent = -1; scope.launch { try { run() } catch (e: CancellationException) { throw e } catch (e: UpgradeProblem) { ready = false; line = e.message } catch (_: Exception) { ready = false; line = failed } finally { busy = false; percent = -1 } } }
    fun press(context: Context) {
        val app = context.applicationContext; val code = BuildConfig.VERSION_CODE.toLong(); val file = upgradeFile(app); val next = offer
        if (next == null) { line = null; work("GitHub could not be reached. Check your connection, then try again.") {
            val found = withContext(Dispatchers.IO) { fetchUpgrade().getOrThrow() }
            if (!isNewer(found, code, BuildConfig.VERSION_NAME)) line = "You have the newest Rosit." else if (BuildConfig.DEBUG) line = "${found.version} is out. This is a test copy, so it stays as it is."
            else offer = found
        }; return }
        work("The update could not be checked, so nothing was installed. Try again.") {
            if (!ready) { if (next.checksumUrl == null) throw UpgradeProblem.ChecksumUnavailable; percent = 0; withContext(Dispatchers.IO) { download(next, file) { p -> withContext(Dispatchers.Main) { percent = p } } } }
            when (val verdict = withContext(Dispatchers.IO) { apkVerdict(app, file, code) }) {
                is ApkVerdict.Refused -> throw verdict.problem
                ApkVerdict.Ready -> { ready = true
                    if (!canInstall(context)) { line = "Allow installs from Rosit, come back, then tap Install."; openInstallSettings(context) } else { line = "Checked and signed. Your memories stay where they are."; if (!openInstaller(context, file)) throw UpgradeProblem.InstallerUnavailable } }
            }
        }
    }
}

/* ---------- pages on the night sheet ---------- */
@Composable internal fun Sheet(
    st: Stage, name: String, title: String, top: Float = 138f, back: () -> Unit,
    headerAction: (@Composable () -> Unit)? = null, content: @Composable (Float) -> Unit,
) {
    val on = { s: Stage -> s.s == name }; val keys = WindowInsets.ime.getBottom(LocalDensity.current) / st.density
    Kid(st, "$name-top", 0, on = on) {
        Round(Icon.Back, "Back", 16f, onClick = back)
        T(title, 24f, 48f, Modifier.at(80f, 50f).width(if (headerAction == null) 286.dp else 236.dp),
            track = -.02f, lines = 1, most = 1.1f)
        headerAction?.invoke()
    }
    Kid(st, "$name-body", 1, Modifier.at(0f, top).box(390f, max(120f, st.h + st.foot - top - keys)), on = on) { content(top) }
}

internal data class MemoryFilters(
    val photos: Boolean = false, val voice: Boolean = false, val writing: Boolean = false,
    val unfiled: Boolean = false, val bucket: String? = null, val month: java.time.YearMonth? = null,
    val videos: Boolean = false,
) {
    fun accepts(m: Mem) = (!photos || m.photos.isNotEmpty()) && (!videos || m.videos.isNotEmpty()) && (!voice || m.voice != null) &&
        (!writing || m.letter.isNotBlank() || m.ps.isNotBlank()) && (!unfiled || m.buckets.isEmpty()) &&
        (bucket == null || m.buckets.any { it.id == bucket }) &&
        (month == null || java.time.YearMonth.from(m.at) == month)
}

/** Drafts, search and the bin: photos travel into these rows like everywhere else. */
@Composable fun ListPages(f: Flow) {
    val st = f.st; val a = f.a; val lib = a.library; val context = LocalContext.current
    @Composable fun Rows(name: String, n: Int, top: Float, empty: String, row: @Composable (Int) -> Unit) = Box(Modifier.fillMaxSize().verticalScroll(st.scroll(name))) { Box(Modifier.width(390.dp).height((st.rowTop(name) - top + 76 * n + 60 + st.foot).dp)) {
        if (n == 0) T(empty, 22f, 30f, Modifier.at(36f, st.rowTop(name) - top + 6).width(318.dp), color = DIM, track = -.015f)
        for (i in 0 until n) Box(Modifier.at(28f, st.rowTop(name) - top + 76 * i - 4).box(334f, 68f)) { row(i) }
    } }
    Sheet(st, "drafts", "Drafts", back = { a.back() }) { top -> Rows("drafts", lib.drafts.size, top, "Whatever you leave unfinished waits here.") { i -> val d = lib.drafts[i]
        val title = d.draft.title ?: d.draft.story?.lineSequence()?.firstOrNull() ?: d.draft.transcript?.let(::plainTitle)?.ifBlank { null } ?: "Not named yet"
        val state = when (d.job?.state) { LetterJobs.WORKING -> "Writing your letter…"
            LetterJobs.READY -> "Ready to read"
            LetterJobs.FAILED -> "Writing stopped. Open to review."
            else -> whenText(java.time.Instant.ofEpochMilli(d.updatedAt).atZone(java.time.ZoneId.systemDefault())) }
        Tap(null, { f.open(d.draft.id) }, Modifier.box(280f, 68f), RoundedCornerShape(20.dp), align = Alignment.CenterStart) { Column(Modifier.padding(start = 74.dp)) { T(title, 18f, 24f, lines = 1, most = 1.2f); T(state, 15f, 20f, color = NIGHT_META, lines = 1, most = 1.2f) } }
        Tap("Remove this draft", { a.dropDraft(d) }, Modifier.at(284f, 10f).box(48f, 48f)) { Glyph(Icon.Trash, 22f, NIGHT_META) }
    } }
    var sure by remember(st.s) { mutableStateOf<String?>(null) }
    Sheet(st, "bin", "Bin", back = { a.back() }) { top -> Rows("bin", lib.trash.size, top, "The bin is empty.") { i -> val m = lib.trash[i]
        val asks = sure == m.id
        Tap("Put back ${m.title}", { if (asks) sure = null else a.restore(m) }, Modifier.box(230f, 68f), RoundedCornerShape(20.dp), align = Alignment.TopStart) { T(if (asks) "Gone for good?" else "Put back. ${daysLeft(m.record.trashedAt ?: 0, V2Store.binSince(context)).let { if (it == 1) "1 day left" else "$it days left" }}", 15f, 20f, Modifier.padding(start = 74.dp, top = 38.dp), color = NIGHT_META, lines = 1, most = 1.15f) }
        if (asks) Tap("Delete ${m.title} for good", { sure = null; a.erase(m) }, Modifier.at(244f, 20f).height(48.dp), RoundedCornerShape(24.dp), Color.White) { T("Delete", 16f, 22f, Modifier.padding(horizontal = 16.dp), color = NIGHT_INK, lines = 1, most = 1.1f) }
        else Tap("Delete for good", { sure = m.id }, Modifier.at(284f, 10f).box(48f, 48f)) { Glyph(Icon.Trash, 22f, NIGHT_META) }
    } }
    var query by remember { mutableStateOf("") }; var close by remember { mutableStateOf(emptySet<String>()) }; var looking by remember { mutableStateOf(false) }
    // A conversation chooses from the same page. It starts with nothing asked for, and leaves nothing behind.
    val choosing = held(st.s == "search", a.route == CHOOSE)
    val sense = com.peterish8.rosit.features.meaning.Sense.of(context)
    var filters by remember { mutableStateOf(MemoryFilters()) }
    val months = remember(lib.memories) { lib.memories.map { java.time.YearMonth.from(it.at) }.distinct().sortedDescending() }
    LaunchedEffect(a.route == CHOOSE) { query = ""; filters = MemoryFilters() }
    LaunchedEffect(query, filters) { st.scroll("search").scrollTo(0) }
    LaunchedEffect(query, filters, st.s == "search", lib.memories, sense.learned) {
        if (st.s != "search") return@LaunchedEffect
        val words = query.trim()
        close = emptySet()
        if (words.isEmpty()) {
            st.found = if (filters == MemoryFilters()) lib.memories.take(40) else lib.memories.filter(filters::accepts)
            return@LaunchedEffect
        }
        delay(160)
        val matches = try { a.find(words) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        st.found = (matches + lib.memories.filter {
            it.title.contains(words, true) || it.letter.contains(words, true) || it.ps.contains(words, true)
        }).distinctBy { it.id }.filter(filters::accepts)
        if (sense.ready && words.length > 2) {
            looking = true
            try {
                delay(220)
                val exact = st.found.mapTo(hashSetOf()) { it.id }
                val more = a.near(words).filter { it.id !in exact && filters.accepts(it) }
                close = more.map { it.id }.toSet()
                st.found = st.found + more
            } finally { looking = false }
        }
    }
    Kid(st, "search-filters", 1, Modifier.at(36f, 200f).width(318.dp), on = { it.s == "search" }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable fun chip(label: String, active: Boolean, action: () -> Unit) {
                Tap(null, action, Modifier.height(48.dp), RoundedCornerShape(24.dp),
                    Color.White.copy(alpha = if (active) .28f else .09f), chosen = active) {
                    T(label, 15f, 20f, Modifier.padding(horizontal = 14.dp), lines = 1, most = 1.2f)
                }
            }
            chip("All", filters == MemoryFilters()) { filters = MemoryFilters() }
            chip("Photos", filters.photos) { filters = filters.copy(photos = !filters.photos) }
            chip("Videos", filters.videos) { filters = filters.copy(videos = !filters.videos) }
            chip("Voice", filters.voice) { filters = filters.copy(voice = !filters.voice) }
            chip("Writing", filters.writing) { filters = filters.copy(writing = !filters.writing) }
            chip("Unfiled", filters.unfiled) { filters = filters.copy(unfiled = !filters.unfiled, bucket = null) }
            lib.buckets.forEach { b ->
                chip(b.name, filters.bucket == b.id) {
                    filters = filters.copy(bucket = b.id.takeUnless { filters.bucket == it }, unfiled = false)
                }
            }
            months.forEach { month ->
                chip(month.format(day("MMM yyyy")), filters.month == month) {
                    filters = filters.copy(month = month.takeUnless { filters.month == it })
                }
            }
        }
    }
    val empty = when {
        filters != MemoryFilters() -> "No matches. Tap All to clear the filters."
        query.isBlank() -> "Nothing kept yet."
        else -> "Nothing with those words."
    }
    Sheet(st, "search", if (choosing) "Choose a memory" else "Search", 254f, { a.back() }) { top -> Rows("search", st.found.size, top, empty) { i -> val m = st.found[i]
        Tap("${m.title}, ${whenText(m.at)}", { if (choosing) st.choosing(m) else a.go("memory/${m.id}") }, Modifier.box(334f, 68f), RoundedCornerShape(20.dp), align = Alignment.TopStart) { T((if (m.id in close) "Close in meaning. " else "") + whenText(m.at), 15f, 20f, Modifier.padding(start = 74.dp, top = 38.dp), color = NIGHT_META, lines = 1, most = 1.15f) } } }
    Kid(st, "search-field", 1, Modifier.at(36f, 140f).box(318f, 52f), on = { it.s == "search" }) { Row(Modifier.fillMaxSize().background(Color.White.copy(alpha = .1f), RoundedCornerShape(26.dp)).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.graphicsLayer { if (looking && !st.still) { st.m.beat; alpha = .62f + .38f * wave(st.m.t, 5.0) } }) { Glyph(Icon.Search, 20f, NIGHT_META) }; Write(query, { query = it.take(80) }, "A word you remember", Modifier.weight(1f), 18f, 26f, single = true); if (query.isNotEmpty()) Tap("Clear", { query = "" }, Modifier.size(48.dp)) { Glyph(Icon.Close, 18f, NIGHT_META) } } }
}

@Composable fun EditPage(f: Flow, save: (() -> Unit) -> Unit) {
    val st = f.st; val a = f.a; val m = held(st.s == "edit", st.mem(st.id)); val sentence = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    var title by remember(m?.id) { mutableStateOf(m?.title.orEmpty()) }; var letter by remember(m?.id) { mutableStateOf(m?.letter.orEmpty()) }; var ps by remember(m?.id) { mutableStateOf(m?.ps.orEmpty()) }; var later by remember(m?.id, st.s == "edit") { mutableStateOf(false) }
    save { if (m != null) a.edit(m, title, letter, ps) { if (a.route == "edit/${m.id}") a.back() } }
    val keys = WindowInsets.ime.getBottom(LocalDensity.current) / st.density
    val changed = m != null && (title != m.title || letter != m.letter || ps != m.ps)
    fun leave() { val t = title; val l = letter; val p = ps; a.back(); if (changed) a.say("Left as it was", "Keep the change") { a.edit(m!!, t, l, p) { } } }
    BackHandler(st.s == "edit" && changed) { leave() }
    Sheet(st, "edit", "Change it", back = ::leave) { top -> Column(Modifier.padding(horizontal = 36.dp)) {
        Write(title, { title = it.replace("\n", " ").take(120) }, "Give it a name", Modifier.fillMaxWidth(), fits(title), 42f, 600, single = true, track = -.02f, options = sentence)
        Turn(later, st.still) { on ->
        Write(if (on) ps else letter, { if (on) ps = it else letter = it }, if (on) "P.S. What came to you later" else "Dear Diary,", Modifier.padding(top = 10.dp).width(318.dp).height(max(90f, if (keys > 0) st.h + st.foot - keys - top - 70 else 520f + st.dy - 60).dp), options = sentence) }
    } }
    Kid(st, "e-low", 3, Modifier.at(20f, 676f + st.dy), on = { it.s == "edit" && keys == 0f && m != null }) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tap(null, { a.go("file/${m!!.id}") }, Modifier.at(16f, 0f).height(48.dp), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f)) { Row(Modifier.padding(start = 18.dp, end = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(m?.buckets?.firstOrNull()?.name?.take(20)?.let { if (m.buckets.size > 1) "$it, +${m.buckets.size - 1}" else it } ?: "No bucket", 17f, 24f, lines = 1, most = 1.2f); Glyph(Icon.Down, 20f) } } } }
    Kid(st, "e-bin", 4, Modifier.at(28f, 744f + st.dy), on = { it.s == "edit" && m != null }) { Tap(null, { st.sure = true }, Modifier.box(116f, 60f), RoundedCornerShape(30.dp)) { T("Delete", 18f, 26f, lines = 1, most = 1f) } }
    Kid(st, "e-ps", 3, Modifier.at(250f, 676f + st.dy), on = { it.s == "edit" && keys == 0f && m != null }) { Tap(null, { later = !later }, Modifier.box(104f, 48f), RoundedCornerShape(24.dp), Color.White.copy(alpha = if (later) .24f else .12f), chosen = later) { T(if (later) "The letter" else if (ps.isBlank()) "Add P.S." else "P.S.", 17f, 24f, lines = 1, most = 1.1f) } }
}

/** Making a bucket, changing one, and joining two. Nothing here can touch a memory: only where it is kept. */
@Composable fun BucketPages(f: Flow, save: (() -> Unit) -> Unit) {
    val st = f.st; val a = f.a; val sentence = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Done)
    val here = st.s in setOf("bucketedit", "join"); val b = held(here, a.library.buckets.firstOrNull { it.id == st.id })
    var fresh by remember(st.s == "bucketnew") { mutableStateOf("") }; val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    var name by remember(b?.id, st.s == "bucketedit") { mutableStateOf(b?.name.orEmpty()) }
    fun make() = a.newBucket(fresh) { if (a.route == "bucketnew") a.back() }
    fun rename() { if (b != null) a.renameBucket(b, name) { if (a.route == "bucketedit/${b.id}") a.back() } }
    if (st.s == "bucketnew") save { make() } else if (st.s == "bucketedit") save { rename() }
    LaunchedEffect(here, b == null, a.library.loaded) { if (here && b == null && a.library.loaded) a.tab("buckets") }
    LaunchedEffect(st.s) { if (st.s == "bucketnew") { delay((350 / st.m.pace).toLong()); runCatching { focus.requestFocus() } } }
    Sheet(st, "bucketnew", "New bucket", back = { a.back() }) { Column(Modifier.padding(horizontal = 36.dp)) {
        Write(fresh, { fresh = it.replace("\n", " ").take(40) }, "Name it", Modifier.padding(top = 10.dp).fillMaxWidth().focusRequester(focus), 33f, 42f, 600, single = true, track = -.02f, options = sentence, actions = KeyboardActions(onDone = { make() }))
        val wrong = fresh.takeIf(String::isNotBlank)?.let { a.nameProblem(it) }
        T(wrong ?: "A place for memories that belong together.", 16f, 24f, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = 500, color = if (wrong != null) Color(0xFFFFC98A) else NIGHT_META, most = 1.6f)
    } }
    Sheet(st, "bucketedit", "Change this bucket", back = { a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("bucketedit")).padding(horizontal = 36.dp)) { if (b != null) {
        Write(name, { name = it.replace("\n", " ").take(40) }, "Give it a name", Modifier.padding(top = 10.dp).fillMaxWidth(), fits(name), 42f, 600, single = true, track = -.02f, options = sentence, actions = KeyboardActions(onDone = { rename() }))
        val wrong = if (name.isBlank()) "It needs a name." else a.nameProblem(name, b.id)
        T(wrong ?: st.of(b.id).size.let { if (it == 1) "One memory is in it." else "${number(it).replaceFirstChar(Char::uppercase)} memories are in it." }, 16f, 24f, Modifier.padding(top = 6.dp, bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = 500, color = if (wrong != null) Color(0xFFFFC98A) else NIGHT_META, most = 1.6f)
        Entry("Keep it at the top", switch = b.pinned, ink = NIGHT_INK) { a.pinBucket(b) }
        if (st.of(b.id).any { it.photos.isNotEmpty() }) Entry("Choose its cover") { a.back(); if (a.route == "bucket/${b.id}") { st.selecting = true; a.say("Tap one memory, then Cover") } }
        if (a.library.buckets.size > 1) Entry("Join it with another bucket") { a.go("join/${b.id}") }
        T("Deleting a bucket never deletes its memories.", 16f, 24f, Modifier.padding(top = 14.dp, bottom = (150 + st.foot).dp), weight = 500, color = NIGHT_META, most = 1.6f)
    } } }
    Kid(st, "be-del", 4, Modifier.at(28f, 744f + st.dy), on = { it.s == "bucketedit" && b != null }) { Tap("Delete this bucket", { a.removeBucket(b!!); a.tab("buckets") }, Modifier.box(116f, 60f), RoundedCornerShape(30.dp)) { T("Delete", 18f, 26f, lines = 1, most = 1f) } }
    Sheet(st, "join", "Join with", back = { a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("join")).padding(horizontal = 36.dp)) { if (b != null) {
        T("Everything in ${b.name} moves into the bucket you tap.", 16f, 24f, Modifier.padding(vertical = 10.dp), weight = 500, color = NIGHT_META, most = 1.6f)
        a.library.buckets.filter { it.id != b.id }.forEach { other -> Entry(other.name, "${st.of(other.id).size}") { a.removeBucket(b, other); a.tab("buckets"); a.go("bucket/${other.id}") } }
        Box(Modifier.height((60 + st.foot).dp))
    } } }
}

/** Where the words go. Everything on the phone first; anything online only when it has been switched on here. */
@Composable fun WordsPage(f: Flow, prefs: V2Prefs) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val scope = rememberCoroutineScope()
    Sheet(st, "words", "How letters are written", back = { a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("words")).padding(horizontal = 36.dp)) {
        @Composable fun Say(text: String) = T(text, 16f, 24f, Modifier.padding(bottom = 14.dp), weight = 500, color = NIGHT_META, most = 1.6f)
        var speech by remember { mutableStateOf(Hearing.State.Checking) }; var got by remember { mutableStateOf("") }
        LaunchedEffect(st.s) { if (st.s == "words") speech = Hearing.phone.state() }
        fun name(state: String) = when (state) { "Checking" -> "Looking"; "Missing" -> "Not on this phone"; "CanDownload" -> "Download"; "Downloading" -> "On its way"; else -> "Ready" }
        Box(Modifier.height(8.dp))
        Entry("Hearing you", got.ifEmpty { name(speech.name) }, arrow = false, enabled = speech == Hearing.State.CanDownload) { scope.launch { speech = Hearing.State.Downloading; try { Hearing.phone.download().collect { got = if (it < 0f) "" else "${(it * 100).toInt()}%" } } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("The download stopped. Try again.") } finally { got = "" }; speech = Hearing.phone.state() } }
        Say("Turns your voice into words on this phone. Without it your voice is still kept.")
        var model by remember { mutableStateOf(PhoneModel.State.Checking) }; var part by remember { mutableStateOf("") }
        LaunchedEffect(st.s) { if (st.s == "words") model = PhoneModel.state() }
        Entry("Writing on this phone", part.ifEmpty { name(model.name) }, arrow = false, enabled = model == PhoneModel.State.CanDownload) { scope.launch { model = PhoneModel.State.Downloading; try { PhoneModel.download().collect { part = "${(it * 100).toInt()}%" } } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("The download stopped. Try again.") } finally { part = "" }; model = PhoneModel.state() } }
        Say("Only some phones can. When none of these can write, the letter is your own words, tidied.")
        var signing by remember { mutableStateOf(false) }; val signed = remember(st.s, signing) { SharedAccount(context).currentUser != null }
        if (signing) com.peterish8.rosit.features.sharing.SharedAccountDialog {
            // Signing in was asked for by tapping the switch, so it comes on without a second tap.
            signing = false; if (SharedAccount(context).currentUser != null) V2Store.update(context) { it.copy(online = true) }
        }
        Entry("Write and restyle online", switch = prefs.online, ink = NIGHT_INK) { if (!prefs.online && !signed) signing = true else V2Store.update(context) { it.copy(online = !it.online, helpers = if (it.online) false else it.helpers) } }
        Say("A new letter is written on this phone where it can be. Restyling is done online. Sends only the words of that letter to Cloudflare. Never your photos or your voice. Nothing is stored there.")
        Entry("Let others help if that fails", switch = prefs.helpers, ink = NIGHT_INK, enabled = prefs.online) { V2Store.update(context) { it.copy(helpers = !it.helpers) } }
        Say("The same words may then go to Groq, or to a model through OpenRouter.")
        Box(Modifier.height((40 + st.foot).dp))
    } }
}

@Composable fun BackupPage(f: Flow) {
    val st = f.st; val a = f.a; val context = LocalContext.current; val scope = rememberCoroutineScope()
    var password by remember(st.s) { mutableStateOf("") }; var busy by remember { mutableStateOf("") }
    var checked by remember(st.s) { mutableStateOf<EncryptedBackup.Contents?>(null) }
    fun transfer(uri: android.net.Uri?, restore: Boolean, preview: Boolean = false) {
        if (uri == null || busy.isNotEmpty()) return
        checked = null
        busy = if (preview) "Checking the backup…" else if (restore) "Bringing your memories back…" else "Packing your memories…"; val key = password.toCharArray(); password = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val pack = EncryptedBackup(context, RositData.database(context)); val file = File.createTempFile("archive", ".rosit", context.cacheDir)
                    try {
                        if (restore) {
                            checkNotNull(context.contentResolver.openInputStream(uri)).use { input -> file.outputStream().use { input.copyTo(it) } }
                            if (preview) {
                                val result = pack.preview(file, key)
                                withContext(Dispatchers.Main) { if (st.s == "backup") checked = result }
                            } else pack.restore(file, key, RestoreMode.ADDITIVE)
                        }
                        else { pack.export(file, key); checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out -> file.inputStream().use { it.copyTo(out) } } }
                    } finally { file.discard() }
                }
                if (preview) return@launch
                if (restore) a.reloadAll() else a.reload(); if (restore) LibraryFolderBackup.schedule(context); a.say(if (restore) "Your memories are back" else "The backup is saved")
            } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("That did not work. Check the password, the file and the free space.") } finally { key.fill(' '); busy = "" }
        }
    }
    var folder by remember(st.s, busy) { mutableStateOf(LibraryFolderBackup.hasFolder(context)) }
    /** What a new folder already holds is added first and nothing is removed. From then on Rosit keeps copies there. */
    fun keepIn(tree: android.net.Uri?) {
        if (tree == null || busy.isNotEmpty()) return
        val key = password.toCharArray(); password = ""; busy = "Opening the folder…"
        scope.launch {
            try {
                context.contentResolver.takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val holds = withContext(Dispatchers.IO) { LibraryFolderBackup.containsRecoveryCopy(context, tree) }; val mine = LibraryFolderBackup.isOurs(context, tree)
                if (holds && !mine) { busy = "Bringing your memories back…"; LibraryFolderBackup.restore(context, tree, key); a.reloadAll(); a.say("Your memories are back") }
                else { busy = "Making a copy…"; LibraryFolderBackup.configure(context, tree, key); a.say("Rosit now keeps a copy in that folder") }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("That did not work. Check the password, the folder and the free space.") } finally { key.fill(' '); busy = "" }
        }
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { keepIn(it) }
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { transfer(it, false) }
    val verify = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it, true, preview = true) }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it, true) }
    BackHandler(busy.isNotEmpty()) { }
    Sheet(st, "backup", "Backup and restore", back = { if (busy.isEmpty()) a.back() }) { Column(Modifier.fillMaxSize().verticalScroll(st.scroll("backup")).padding(horizontal = 36.dp)) {
        val memories = a.library.memories
        val summary = remember(memories) {
            val photos = memories.sumOf { it.photos.size }
            val recordings = memories.count { it.voice != null }
            val clips = memories.sumOf { it.videos.size }
            val bytes = memories.flatMap { it.record.assets }.distinctBy { it.id }.sumOf { it.byteCount }
            "${memories.size} memories, $photos photos, ${if (clips == 0) "" else "$clips videos, "}$recordings recordings. Media uses ${android.text.format.Formatter.formatFileSize(context, bytes)}."
        }
        T(summary, 16f, 24f, Modifier.padding(top = 8.dp), color = NIGHT_META)
        T(quiet("One locked file with everything in it. *Restoring adds to what is here and removes nothing.*"), 22f, 30f, Modifier.padding(top = 10.dp), track = -.015f)
        if (busy.isNotEmpty()) T(busy, 18f, 26f, Modifier.padding(top = 28.dp).semantics { liveRegion = LiveRegionMode.Polite }) else {
            Box(Modifier.padding(top = 24.dp).fillMaxWidth().background(Color.White.copy(alpha = .1f), RoundedCornerShape(26.dp)).padding(horizontal = 20.dp, vertical = 13.dp)) { Write(password, { password = it }, "A password for the file", Modifier.fillMaxWidth(), 18f, 26f, single = true, secret = true, options = KeyboardOptions(keyboardType = KeyboardType.Password)) }
            val left = 10 - password.length
            T(if (left > 0) "At least ten characters. Without it nobody can open the file, not even you." else "Keep it somewhere safe. Nobody can open the file without it.", 16f, 24f, Modifier.padding(top = 10.dp, bottom = 14.dp), weight = 500, color = NIGHT_META, most = 1.5f)
            checked?.let {
                T("Backup checked. ${it.memories} memories, ${it.drafts} drafts, ${it.books} books. Nothing was restored.",
                    16f, 24f, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Entry("Check a backup", enabled = left <= 0) { verify.launch(arrayOf("*/*")) }
            Entry("Save a backup", enabled = left <= 0) { write.launch("Rosit.rosit") }; Entry("Restore from a backup", enabled = left <= 0) { read.launch(arrayOf("*/*")) }
            T("A folder that stays up to date", 18f, 26f, Modifier.padding(top = 26.dp))
            T(if (folder) LibraryFolderBackup.status(context) + "." else "Make a folder and let Rosit use it. Photos, voices, letters and buckets are copied there, locked with this password. If you install Rosit again, choose the same folder and type the same password.", 16f, 24f, Modifier.padding(top = 6.dp, bottom = 6.dp), weight = 500, color = NIGHT_META, most = 1.5f)
            Entry(if (folder) "Choose the folder again" else "Choose a folder", enabled = left <= 0) { tree.launch(null) }
            if (folder) Entry("Stop keeping copies", arrow = false) { LibraryFolderBackup.stop(context); folder = false; a.say("Stopped. The copies already in the folder stay there.") }
            Box(Modifier.height((40 + st.foot).dp))
        }
    } }
}

/** Nothing happens for a tap: it opens after being held for five seconds, so it is not found by accident. */
@Composable private fun Held(label: String, open: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val now = rememberUpdatedState(open); val buzz = LocalHapticFeedback.current
    Box(modifier.pointerInput(Unit) { detectTapGestures(onPress = {
        // The wait ends early when the finger lifts or the page scrolls.
        if (withTimeoutOrNull(5000) { tryAwaitRelease() } == null) { buzz.performHapticFeedback(HapticFeedbackType.LongPress); now.value() }
    }) }.semantics { contentDescription = label; onLongClick("Open") { now.value(); true } }, Alignment.Center) { content() }
}
