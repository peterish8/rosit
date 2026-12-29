package com.peterish8.rosit.v2

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

private const val SHORT_DATE = "d MMMM"

private val SMALL = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty")
fun number(n: Int) = SMALL.getOrNull(n) ?: "$n"
/** Who was there, by name. Rosit does not know if they are family, friends or strangers, so past two it only counts the others. */
internal fun company(names: List<String>): Pair<String, String?> = names.first() to when (names.size) { 1 -> null; 2 -> names[1]; else -> "${names.size - 1} others" }
private fun count(n: Int) = if (n == 1) "1 memory" else "$n memories"
private fun String.short(n: Int) = if (length <= n) this else take(n).substringBeforeLast(' ').trimEnd(',', '.', ' ') + "…"
internal val LIFT = Shadow(Color.Black.copy(alpha = .6f), Offset(0f, 1f), 8f)
/** What a screen last showed, so it keeps its words while it leaves. */
@Composable fun <V> held(live: Boolean, now: V): V { val kept = remember { arrayOfNulls<Any>(1).also { it[0] = now } }; if (live) kept[0] = now; @Suppress("UNCHECKED_CAST") return kept[0] as V }

/* ---------- home ---------- */
private const val PILL = "photo"
@Composable fun Home(f: Flow, today: LocalDate) {
    val st = f.st; val a = f.a; val on = { s: Stage -> s.s == "home" }; val lib = a.library
    Kid(st, "h-date", 0, Modifier.at(24f, 50f), on = on) {
        T(AnnotatedString.Builder().apply { append(today.format(day("EEEE"))); pushStyle(SpanStyle(DIM, fontWeight = FontWeight(500))); append(today.format(day(" d MMMM"))); pop() }.toAnnotatedString(), 18f, 48f, most = 1.1f)
    }
    Kid(st, "h-top", 1, on = on) { Round(Icon.Phone, "Nightly call", 268f) { a.go("nightly") }; Round(Icon.Cog, "Settings", 326f) { a.go("settings") } }
    val top = st.pinned(); val sayTop = st.sayTop()
    /** What is under the panel comes down with it. */
    val follow = Modifier.graphicsLayer { st.m.tick; translationY = st.m["hd"] * density }
    Kid(st, "h-pins", 1, on = { on(it) && it.pinned().isNotEmpty() }) {
        held(top.isNotEmpty(), top).forEachIndexed { n, m -> Tap("Pinned: ${m.title}", { a.go("memory/${m.id}") }, Modifier.at(st.pinAt(n), 102f).box(52f, 52f), RoundedCornerShape(18.dp), hold = { f.pin(m) }, holdLabel = "Take it off the top") { } }
    }
    Kid(st, "h-none", 3, Modifier.at(24f, if (top.isEmpty()) 352f else 388f).width(342.dp), on = { on(it) && it.say != null && it.saying()?.memory?.voice == null }) { T("No voice with this one.", 17f, 24f, color = DIM, lines = 1, most = 1.15f) }
    // Swiped left or right it goes through every memory, one sentence at a time.
    Kid(st, "h-say", 2, Modifier.at(0f, sayTop).box(390f, 212f).pointerInput(st) {
        val speed = VelocityTracker(); var way = 0f
        detectHorizontalDragGestures({ way = 0f; speed.resetTracking() }, { st.sayEnd(speed.calculateVelocity().x) }, { st.sayEnd(0f) }) { c, by -> c.consume(); way += by / density; speed.addPosition(c.uptimeMillis, Offset(way, 0f)); st.sayDrag(by / density) }
    }, on = on) {
        val look = st.saying(); val k = min(LocalText.current, 1.08f)
        val text = AnnotatedString.Builder().apply {
            fun dim(s: String) { pushStyle(SpanStyle(DIM)); append(s); pop() }
            val m = look?.memory
            when {
                m != null -> {
                    val who = m.record.people.map { it.name }
                    if (who.isEmpty()) dim("${look.since}, ") else company(who).let { (first, last) -> dim("${look.since}, you${if (last == null) " and " else ", "}"); append(first); if (last != null) { dim(" and "); append(last) }; append(" ") }
                    if (who.isNotEmpty()) { appendInlineContent(PILL, "photo"); append(" ") }
                    append(m.title.short(if (who.isEmpty()) 44 else 34)); if (who.isEmpty()) { append(" "); appendInlineContent(PILL, "photo") }
                    dim(m.buckets.firstOrNull()?.let { " in ${it.name.short(16)}." } ?: if (m.title.last() in ".!?…") "" else ".")
                }
                lib.problem != null && lib.memories.isEmpty() -> { append("Your library did not open. "); dim("Nothing in it was changed.") }
                !lib.loaded -> Unit
                lib.memories.isEmpty() -> { dim("Nothing here yet. "); append("Add a photo, talk or write. "); dim("Rosit writes the letter.") }
                else -> { append("How was today? "); dim("Tell it while the light is still on.") }
            }
        }.toAnnotatedString()
        SideEffect { if (look == null) st.pill = null }
        val open = look?.memory
        androidx.compose.runtime.key(open?.id) { BasicText(text, Modifier.padding(start = 24.dp).width(346.dp).graphicsLayer { st.m.tick; if (st.s == "home") { val x = st.m["dx"]; translationX = x * density; alpha = (1 - abs(x) / 130f).coerceIn(0f, 1f) } }.then(if (open != null) Modifier.clip(RoundedCornerShape(20.dp)).combinedClickable(enabled = LocalLive.current, onLongClickLabel = if (open.id in st.pins) "Take it off the top" else "Pin to the top of Home", onLongClick = { f.pin(open) }) { a.go("memory/${open.id}") } else Modifier).semantics { if (open != null) { contentDescription = "${look.since}. ${open.title}"; if (lib.rotation.size > 1) customActions = listOf(CustomAccessibilityAction("An older memory") { st.sayNext(1); true }, CustomAccessibilityAction("A newer memory") { st.sayNext(-1); true }) } },
            style(35f * k, 43f * k, track = -.025f), onTextLayout = { l -> l.placeholderRects.firstOrNull()?.let { r -> val d = st.density; st.pill = Pose(24 + r.left / d, r.top / d + (r.height / d - 36) / 2, 58f, 36f, 18f) } }, maxLines = 5,
            inlineContent = mapOf(PILL to InlineTextContent(Placeholder(58.sp, 40.sp, PlaceholderVerticalAlign.TextCenter)) { })) }
    }
    Kid(st, "h-retry", 3, Modifier.at(24f, 340f), on = { on(it) && it.lib.problem != null }) { Pill("Try again") { a.reload() } }
    Kid(st, "h-lately", 3, Modifier.at(24f, 454f).box(350f, 48f), on = on) {
        if (lib.memories.isNotEmpty()) Box(follow.at(155f, -8f).box(40f, 5f).background(Color.White.copy(alpha = .28f), CircleShape))
        Row(follow.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (lib.memories.isEmpty()) T("Welcome", 18f, 24f, Modifier.weight(1f), most = 1.2f)
            else Box(Modifier.weight(1f)) { Tap("Lately. See all memories", { a.go("all") }, Modifier.height(48.dp), RoundedCornerShape(16.dp)) { Row(Modifier.padding(end = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { T("Lately", 18f, 24f, most = 1.2f); Glyph(Icon.Down, 20f, META) } } }
            Tap("Today’s journal", { a.go("journal/$today") }, Modifier.height(48.dp), RoundedCornerShape(24.dp)) {
                Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Glyph(Icon.Pen, 17f)
                    T("Journal", 16f, 22f, most = 1.1f)
                }
            }
            if (lib.drafts.isNotEmpty()) {
                val count = lib.drafts.size
                Tap("Drafts, $count", { a.go("drafts") }, Modifier.size(48.dp)) {
                    Canvas(Modifier.size(40.dp)) {
                        drawCircle(Brush.linearGradient(listOf(Color(0x35FFE4D8), Color(0x22EAA2A7))))
                        val grain = kotlin.random.Random(31)
                        repeat(165) {
                            val point = androidx.compose.ui.geometry.Offset(grain.nextFloat() * size.width, grain.nextFloat() * size.height)
                            if ((point - center).getDistance() < size.width * .47f)
                                drawCircle(if (it % 2 == 0) Color.White.copy(.12f) else Color(0x220E0810), .52.dp.toPx(), point)
                        }
                        drawCircle(Color.White.copy(.22f), size.width * .435f,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))))
                    }
                    T(count.toString(), if (count < 100) 17f else 12f, 22f, color = Color(0xFFF4DFDB), lines = 1, most = 1.15f)
                }
            }
            if (lib.memories.isNotEmpty()) Tap("Search", { a.go("search") }, Modifier.size(48.dp)) { Glyph(Icon.Search) }
        }
    }
    Kid(st, "h-rows", 4, on = on) {
        val rows = st.lately()
        Box(Modifier.at(0f, st.recentTop).then(follow).width(390.dp).height(st.recentHeight.dp).verticalScroll(st.scroll("home"))) {
            Column(Modifier.width(390.dp).height((68f * rows.size.coerceAtLeast(1)).dp)) {
                rows.forEach { m -> Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(68.dp), RoundedCornerShape(22.dp), hold = { f.pin(m) }, holdLabel = "Pin to the top of Home") {
                    T(whenText(m.at), 15f, 20f, Modifier.align(Alignment.TopStart).padding(start = 74.dp, top = 41.dp), 500, META, lines = 1, most = 1.15f) } }
            }
        }
        if (lib.loaded && lib.memories.isEmpty() && lib.problem == null) Column(Modifier.at(24f, 500f).width(342.dp)) {
            Entry("Bring back a backup") { a.go("backup") }; Entry("Put a lock on Rosit") { a.go("opening") }
        }
    }
}

/** Goes into a held date with the other dates. [x] and [y] are its middle, in design units. */
private fun Modifier.falls(st: Stage, x: Float, y: Float): Modifier { val at = FloatArray(4); return graphicsLayer { st.m.tick; st.drawn(x, y, at); translationX = (at[0] - x) * density; translationY = (at[1] - y) * density; scaleX = at[2]; scaleY = at[2]; alpha = if (st.gone) 0f else at[3] } }
/** Held long enough, a date takes in the other dates and opens into one box where they were: its name, the way back, and adding to it. */
@Composable private fun AddBox(f: Flow, today: LocalDate) {
    val st = f.st; val m = st.m; val inside = { s: Stage -> s.s == "days" && s.adding != null }; val to = held(st.adding != null, st.adding); val tall = 304f + st.dy
    if (inside(st)) Box(Modifier.at(0f, 180f).box(390f, tall).pointerInput(Unit) { detectTapGestures { } })
    Kid(st, "d-box", 0, Modifier.fillMaxSize(), on = { inside(it) || it.s == "days" && it.boxed }) { if (to != null) {
        val (cx, cy) = remember(to, st.dy) { st.cell(to) }; fun n() = st.opened()
        Box(Modifier.spot(m, { cx - 24 + (40 - cx) * n() }, { cy - 24 + (204 - cy) * n() }, { 48 + 310 * n() }, { 48 + (tall - 48) * n() }).graphicsLayer { m.tick; alpha = (n() * 6).coerceIn(0f, 1f); clip = true; shape = RoundedCornerShape((24 + 8 * n().coerceAtMost(1f)) * density) }.background(Color.White.copy(alpha = .13f))) {
            androidx.compose.runtime.CompositionLocalProvider(LocalLive provides (st.adding != null)) {
                Box(Modifier.requiredSize(358.dp, tall.dp).graphicsLayer { m.tick; alpha = ((n() - .5f) * 2.2f).coerceIn(0f, 1f) }) {
                    Tap("Add photos to ${to.format(day(SHORT_DATE))}", { f.plus(to) }, Modifier.align(Alignment.Center).offset(y = 16.dp).box(160f, 144f), RoundedCornerShape(32.dp), give = false) {
                        Column(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                            Box(Modifier.size(72.dp).background(Color.White, CircleShape), Alignment.Center) { Glyph(Icon.Plus, 34f, WHITE_INK) }
                            T("Add photos", 18f, 26f, lines = 1, most = 1.2f) } }
                    Tap("Back to the calendar", { st.adding = null }, Modifier.at(8f, 8f).box(48f, 48f)) { Glyph(Icon.Back) }
                    T(to.format(day(if (to.year == today.year) "EEEE d MMMM" else "d MMMM yyyy")), 18f, 26f, Modifier.at(60f, 19f).width(282.dp), lines = 1, most = 1.15f)
                }
            }
        }
    } }
}

/** Everything there is, side by side. The panel of Home has gone down out of the way; pulling down at the top brings it back. */
@Composable fun Wall(f: Flow) {
    val st = f.st; val a = f.a; val on = { s: Stage -> s.s == "all" }; val all = held(st.s == "all", a.library.memories)
    Kid(st, "a-all", 1, Modifier.box(390f, st.h + st.foot), on = on) {
        Box(Modifier.fillMaxSize().graphicsLayer { st.m.tick; translationY = st.m["hd"] * .5f * density }.verticalScroll(st.scroll("all"))) { Box(Modifier.width(390.dp).height(max(st.h, st.wallEnd() + 110).dp)) {
            T(quiet("Everything you kept.\n*${count(all.size)}.*"), 26f, 32f, Modifier.at(76f, 42f).width(290.dp), track = -.025f, align = TextAlign.End, lines = 2, most = 1.05f)
            val wall = st.wall()
            all.forEachIndexed { j, m -> val p = wall.getOrNull(j) ?: return@forEachIndexed; if (!st.near(p[1])) return@forEachIndexed; val kept = m.id in st.pins
                Tap("${m.title}, ${whenText(m.at)}" + (if (m.videos.isNotEmpty()) ", with video" else "") + if (kept) ", pinned" else "", { a.go("memory/${m.id}") }, Modifier.at(p[0], p[1]).box(p[2], p[3]), RoundedCornerShape(26.dp), hold = { f.pin(m) }, holdLabel = if (kept) "Take it off the top" else "Pin to the top of Home") {
                    if (kept) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(30.dp).background(Color.White, CircleShape), Alignment.Center) { Glyph(Icon.Pin, 18f, WHITE_INK) }
                    if (m.videos.isNotEmpty()) VideoBadge(Modifier.align(Alignment.TopStart))
                    Name(m.title) } }
        } }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((150 + st.foot).dp).background(Brush.verticalGradient(0f to Color.Transparent, .55f to Color(0xC0100812), 1f to Color(0xF2100812))))
    }
    Kid(st, "a-back", 0, on = on) { Tap("Back to Home", { f.back() }, Modifier.at(16f, 50f).box(48f, 48f).glass()) { Glyph(Icon.Back) } }
}
/** Marks a picture that has a clip behind it. */
@Composable private fun VideoBadge(modifier: Modifier) = Box(modifier.padding(10.dp).size(30.dp).background(Color(7, 10, 30, 170), CircleShape), Alignment.Center) { Glyph(Icon.Play, 16f) }
@Composable private fun androidx.compose.foundation.layout.BoxScope.Name(text: String) = BasicText(text, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 13.dp), style(16f, 22f).copy(shadow = LIFT), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
/** Dark frost for what floats over photos and dates where there is no single photo to blur. */
private val FROST = Color(34, 38, 74, 236)
private fun Modifier.glass(radius: Float = 24f) = background(FROST, RoundedCornerShape(radius.dp)).border(1.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(radius.dp))

/** On Home a pull down moves the panel away and shows everything; there, the same pull at the top brings Home back. */
@Composable internal fun Modifier.homeDrag(st: Stage): Modifier = pointerInput(st) {
    awaitEachGesture {
        val pass = PointerEventPass.Initial; val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
        if (!st.canPull) return@awaitEachGesture
        if (st.s == "home" && down.position.y / density in st.recentTop..(st.recentTop + st.recentHeight) && st.offset("home") > 0f) return@awaitEachGesture
        val screen = st.s; val velocity = VelocityTracker(); velocity.addPosition(down.uptimeMillis, down.position); var dragging = false; var lastY = down.position.y
        while (true) {
            val point = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: break
            if (!point.pressed || st.s != screen) break
            if (!dragging) {
                val delta = point.position - down.position; val slop = viewConfiguration.touchSlop
                if (abs(delta.x) > slop && abs(delta.x) >= abs(delta.y) || delta.y < -slop) break
                if (delta.y <= slop) continue
                dragging = true
            }
            point.consume(); velocity.addPosition(point.uptimeMillis, point.position)
            st.pull((point.position.y - lastY) / st.density); lastY = point.position.y
        }
        if (dragging && st.s == screen) st.letGo(velocity.calculateVelocity().y / st.density)
    }
}

/* ---------- looking back ---------- */
private fun hue(hour: Int) = Color(when (hour) { in 5..10 -> 0xFFFFC9B0; in 11..15 -> 0xFF9BDCFF; in 16..19 -> 0xFFFF7A55; else -> 0xFF6D9BFF })
@Composable fun LookBack(f: Flow, today: LocalDate) {
    val st = f.st; val a = f.a; val lib = a.library; val both = { s: Stage -> s.s == "days" || s.s == "buckets" }; val days = { s: Stage -> s.s == "days" }
    fun turn(by: Long) { val next = st.month.plusMonths(by); if (next > YearMonth.from(today)) return; st.month = next; st.day = st.inMonth().firstOrNull()?.day; st.nth = 0; st.picked = false; st.adding = null }
    Kid(st, "d-month", 0, Modifier.at(16f, 50f), on = both) {
        Tap("${st.month.format(day("MMMM yyyy"))}. See the whole month", { a.go("month") }, Modifier.height(48.dp), RoundedCornerShape(16.dp)) { T(st.month.format(day(if (st.month.year == today.year) "MMMM" else "MMM yyyy")), 35f, 48f, Modifier.padding(horizontal = 8.dp), track = -.025f, lines = 1, most = 1.05f) } }
    Kid(st, "d-turn", 1, on = days) { Round(Icon.Back, "The month before", 268f, fill = Color.Transparent) { turn(-1) }; Round(Icon.Next, "The month after", 326f, fill = Color.Transparent, enabled = st.month < YearMonth.from(today), modifier = Modifier.graphicsLayer { alpha = if (st.month < YearMonth.from(today)) 1f else .3f }) { turn(1) } }
    Kid(st, "d-seg", 1, Modifier.at(24f, 116f), on = both) {
        Box(Modifier.box(179f, 52f).drawBehind {
            st.m.tick; val s = st.m["seg"]; val d = density
            drawRoundRect(Color.White.copy(alpha = .14f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(26 * d))
            drawRoundRect(Color.White, Offset((4 + 75 * s) * d, 4 * d), androidx.compose.ui.geometry.Size((75 + 21 * s) * d, 44 * d), androidx.compose.ui.geometry.CornerRadius(22 * d))
        }) {
            Tap(null, { a.swap("days") }, Modifier.at(4f, 2f).box(75f, 48f), give = false, chosen = st.s == "days") { T("Days", 16f, 22f, color = if (st.s == "buckets") Color.White else NIGHT_INK, lines = 1, most = 1.1f) }
            Tap(null, { a.swap("buckets") }, Modifier.at(79f, 2f).box(96f, 48f), give = false, chosen = st.s == "buckets") { T("Buckets", 16f, 22f, color = if (st.s == "buckets") NIGHT_INK else Color.White, lines = 1, most = 1.1f) }
        }
    }
    Kid(st, "d-stories", 1, Modifier.at(211f, 118f), on = days) {
        Tap("Collections and chapters", { a.go("stories") }, Modifier.size(48.dp)) { Glyph(Icon.Card) }
    }
    Kid(st, "d-today", 1, Modifier.at(268f, 118f), on = { days(it) && it.day != today && it.adding == null }) {
        Tap("Go to today", {
            st.month = YearMonth.from(today); st.day = today; st.nth = 0; st.picked = true
        }, Modifier.box(98f, 48f), RoundedCornerShape(24.dp), Color.White.copy(alpha = .12f)) {
            T("Today", 16f, 22f, most = 1.2f)
        }
    }
    Kid(st, "d-grid", 2, Modifier.fillMaxSize(), on = days) {
        Box(Modifier.at(0f, 184f).box(390f, 300f).pointerInput(st.month) { var x = 0f; detectHorizontalDragGestures(onDragStart = { x = 0f }, onDragEnd = { if (abs(x) > 56 * density) turn(if (x < 0) 1 else -1) }) { _, by -> x += by } })
        val month = st.inMonth().groupBy { it.day }
        val journalDays = remember(lib) { lib.memories.mapNotNull { lib.journals[it.id]?.day }.toSet() }
        val pending = remember(lib) { lib.drafts.mapNotNull { it.draft.journal?.day }.toSet() }
        for (n in 1..st.month.lengthOfMonth()) {
            val d = st.month.atDay(n); val (x, y) = st.cell(d); val here = month[d].orEmpty(); val pictured = here.any { it.face.isNotEmpty() }; val chosen = d == st.day
            val saved = d.toString() in journalDays
            val draft = d.toString() in pending
            val hint = (if (saved) ", journal" else "") + (if (draft) ", unfinished thought" else "")
            Tap(d.format(day(SHORT_DATE)) + hint + ", " + if (here.isEmpty()) "no memories" else if (here.size == 1) here[0].title else count(here.size), { st.adding = null; st.day = d; st.nth = 0; st.picked = true; if (d <= today) a.go("journal/$d") }, Modifier.at(x - 24, y - 24).falls(st, x, y).box(48f, 48f), chosen = chosen,
                hold = { st.day = d; st.nth = 0; st.picked = true; st.adding = d }, holdLabel = "Add to this day") {
                if (saved || draft) Box(Modifier.align(Alignment.BottomCenter).size(5.dp).background(if (draft) Color(0xFFFFD6AF) else SOFT, CircleShape))
                if (here.isNotEmpty()) {
                Box(Modifier.size(38.dp).then(if (pictured || chosen) Modifier else Modifier.border(2.dp, hue(here[0].at.hour), CircleShape)), Alignment.Center) { if (!pictured || chosen) T("$n", 17f, 22f, weight = if (pictured) 600 else 500, most = 1.05f) }
            } else { T("$n", 17f, 22f, weight = 500, color = if (d > today) Color.White.copy(alpha = .62f) else Color.White, most = 1.05f) } }
        }
    }
    Kid(st, "d-card", 3, Modifier.at(16f, 496f + st.dy).box(358f, 214f), on = { days(it) && it.today != null }) {
        val m = held(st.today != null, st.today) ?: return@Kid; val all = st.onDay(st.day)
        // Swiped sideways, the card goes through everything kept that day.
        Box(Modifier.fillMaxSize().pointerInput(st.day) { detectHorizontalDragGestures(onDragEnd = { st.slideEnd(true) }, onDragCancel = { st.slideEnd(false) }) { change, by -> change.consume(); st.slide(by / density) } }) {
        Tap("Open ${m.title}", { a.go("memory/${m.id}") }, Modifier.fillMaxSize().semantics { if (all.size > 1) customActions = listOf(CustomAccessibilityAction("Next memory of this day") { st.nextOfDay(1); true }, CustomAccessibilityAction("Memory before") { st.nextOfDay(-1); true }) }, RoundedCornerShape(32.dp), align = Alignment.TopStart) { Box(Modifier.fillMaxSize().graphicsLayer { st.m.tick; val x = st.m["dx"]; translationX = x * density; alpha = (1 - abs(x) / 130f).coerceIn(0f, 1f) }) {
            T(m.at.format(day("EEEE d")), 15f, 22f, Modifier.at(176f, 18f), color = Color(0xFFB6C3EC), lines = 1, most = 1.1f)
            T(m.letter.removePrefix("Dear Diary, ").replaceFirstChar(Char::uppercase), 16f, 23f, Modifier.at(176f, 78f).width(166.dp), color = Color(0xFFD6DFF8), lines = if (all.size > 1) 3 else 5, most = 1.15f)
        } }
        val here = st.nth % max(1, all.size)
        if (all.size > 1) Tap("${here + 1} of ${all.size}. The next memory of this day", { st.nextOfDay(1) }, Modifier.at(166f, 160f).height(48.dp), RoundedCornerShape(24.dp)) { Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (all.size <= 7) repeat(all.size) { Box(Modifier.size(if (it == here) 8.dp else 6.dp).background(if (it == here) Color.White else Color.White.copy(alpha = .38f), CircleShape)) }
            T("${here + 1} of ${all.size}", 15f, 22f, Modifier.padding(start = 4.dp), color = Color(0xFFB6C3EC), most = 1.1f) } }
        }
    }
    val bare = { s: Stage -> days(s) && s.today == null && s.day != null && YearMonth.from(s.day) == s.month && s.a.library.loaded }; val empty = held(bare(st), st.day)
    Kid(st, "d-bare", 3, Modifier.at(16f, 496f + st.dy).box(358f, 214f), on = bare) { if (empty != null) Column(Modifier.padding(horizontal = 24.dp, vertical = 26.dp)) {
        T(empty.format(day("EEEE d MMMM")), 15f, 22f, color = Color(0xFFB6C3EC), lines = 1, most = 1.2f)
        T(if (empty > today) "Nothing here yet" else "Nothing kept this day", 24f, 32f, Modifier.padding(top = 6.dp), track = -.02f, lines = 1, most = 1.15f)
        if (st.adding == null) Tap("Add a memory to ${empty.format(day(SHORT_DATE))}", { f.plus(empty) }, Modifier.padding(top = 22.dp).height(52.dp), RoundedCornerShape(26.dp), Color.White.copy(alpha = .16f)) { Row(Modifier.padding(start = 16.dp, end = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Glyph(Icon.Plus, 22f); T("Add a memory", 17f, 24f, lines = 1, most = 1.15f) } }
    } }
    AddBox(f, today)
    Kid(st, "d-none", 3, Modifier.at(24f, 560f + st.dy).width(342.dp), on = { days(it) && it.a.library.loaded && it.inMonth().isEmpty() && !bare(it) }) { T(quiet("*Nothing kept in* ${st.month.format(day("MMMM"))} *yet.*"), 22f, 30f, track = -.015f) }

    Kid(st, "b-new", 1, on = { it.s == "buckets" }) { Round(Icon.Plus, "New bucket", 326f, 118f) { a.go("bucketnew") } }
    Kid(st, "b-list", 2, Modifier.at(24f, 190f).box(342f, st.h + st.foot - 190), on = { it.s == "buckets" }) {
        Column(Modifier.fillMaxSize().verticalScroll(st.scroll("buckets"))) {
            lib.buckets.forEach { b -> Tap(null, { a.go("bucket/${b.id}") }, Modifier.box(342f, 104f), RoundedCornerShape(24.dp), align = Alignment.TopStart) {
                Column(Modifier.padding(top = 22.dp)) { T(b.name, 26f, 34f, Modifier.width(222.dp), track = -.02f, lines = 1, most = 1.15f); Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (b.pinned) Glyph(Icon.Pin, 18f, Color.White.copy(alpha = .85f)); T(st.of(b.id).size.let { if (it == 0) "Nothing in it yet" else count(it) }, 16f, 22f, color = Color.White.copy(alpha = .85f), most = 1.2f) } } } }
            if (lib.loaded && lib.buckets.isEmpty()) T(quiet("Buckets fill themselves. *When you keep a memory, Rosit offers a place for it.*"), 22f, 30f, Modifier.padding(bottom = 16.dp), track = -.015f)
            Box(Modifier.height(120.dp))
        }
    }

    val inside = { s: Stage -> s.s == "bucket" }; val bucket = held(st.s == "bucket", st.id); val b = held(st.s == "bucket", lib.buckets.firstOrNull { it.id == bucket })
    Kid(st, "k-all", 1, Modifier.box(390f, st.h + st.foot), on = inside) {
        val all = st.of(bucket); val rows = (all.size + 3) / 4
        Box(Modifier.fillMaxSize().verticalScroll(st.scroll("bucket"))) { Box(Modifier.width(390.dp).height(max(st.h, 262f + 486 * rows + 100).dp)) {
            T(b?.name.orEmpty(), 32f, 39f, Modifier.at(24f, 112f).width(342.dp), track = -.025f, lines = 1, most = 1.1f)
            T(if (all.isEmpty()) "Nothing in here yet" else "${number(all.size).replaceFirstChar(Char::uppercase)} ${if (all.size == 1) "memory" else "memories"}, the last ${all[0].at.format(day("'in' MMMM"))}", 32f, 39f, Modifier.at(24f, 151f).width(342.dp), color = DIM, track = -.025f, lines = 2, most = 1f)
            fun flip(m: Mem) { st.selecting = true; st.select = if (m.id in st.select) st.select - m.id else st.select + m.id }
            all.forEachIndexed { j, m -> val p = st.tile(j); val on = m.id in st.select
                Tap("${m.title}, ${whenText(m.at)}" + if (m.videos.isNotEmpty()) ", with video" else "", { if (st.selecting) flip(m) else a.go("memory/${m.id}") }, Modifier.at(p[0], p[1]).box(p[2], p[3]), RoundedCornerShape(28.dp), chosen = if (st.selecting) on else null, hold = { flip(m) }, holdLabel = "Choose several") {
                    if (st.selecting) Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(30.dp).then(if (on) Modifier.background(Color.White, CircleShape) else Modifier.background(Color(30, 20, 40, 120), CircleShape).border(2.dp, Color.White, CircleShape)), Alignment.Center) { if (on) Glyph(Icon.Check, 20f, WHITE_INK) }
                    if (m.videos.isNotEmpty()) VideoBadge(Modifier.align(Alignment.TopStart))
                    Name(m.title) } }
        } }
    }
    val choosing = { s: Stage -> s.s == "bucket" && s.selecting }; val chosen = held(choosing(st), st.together().filter { m -> m.buckets.any { it.id == bucket } })
    Kid(st, "k-edit", 0, on = { inside(it) && !it.selecting && b != null }) {
        if (st.of(bucket).isNotEmpty()) Round(Icon.Check, "Choose several", 268f) { st.selecting = true }
        Round(Icon.Pen, "Change this bucket", 326f) { a.go("bucketedit/$bucket") }
    }
    Kid(st, "k-top", 0, Modifier.at(16f, 46f).box(358f, 56f), on = choosing) { Row(Modifier.fillMaxSize().glass(28f).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Tap("Stop choosing", { f.back() }, Modifier.size(48.dp)) { Glyph(Icon.Close) }
        T(if (chosen.isEmpty()) "Tap the ones you want" else "${chosen.size} chosen", 18f, 26f, Modifier.weight(1f).padding(start = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, lines = 1, most = 1.15f)
        val every = st.of(bucket); if (chosen.size < every.size) Tap(null, { st.select = every.map { it.id }.toSet() }, Modifier.height(48.dp), RoundedCornerShape(24.dp)) { T("All", 17f, 24f, Modifier.padding(horizontal = 16.dp), lines = 1, most = 1.15f) }
    } }
    Kid(st, "k-bar", 1, Modifier.at(16f, 740f + st.dy).box(358f, 72f), on = choosing) { Row(Modifier.fillMaxSize().glass(36f).padding(horizontal = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        @Composable fun Act(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, go: () -> Unit) = Tap(null, go, Modifier.weight(1f).height(60.dp).graphicsLayer { alpha = if (on) 1f else .4f }, RoundedCornerShape(28.dp), enabled = on) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Glyph(icon, 24f); T(text, 14f, 20f, lines = 1, most = 1.15f) } }
        Act("Move or copy", Icon.Bucket, chosen.isNotEmpty()) { a.go("file/$MANY") }
        Act("Cover", Icon.Photo, chosen.size == 1 && chosen[0].photos.isNotEmpty()) { b?.let { a.cover(it, chosen[0]) }; f.back() }
        Act("To the bin", Icon.Trash, chosen.isNotEmpty()) { a.trashAll(chosen); f.back() }
    } }
    Kid(st, "k-back", 0, on = { it.s in setOf("bucket", "month") && !it.selecting }) { Round(Icon.Back, "Back", 16f) { f.back() } }

    val whole = { s: Stage -> s.s == "month" }
    Kid(st, "m-say", 1, Modifier.at(24f, 116f).width(326.dp), on = whole) {
        val all = st.inMonth(); val kept = all.map { it.day }.distinct().size; val most = all.groupingBy { when (it.at.hour) { in 5..11 -> "before noon"; in 12..15 -> "after noon"; in 16..19 -> "after four"; else -> "after dark" } }.eachCount().maxByOrNull { it.value }?.key; val name = st.month.format(day("MMMM"))
        T(if (all.isEmpty()) quiet("$name is quiet. *Nothing kept in it yet.*") else quiet("${number(kept).replaceFirstChar(Char::uppercase)} ${if (kept == 1) "day" else "days"} kept. *$name mostly happened* $most."), 35f, 43f, track = -.025f, most = 1.05f)
    }
    Kid(st, "m-axis", 2, on = whole) { val from = 301f * st.h / 844; val to = 699f * st.h / 844
        for ((text, u) in listOf("6 am" to 0f, "Noon" to 1 / 3f, "Midnight" to 1f)) BasicText(text, Modifier.at(24f, from + (to - from) * u - 11), style(15f, 22f).copy(shadow = Shadow(Color(8, 20, 50, 140), Offset.Zero, 10f))) }
    Kid(st, "m-dots", 3, on = whole) { st.inMonth().forEach { m -> val (x, y) = st.hourSpot(m); if (m.face.isNotEmpty()) Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(x - 24, y - 24).box(48f, 48f)) { } else Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(x - 24, y - 24).box(48f, 48f)) { Box(Modifier.size(12.dp).background(Color.White, CircleShape)) } } }
}

/* ---------- the letter ---------- */
internal val GLASS = Color(30, 20, 40, 87)
@Composable internal fun Modifier.letterDrag(st: Stage): Modifier {
    val scope = rememberCoroutineScope()
    return pointerInput(st) {
        var fling: Job? = null
        awaitEachGesture {
            val pass = PointerEventPass.Initial
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (st.s != "letter" || st.view || st.menu || st.showing != null) return@awaitEachGesture
            fling?.cancel()
            st.grab()
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            var lastY = down.position.y
            while (true) {
                val event = awaitPointerEvent(pass)
                val point = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!point.pressed) break
                if (!dragging) {
                    val delta = point.position - down.position
                    if (abs(delta.x) > viewConfiguration.touchSlop && abs(delta.x) >= abs(delta.y)) break
                    if (abs(delta.y) <= viewConfiguration.touchSlop) continue
                    dragging = true
                }
                point.consume()
                velocity.addPosition(point.uptimeMillis, point.position)
                st.drag((point.position.y - lastY) / st.density)
                lastY = point.position.y
            }
            if (!dragging) return@awaitEachGesture
            val left = st.release(velocity.calculateVelocity().y / st.density)
            if (left != 0f) fling = scope.launch {
                var previous = 0f
                AnimationState(0f, left).animateDecay(exponentialDecay(.9f)) {
                    val by = value - previous
                    previous = value
                    val read = st.read
                    if (st.s == "letter" && !st.view) st.drag(by)
                    if (st.read == read || st.read <= 290f && by > 0) {
                        if (st.s == "letter" && st.read < 290f) st.glide(290f)
                        cancelAnimation()
                    }
                }
            }
        }
    }
}

@Composable fun LetterPage(f: Flow, tape: Tape, today: LocalDate = LocalDate.now()) {
    val st = f.st; val a = f.a; val m = st.m; val on = { s: Stage -> s.s == "letter" }
    val mem = st.open; val meta = remember(mem) { mem?.let(::metaText).orEmpty() }
    val gone = st.s == "letter" && mem == null && a.library.loaded
    Kid(st, "l-page", 2, Modifier.fillMaxSize(), true, on) {
        val tale = st.tale; val told = tale.preview; val text = if (mem == null) "" else told ?: if (mem.letter == mem.title) "" else mem.letter; val k = min(LocalText.current, 1.6f); val line = 29f * k
        val measurer = rememberTextMeasurer(4); val unit = remember { Density(1f, 1f) }
        val made = remember(text, k) { measurer.measure(text, style(19f * k, line, 500), constraints = Constraints(maxWidth = 342), density = unit) }
        val was = remember(tale.before, k) { measurer.measure(tale.before, style(19f * k, line, 500), constraints = Constraints(maxWidth = 342), density = unit) }
        // Kept: the library has it now, so there is nothing left to preview.
        LaunchedEffect(mem?.letter, tale.open) { if (!tale.open && tale.preview != null && tale.preview == mem?.letter) tale.preview = null }
        val under = remember(meta, k) { measurer.measure(meta, style(16f * k, 24f * k, 600, Color.White.copy(alpha = .82f)), constraints = Constraints(maxWidth = 342), density = unit) }
        val dots = remember(k) { measurer.measure("…", style(19f * k, line, 500), density = unit) }
        val fits = max(1, ((178f + st.dy - st.ly + if (st.dy > 0) st.dy - st.ly else 0f) / line).toInt()); val long = made.lineCount > fits + 1; val shown = if (long) fits else made.lineCount
        // Cut at the end of a word, with room for the three dots after it.
        val cut = remember(made, shown, long) { if (!long) 0f else { val from = made.getLineStart(shown - 1); var at = made.getLineEnd(shown - 1, true); while (at > from && made.getHorizontalPosition(at, true) > 326) at = text.lastIndexOf(' ', at - 1).coerceAtLeast(from); while (at > from && text[at - 1] in ".,") at--; made.getHorizontalPosition(at, true) } }
        val opens = long || text.isNotEmpty() && mem?.face?.isNotEmpty() == true
        SideEffect { st.long = long; st.opens = opens; st.pageHeight = 166 + made.size.height + 24 + under.size.height + 56f }
        val base = 456f + st.ly
        Canvas(Modifier.box(390f, 738f + st.dy).semantics { contentDescription = text }.clearAndSetSemantics { contentDescription = "$text $meta"; if (opens) onClick("Read it all") { st.glide(290f); true }; if ((mem?.photos?.size ?: 0) > 1) customActions = listOf(CustomAccessibilityAction("Next photo") { st.turn(1); true }, CustomAccessibilityAction("Photo before") { st.turn(-1); true }) }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(Unit) {
                var gone = 0f
                var words = false
                fun end(turn: Boolean) {
                    st.held = false
                    m.to("zx", 0f, 8f)
                    if (!turn || abs(gone) <= 40) return
                    if (words) {
                        val choices = listOf(EXACT, 0, 1, 2)
                        val current = choices.indexOf(st.tale.style).coerceAtLeast(0)
                        f.tell(choices[(current + if (gone < 0) 1 else -1).mod(choices.size)])
                    } else st.turn(if (gone < 0) 1 else -1)
                }
                detectHorizontalDragGestures({ start ->
                    gone = 0f
                    words = st.tale.open && start.y / density > 390 + st.ly - st.read
                    st.held = true
                }, { end(true) }, { end(false) }) { change, by ->
                    if (!st.view && (words || st.reel && st.read < 4)) {
                        change.consume()
                        gone += by / density
                        if (!words) m.jump("zx", (gone * .1f).coerceIn(-8f, 8f))
                        st.touch()
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures { if (st.menu) st.menu = false else if (it.y / density < 390 + st.ly && st.read < 4) st.look(true) } }) {
            m.tick; m.beat
            val r = if (mem?.reelItems?.isEmpty() == true) 1f else st.read / 290f; val first = r.coerceAtMost(1f); val hint = max(0f, 1 - first * 7); val e = ((first - .13f) / .42f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            val y = base - first * (290 + st.ly) - max(0f, st.read - 290)
            scale(density, density, Offset.Zero) { translate(24f, y) {
                if (tale.moving && st.s == "letter") retelling(tale, m, was, made, if (st.read > 60) 99 else fits) else if (!long) drawText(made) else {
                    val end = made.getLineTop(shown - 1)
                    clipRect(-24f, 0f, 366f, end) { drawText(made) }
                    clipRect(-24f, end, cut, end + line) { drawText(made) }
                    if (hint > 0) drawText(dots, topLeft = Offset(cut, end), alpha = hint)
                    if (e > 0) { clipRect(cut, end, 366f, end + line) { drawText(made, alpha = e) }; clipRect(-24f, end + line, 366f, made.size.height + 10f) { drawText(made, alpha = e) } }
                }
                if (opens && e > 0) drawText(under, topLeft = Offset(0f, made.size.height + 24f), alpha = e)
            } }
            val top = 156 * density; drawRect(Color.Transparent, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, top), blendMode = BlendMode.Clear)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), top, top + 16 * density), Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, 16 * density), blendMode = BlendMode.DstIn)
            val low = size.height - 38 * density; drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), low, size.height), Offset(0f, low), androidx.compose.ui.geometry.Size(size.width, 38 * density), blendMode = BlendMode.DstIn)
        }
    }
    val fade = Modifier.graphicsLayer { m.tick; m.beat; alpha = max(0f, 1 - m["sc"] * 7) }
    Kid(st, "l-all", 3, Modifier.at(16f, 632f + st.ly), true, on = { on(it) && it.long }) { Tap(null, { st.glide(290f) }, fade.height(48.dp), RoundedCornerShape(24.dp), give = false) { Row(Modifier.padding(start = 8.dp, end = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Glyph(Icon.Up, 22f, modifier = Modifier.graphicsLayer { m.beat; translationY = -3 * st.live.coerceAtMost(1f) * max(0f, wave(m.t, 2.1)) * density }); T("Read it all", 17f, 24f, most = 1.15f) } } }
    Kid(st, "l-meta", 4, Modifier.at(24f, 682f + st.dy).width(342.dp), true, on = { on(it) && !(it.long && it.dy < -50) && !it.tale.open }) { Box(if (st.opens) fade else Modifier) { T(meta, 16f, 24f, color = Color.White.copy(alpha = .82f), lines = 2, most = 1.15f) } }
    Kid(st, "l-told", 1, Modifier.at(24f, 684f + st.dy).width(342.dp), on = { on(it) && it.tale.open && !it.view && (it.tale.busy || it.tale.preview != null && it.tale.preview != it.open?.letter) }) {
        if (st.tale.busy) T("Writing it again…", 16f, 48f, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = Color.White.copy(alpha = .82f), lines = 1, most = 1.2f)
        else Tap(null, { f.keepTold() }, Modifier.heightIn(min = 48.dp), RoundedCornerShape(24.dp), Color.White, enabled = !st.tale.moving) { T("Keep it this way", 17f, 24f, Modifier.padding(horizontal = 20.dp), color = WHITE_INK, lines = 1, most = 1.2f) }
    }
    Kid(st, "l-gone", 2, Modifier.at(24f, 320f).width(342.dp), on = { gone }) { T(quiet("This memory is not here any more. *It may be in the bin.*"), 28f, 36f, track = -.02f) }

    Kid(st, "l-photo", 0, Modifier.fillMaxSize(), on = { on(it) && it.view && it.open?.reelItems?.getOrNull(it.reelIndex) !is MemorySlide.Video }) { if (st.view) Viewer(st) }
    Kid(st, "l-many", 0, Modifier.at(0f, st.h - 68f).width(390.dp), on = { on(it) && it.view && it.reel && it.open?.reelItems?.getOrNull(it.reelIndex) !is MemorySlide.Video }) {
        Row(Modifier.align(Alignment.Center).background(Color(15, 12, 30, 195), RoundedCornerShape(26.dp)),
            verticalAlignment = Alignment.CenterVertically) {
            val item = if (mem?.videos.isNullOrEmpty()) "photo" else "item"
            Tap("Previous $item", { st.turn(-1) }, Modifier.size(48.dp)) { Glyph(Icon.Back, 20f) }
            T("${st.reelIndex + 1} of ${mem?.reelItems?.size ?: 1}", 16f, 22f, most = 1.2f)
            Tap("Next $item", { st.turn(1) }, Modifier.size(48.dp)) { Glyph(Icon.Next, 20f) }
            if (!st.still) Tap(if (st.reelPaused) "Play slideshow" else "Pause slideshow", st::toggleReel, Modifier.size(48.dp)) {
                Glyph(if (st.reelPaused) Icon.Play else Icon.Pause, 20f)
            }
        }
    }

    InlineVideoLayer(f, tape)
    PlayerBar(st, tape)
    TellBar(st, tape, f::tellAgain, f::tell)
    if (st.menu && st.s == "letter") Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { st.menu = false } })
    Kid(st, "l-back", 0, on = on) { Tap("Back", { f.back() }, Modifier.at(16f, 50f).box(48f, 48f).frost(st, { 16f }, { 50f }, { 24f }, GLASS)) { Glyph(Icon.Back) } }
    LetterPanel(f, today, tape)
}

internal val RED = Color(214, 48, 58, 150)

/** Deleting takes a breath: the red button fills for two seconds before it can be pressed, and the memory then waits in the bin. */
@Composable fun SurePage(f: Flow) {
    val st = f.st; val a = f.a; val here = { s: Stage -> s.sure && (s.s == "letter" || s.s == "edit" || s.s == "book" || s.s == "bookedit") }; val book = held(st.sure, st.s.startsWith("book")) == true
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(st.sure) { ready = false; if (st.sure) { kotlinx.coroutines.delay(2000); ready = true } }
    val fill by androidx.compose.animation.core.animateFloatAsState(if (st.sure) 1f else 0f, androidx.compose.animation.core.tween(if (st.sure && !st.still) 2000 else 0, easing = androidx.compose.animation.core.LinearEasing), label = "wait")
    Kid(st, "sure-veil", 0, Modifier.fillMaxSize(), on = here) { Box(Modifier.fillMaxSize().background(Color(4, 6, 20, 120)).pointerInput(Unit) { detectTapGestures { st.sure = false } }) }
    Kid(st, "sure", 0, Modifier.at(24f, 300f + st.dy / 2).width(342.dp), on = here) {
        AskCard(if (book) "Delete this book?" else "Delete this memory?", "It waits in the bin for $BIN_DAYS days. You can put it back until then.") {
            Row(Modifier.padding(top = 22.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                Tap(null, { st.sure = false }, Modifier.weight(1f).heightIn(min = 56.dp), RoundedCornerShape(28.dp), Color.White.copy(alpha = .14f)) { T("Keep it", 18f, 26f, lines = 1, most = 1.2f) }
                Tap(if (ready) "Yes, delete" else "Yes, delete. Wait two seconds", { val m = st.mem(st.id); st.sure = false; if (book) { if (st.id?.let(a.shelf::trash) == true) a.reset("books") } else if (m != null) { a.trash(m); a.reset() } }, Modifier.weight(1f).heightIn(min = 56.dp), RoundedCornerShape(28.dp), RED.copy(alpha = .32f), enabled = ready) {
                    Box(Modifier.matchParentSize().drawBehind { drawRect(RED.copy(alpha = .75f), size = androidx.compose.ui.geometry.Size(size.width * fill, size.height)) })
                    T("Yes, delete", 18f, 26f, Modifier.graphicsLayer { alpha = if (ready) 1f else .6f }, lines = 1, most = 1.2f)
                }
            }
        }
    }
}

/** A photo or video: pinch, move, double tap, swipe to the next item, swipe up to go back to the words. */
@Composable private fun Viewer(st: Stage) {
    val total = st.open?.reelItems?.size ?: 1
    Box(Modifier.fillMaxSize().semantics { contentDescription = "The picture. Double tap to zoom" }.reelGestures(st, total))
}

internal fun Modifier.reelGestures(st: Stage, total: Int, onTap: () -> Unit = {}): Modifier {
    val m = st.m
    fun edge(z: Float): Triple<Float, Float, Float> { val p = st.sprites.firstOrNull { it.key == "m:${st.last}" }?.picture?.ratio ?: .8f; val tall = st.h + st.foot; val cw = max(390f, tall * p); return Triple(max(0f, (cw * z - 390) / 2), max(0f, (cw / p * z - tall) / 2), min(1f, 390 / cw * 1.006f)) }
    fun settle(z: Float, x: Float, y: Float) { val q = z.coerceIn(edge(1f).third, 4f); val e = edge(q); m.to("zm", q, 9f); m.to("zx", x.coerceIn(-e.first, e.first), 9f); m.to("zy", y.coerceIn(-e.second, e.second), 9f) }
    return pointerInput(total) {
        var tapped = 0L; val k = density
        awaitEachGesture {
            val down = awaitFirstDown(); val began = down.uptimeMillis; st.held = true
            try {
            var z0 = m["zm"]; var x0 = m["zx"]; var y0 = m["zy"]; var px = down.position.x / k; var py = down.position.y / k; var gap = 0f; var fingers = 1; var mode = ""; var last = py; var at = began; var speed = 0f; var dx = 0f
            while (true) {
                val e = awaitPointerEvent(); val on = e.changes.filter { it.pressed }
                if (on.isEmpty()) { e.changes.forEach { it.consume() }; break }
                val cx = on.sumOf { it.position.x.toDouble() }.toFloat() / on.size / k; val cy = on.sumOf { it.position.y.toDouble() }.toFloat() / on.size / k; val wide = if (on.size > 1) hypot(on[0].position.x - on[1].position.x, on[0].position.y - on[1].position.y) / k else 0f
                if (on.size != fingers) { z0 = m["zm"]; x0 = m["zx"]; y0 = m["zy"]; px = cx; py = cy; gap = wide; fingers = on.size; if (fingers > 1) mode = "zoom" else if (mode == "zoom") mode = "pan" }
                dx = cx - px; val dy = cy - py; val t = on[0].uptimeMillis
                if (mode.isEmpty() && hypot(dx, dy) >= 7) mode = if (z0 <= 1.02f && abs(dy) > abs(dx)) "close" else if (z0 <= 1.02f && total > 1) "turn" else "pan"
                when (mode) {
                    "close" -> { speed = speed * .6f + .4f * (cy - last) / max(1L, t - at); m.jump("vw", if (dy < 0) max(0f, 1 + dy / 340) else min(1.06f, 1 + dy / 2600)) }
                    "turn" -> m.jump("zx", (dx * .1f).coerceIn(-8f, 8f))
                    "pan", "zoom" -> { val raw = if (gap > 0 && wide > 0) z0 * wide / gap else z0; val z = if (raw < 1) 1 - (1 - raw) * .8f else min(5f, raw); val r = z / z0; val ed = edge(z); fun soft(v: Float, most: Float) = if (abs(v) <= most) v else sign(v) * (most + (abs(v) - most) * .35f)
                        m.jump("zm", z); m.jump("zx", soft((x0 - (px - 195)) * r + (cx - 195), ed.first)); m.jump("zy", soft((y0 - (py - st.h / 2)) * r + (cy - st.h / 2), ed.second)) }
                }
                last = cy; at = t; e.changes.forEach { it.consume() }
            }
            when (mode) {
                "close" -> st.look(!(m["vw"] < .8f || speed < -.3f))
                "turn" -> { if (abs(dx) > 40) st.turn(if (dx < 0) 1 else -1); settle(m["zm"], 0f, 0f) }
                "" -> if (at - began < 300) {
                    onTap()
                    if (began - tapped < 330) { tapped = 0; val z = if (m["zm"] > 1.1f) 1f else 2.4f; settle(z, if (z == 1f) 0f else (195 - px) * (z - 1), if (z == 1f) 0f else (st.h / 2 - py) * (z - 1)) }
                    else tapped = began
                }
                else -> settle(m["zm"], m["zx"], m["zy"])
            }
            if (mode.isNotEmpty() || m.spring("zm").goal != 1f) st.touch()
            } finally { st.held = false }
        }
    }
}

/* ---------- the card to share ---------- */
@Composable fun SharePage(f: Flow, send: () -> Unit) {
    val st = f.st; val m = st.m; val on = { s: Stage -> s.s == "share" && !s.solo }; val still = !st.sent
    val night = Color(18, 14, 34, 128)
    fun style(by: Int) { st.look = (st.look + by + 5) % 5; if (st.keepWords) { m.jump("wdo", 0f); m.to("wdo", 1f, 8f, 1f, .1f) }; m.kick("gx", -by * 260f); m.to("gx", 0f, 7f, .62f) }
    Kid(st, "s-close", 0, on = { on(it) && still }) { Round(Icon.Close, "Close", 16f) { f.back() } }
    Kid(st, "s-name", 0, Modifier.at(80f, 58f), on = on) { T("Share", 24f, 32f, track = -.02f, most = 1.1f) }
    Kid(st, "s-shape", 1, Modifier.at(0f, 52f).width(374.dp), on = { on(it) && still }) { Row(Modifier.align(Alignment.CenterEnd), Arrangement.spacedBy(6.dp)) { listOf("Tall", "Square").forEachIndexed { i, n -> Chip(n, st.square == (i == 1), off = night, side = 15.dp) { st.square = i == 1 } } } }
    if (st.s == "share" && !st.solo && still) Box(Modifier.at(0f, 108f).box(390f, 424f + st.dy).semantics { contentDescription = "Your card. Swipe for another style" }.pointerInput(Unit) {
        var at = 0L; var v = 0f; var x = 0f
        detectHorizontalDragGestures(onDragStart = { x = 0f; v = 0f; at = 0 }, onDragCancel = { m.to("gx", 0f, 8f, .7f) }, onDragEnd = { if (x < -56 || v < -.4f && x < -12) style(1) else if (x > 56 || v > .4f && x > 12) style(-1) else m.to("gx", 0f, 8f, .7f) }) { c, by -> val u = by / density; if (at != 0L) v = v * .6f + .4f * u / max(1L, c.uptimeMillis - at); at = c.uptimeMillis; x += u; m.jump("gx", x) }
    })
    Kid(st, "s-style", 3, Modifier.at(24f, 552f + st.dy).box(342f, 64f), on = { on(it) && it.tab == 0 && still }) {
        Tap("The style before", { style(-1) }, Modifier.box(52f, 52f)) { Glyph(Icon.Back, 24f) }
        Tap("The next style", { style(1) }, Modifier.at(290f, 0f).box(52f, 52f)) { Glyph(Icon.Next, 24f) }
        Column(Modifier.align(Alignment.TopCenter).padding(top = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(LOOKS[st.look], style = style(20f, 28f, align = TextAlign.Center).copy(shadow = Shadow(Color(6, 10, 30, 128), Offset.Zero, 12f)))
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) { for (i in 0..4) { val w by androidx.compose.animation.core.animateFloatAsState(if (i == st.look) 18f else 6f, androidx.compose.animation.core.tween(ms(350), easing = androidx.compose.animation.core.CubicBezierEasing(.32f, .72f, 0f, 1f)), label = "dot"); Box(Modifier.size(w.dp, 6.dp).background(Color.White.copy(alpha = .38f + .62f * (w - 6) / 12), CircleShape)) } }
        }
    }
    Kid(st, "s-keep", 4, Modifier.at(24f, 554f + st.dy).width(342.dp), on = { on(it) && it.tab == 1 && still }) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val kept = listOf(st.keepPhoto, st.keepTitle, st.keepWords, st.keepDate)
        listOf("Photo", "Title", "Words", "Date").forEachIndexed { i, n -> Chip(n, kept[i], off = night, side = 10.dp, icon = { Box(Modifier.size(16.dp)) { if (kept[i]) Glyph(Icon.Check, 16f, WHITE_INK) } }) { if (!(kept[i] && kept.count { it } == 1)) when (i) { 0 -> st.keepPhoto = !st.keepPhoto; 1 -> st.keepTitle = !st.keepTitle; 2 -> st.keepWords = !st.keepWords; else -> st.keepDate = !st.keepDate } } } } }
    Kid(st, "s-tabs", 5, Modifier.at(99f, 656f + st.dy), on = { on(it) && still }) {
        Box(Modifier.box(192f, 52f).drawBehind { m.tick; val d = density; val r = androidx.compose.ui.geometry.CornerRadius(26 * d); drawRoundRect(Color(18, 14, 34, 140), cornerRadius = r); drawRoundRect(Color.White, Offset((4 + 92 * m["tb"]) * d, 4 * d), androidx.compose.ui.geometry.Size(92 * d, 44 * d), androidx.compose.ui.geometry.CornerRadius(22 * d)) }) {
            listOf("Style", "Keep").forEachIndexed { i, n -> Tap(null, { st.tab = i }, Modifier.at(4f + 92 * i, 2f).box(92f, 48f), give = false, chosen = st.tab == i) { T(n, 16f, 22f, color = if (st.tab == i) WHITE_INK else Color.White, lines = 1, most = 1.15f) } }
        }
    }
    LaunchedEffect(st.s, st.solo) { if (st.s == "share" && st.solo && !st.sent) m.later(.75) { send() } }
}
