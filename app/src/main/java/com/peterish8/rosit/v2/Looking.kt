package com.peterish8.rosit.v2

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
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

private val SMALL = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty")
fun number(n: Int) = SMALL.getOrNull(n) ?: "$n"
private fun count(n: Int) = if (n == 1) "1 memory" else "$n memories"
private fun String.short(n: Int) = if (length <= n) this else take(n).substringBeforeLast(' ').trimEnd(',', '.', ' ') + "…"
private val LIFT = Shadow(Color.Black.copy(alpha = .6f), Offset(0f, 1f), 8f)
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
    Kid(st, "h-say", 2, Modifier.at(24f, 126f).width(346.dp), on = on) {
        val look = lib.look; val k = min(LocalText.current, 1.08f)
        val text = AnnotatedString.Builder().apply {
            fun dim(s: String) { pushStyle(SpanStyle(DIM)); append(s); pop() }
            val m = look?.memory
            when {
                m != null -> {
                    val who = m.record.people.map { it.name }.take(2)
                    if (who.isEmpty()) dim("${look.since}, ") else { dim("${look.since}, you and "); append(who.joinToString(" and ")); append(" ") }
                    if (who.isNotEmpty()) { appendInlineContent(PILL, "photo"); append(" ") }
                    append(m.title.short(if (who.isEmpty()) 44 else 34)); if (who.isEmpty()) { append(" "); appendInlineContent(PILL, "photo") }
                    dim(m.buckets.firstOrNull()?.let { " in ${it.name.short(16)}." } ?: if (m.title.last() in ".!?…") "" else ".")
                }
                lib.problem != null && lib.memories.isEmpty() -> { append("Your library did not open. "); dim("Nothing in it was changed.") }
                !lib.loaded -> Unit
                lib.memories.isEmpty() -> { dim("Nothing here yet. "); append("Pick a photo, then just talk. "); dim("Rosit writes the letter.") }
                else -> { append("How was today? "); dim("Tell it while the light is still on.") }
            }
        }.toAnnotatedString()
        SideEffect { if (look == null) st.pill = null }
        val open = look?.memory
        BasicText(text, (if (open != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(enabled = LocalLive.current) { a.go("memory/${open.id}") } else Modifier).semantics { if (open != null) contentDescription = "${look.since}. ${open.title}" },
            style(35f * k, 43f * k, track = -.025f), onTextLayout = { l -> l.placeholderRects.firstOrNull()?.let { r -> val d = st.density; st.pill = Pose(24 + r.left / d, 126 + r.top / d + (r.height / d - 36) / 2, 58f, 36f, 18f) } }, maxLines = 5,
            inlineContent = mapOf(PILL to InlineTextContent(Placeholder(58.sp, 40.sp, PlaceholderVerticalAlign.TextCenter)) { }))
    }
    Kid(st, "h-retry", 3, Modifier.at(24f, 340f), on = { on(it) && it.lib.problem != null }) { Pill("Try again") { a.reload() } }
    Kid(st, "h-lately", 3, Modifier.at(24f, 454f).box(350f, 44f), on = on) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            T(if (lib.memories.isEmpty()) "Been here before?" else "Lately", 18f, 24f, Modifier.weight(1f), most = 1.2f)
            if (lib.drafts.isNotEmpty()) Tap("Drafts, ${lib.drafts.size}", { a.go("drafts") }, Modifier.height(44.dp), RoundedCornerShape(22.dp), Color.White.copy(alpha = .12f)) { T("Drafts  ${lib.drafts.size}", 16f, 22f, Modifier.padding(horizontal = 16.dp), lines = 1, most = 1.15f) }
            if (lib.memories.isNotEmpty()) Tap("Search", { a.go("search") }, Modifier.size(48.dp)) { Glyph(Icon.Search) }
        }
    }
    Kid(st, "h-rows", 4, on = on) {
        val rows = st.lately().filter { it.id != lib.look?.memory?.id }
        rows.forEachIndexed { n, m -> Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(16f, 498f + 68 * n).box(358f, 68f), RoundedCornerShape(22.dp)) {
            T(whenText(m.at), 15f, 20f, Modifier.align(Alignment.TopStart).padding(start = 74.dp, top = 41.dp), 500, META, lines = 1, most = 1.15f) } }
        if (lib.loaded && lib.memories.isEmpty() && lib.problem == null) Column(Modifier.at(24f, 500f).width(342.dp)) {
            Entry("Bring back a backup") { a.go("backup") }; Entry("Put a lock on Rosit") { a.go("opening") }
        }
    }
}

/* ---------- looking back ---------- */
private fun hue(hour: Int) = Color(when (hour) { in 5..10 -> 0xFFFFC9B0; in 11..15 -> 0xFF9BDCFF; in 16..19 -> 0xFFFF7A55; else -> 0xFF6D9BFF })
@Composable fun LookBack(f: Flow, today: LocalDate) {
    val st = f.st; val a = f.a; val lib = a.library; val both = { s: Stage -> s.s == "days" || s.s == "buckets" }; val days = { s: Stage -> s.s == "days" }
    fun turn(by: Long) { val next = st.month.plusMonths(by); if (next > YearMonth.from(today)) return; st.month = next; st.day = st.inMonth().firstOrNull()?.day; st.nth = 0 }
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
    Kid(st, "d-grid", 2, Modifier.fillMaxSize(), on = days) {
        Box(Modifier.at(0f, 184f).box(390f, 300f).pointerInput(st.month) { var x = 0f; detectHorizontalDragGestures(onDragStart = { x = 0f }, onDragEnd = { if (abs(x) > 56 * density) turn(if (x < 0) 1 else -1) }) { _, by -> x += by } })
        val month = st.inMonth().groupBy { it.day }
        for (n in 1..st.month.lengthOfMonth()) {
            val d = st.month.atDay(n); val (x, y) = st.cell(d); val here = month[d].orEmpty(); val pictured = here.any { it.photos.isNotEmpty() }; val chosen = d == st.day
            if (here.isNotEmpty()) Tap(d.format(day("d MMMM")) + ", " + if (here.size == 1) here[0].title else count(here.size), { st.day = d; st.nth = 0 }, Modifier.at(x - 24, y - 24).box(48f, 48f), chosen = chosen) {
                Box(Modifier.size(38.dp).then(if (pictured || chosen) Modifier else Modifier.border(2.dp, hue(here[0].at.hour), CircleShape)), Alignment.Center) { if (!pictured || chosen) T("$n", 17f, 22f, weight = if (pictured) 600 else 500, most = 1.05f) }
            } else Box(Modifier.at(x - 23, y - 23).box(46f, 46f), Alignment.Center) { T("$n", 17f, 22f, weight = 500, color = if (d > today) Color.White.copy(alpha = .62f) else Color.White, most = 1.05f) }
        }
    }
    Kid(st, "d-card", 3, Modifier.at(16f, 496f + st.dy).box(358f, 214f), on = { days(it) && it.today != null }) {
        val m = held(st.today != null, st.today) ?: return@Kid; val all = st.onDay(st.day)
        Tap("Open ${m.title}", { a.go("memory/${m.id}") }, Modifier.fillMaxSize(), RoundedCornerShape(32.dp), align = Alignment.TopStart) {
            T(m.at.format(day("EEEE d")), 15f, 22f, Modifier.at(176f, 18f), color = Color(0xFFB6C3EC), lines = 1, most = 1.1f)
            T(m.letter.removePrefix("Dear Diary, ").replaceFirstChar(Char::uppercase), 16f, 23f, Modifier.at(176f, 78f).width(166.dp), color = Color(0xFFD6DFF8), lines = if (all.size > 1) 3 else 5, most = 1.15f)
        }
        if (all.size > 1) Tap("The next memory of this day", { st.nth = (st.nth + 1) % all.size }, Modifier.at(166f, 160f).height(48.dp), RoundedCornerShape(24.dp)) { Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { T("${st.nth % all.size + 1} of ${all.size}", 15f, 22f, color = Color(0xFFB6C3EC), most = 1.1f); Glyph(Icon.Next, 18f, Color(0xFFB6C3EC)) } }
    }
    Kid(st, "d-none", 3, Modifier.at(24f, 560f + st.dy).width(342.dp), on = { days(it) && it.a.library.loaded && it.inMonth().isEmpty() }) { T(quiet("*Nothing kept in* ${st.month.format(day("MMMM"))} *yet.*"), 22f, 30f, track = -.015f) }

    Kid(st, "b-list", 2, Modifier.at(24f, 190f).box(342f, st.h + st.foot - 190), on = { it.s == "buckets" }) {
        Column(Modifier.fillMaxSize().verticalScroll(st.scroll("buckets"))) {
            lib.buckets.forEach { b -> Tap(null, { a.go("bucket/${b.id}") }, Modifier.box(342f, 104f), RoundedCornerShape(24.dp), align = Alignment.TopStart) {
                Column(Modifier.padding(top = 22.dp)) { T(b.name, 26f, 34f, Modifier.width(222.dp), track = -.02f, lines = 1, most = 1.15f); T(count(st.of(b.id).size), 16f, 22f, Modifier.padding(top = 2.dp), color = Color.White.copy(alpha = .85f), most = 1.2f) } } }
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
            all.forEachIndexed { j, m -> val p = st.tile(j); Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(p[0], p[1]).box(p[2], p[3]), RoundedCornerShape(28.dp)) {
                BasicText(m.title, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 13.dp), style(16f, 22f).copy(shadow = LIFT), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } }
        } }
    }
    Kid(st, "k-back", 0, on = { it.s in setOf("bucket", "month") }) { Round(Icon.Back, "Back", 16f) { f.back() } }

    val whole = { s: Stage -> s.s == "month" }
    Kid(st, "m-say", 1, Modifier.at(24f, 116f).width(326.dp), on = whole) {
        val all = st.inMonth(); val kept = all.map { it.day }.distinct().size; val most = all.groupingBy { when (it.at.hour) { in 5..11 -> "before noon"; in 12..15 -> "after noon"; in 16..19 -> "after four"; else -> "after dark" } }.eachCount().maxByOrNull { it.value }?.key; val name = st.month.format(day("MMMM"))
        T(if (all.isEmpty()) quiet("$name is quiet. *Nothing kept in it yet.*") else quiet("${number(kept).replaceFirstChar(Char::uppercase)} ${if (kept == 1) "day" else "days"} kept. *$name mostly happened* $most."), 35f, 43f, track = -.025f, most = 1.05f)
    }
    Kid(st, "m-axis", 2, on = whole) { val from = 301f * st.h / 844; val to = 699f * st.h / 844
        for ((text, u) in listOf("6 am" to 0f, "Noon" to 1 / 3f, "Midnight" to 1f)) BasicText(text, Modifier.at(24f, from + (to - from) * u - 11), style(15f, 22f).copy(shadow = Shadow(Color(8, 20, 50, 140), Offset.Zero, 10f))) }
    Kid(st, "m-dots", 3, on = whole) { st.inMonth().forEach { m -> val (x, y) = st.hourSpot(m); if (m.photos.isNotEmpty()) Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(x - 24, y - 24).box(48f, 48f)) { } else Tap("${m.title}, ${whenText(m.at)}", { a.go("memory/${m.id}") }, Modifier.at(x - 24, y - 24).box(48f, 48f)) { Box(Modifier.size(12.dp).background(Color.White, CircleShape)) } } }
}

/* ---------- the letter ---------- */
private val GLASS = Color(30, 20, 40, 87)
@Composable internal fun Modifier.letterDrag(st: Stage): Modifier {
    val scope = rememberCoroutineScope()
    return pointerInput(st) {
        var fling: Job? = null
        awaitEachGesture {
            val pass = PointerEventPass.Initial
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (st.s != "letter" || st.view || st.menu) return@awaitEachGesture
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

@Composable fun LetterPage(f: Flow, tape: Tape) {
    val st = f.st; val a = f.a; val m = st.m; val on = { s: Stage -> s.s == "letter" }
    val mem = st.open; val meta = remember(mem) { mem?.let(::metaText).orEmpty() }
    val gone = st.s == "letter" && mem == null && a.library.loaded
    Kid(st, "l-page", 2, Modifier.fillMaxSize(), true, on) {
        val text = if (mem == null) "" else if (mem.letter == mem.title) "" else mem.letter; val k = min(LocalText.current, 1.6f); val line = 29f * k
        val measurer = rememberTextMeasurer(4); val unit = remember { Density(1f, 1f) }
        val made = remember(text, k) { measurer.measure(text, style(19f * k, line, 500), constraints = Constraints(maxWidth = 342), density = unit) }
        val under = remember(meta, k) { measurer.measure(meta, style(16f * k, 24f * k, 600, Color.White.copy(alpha = .82f)), constraints = Constraints(maxWidth = 342), density = unit) }
        val dots = remember(k) { measurer.measure("…", style(19f * k, line, 500), density = unit) }
        val fits = max(1, ((178f + st.dy - st.ly + if (st.dy > 0) st.dy - st.ly else 0f) / line).toInt()); val long = made.lineCount > fits + 1; val shown = if (long) fits else made.lineCount
        // Cut at the end of a word, with room for the three dots after it.
        val cut = remember(made, shown, long) { if (!long) 0f else { val from = made.getLineStart(shown - 1); var at = made.getLineEnd(shown - 1, true); while (at > from && made.getHorizontalPosition(at, true) > 326) at = text.lastIndexOf(' ', at - 1).coerceAtLeast(from); while (at > from && text[at - 1] in ".,") at--; made.getHorizontalPosition(at, true) } }
        val opens = long || text.isNotEmpty() && mem?.photos?.isNotEmpty() == true
        SideEffect { st.long = long; st.opens = opens; st.pageHeight = 166 + made.size.height + 24 + under.size.height + 56f }
        val base = 456f + st.ly
        Canvas(Modifier.box(390f, 738f + st.dy).semantics { contentDescription = text }.clearAndSetSemantics { contentDescription = "$text $meta"; if (opens) onClick("Read it all") { st.glide(290f); true }; if ((mem?.photos?.size ?: 0) > 1) customActions = listOf(CustomAccessibilityAction("Next photo") { st.turn(1); true }, CustomAccessibilityAction("Photo before") { st.turn(-1); true }) }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(Unit) {
                var gone = 0f
                fun end(turn: Boolean) { st.held = false; m.to("zx", 0f, 8f); if (turn && abs(gone) > 40) st.turn(if (gone < 0) 1 else -1) }
                detectHorizontalDragGestures({ gone = 0f; st.held = true }, { end(true) }, { end(false) }) { change, by -> if (st.reel && !st.view && st.read < 4) { change.consume(); gone += by / density; m.jump("zx", (gone * .1f).coerceIn(-8f, 8f)); st.touch() } }
            }
            .pointerInput(Unit) { detectTapGestures { if (st.menu) st.menu = false else if (it.y / density < 390 + st.ly && st.read < 4) st.look(true) } }) {
            m.tick; m.beat
            val r = if (mem?.photos?.isEmpty() == true) 1f else st.read / 290f; val first = r.coerceAtMost(1f); val hint = max(0f, 1 - first * 7); val e = ((first - .13f) / .42f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            val y = base - first * (290 + st.ly) - max(0f, st.read - 290)
            scale(density, density, Offset.Zero) { translate(24f, y) {
                if (!long) drawText(made) else {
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
    Kid(st, "l-meta", 4, Modifier.at(24f, 682f + st.dy).width(342.dp), true, on = { on(it) && !(it.long && it.dy < -50) }) { Box(if (st.opens) fade else Modifier) { T(meta, 16f, 24f, color = Color.White.copy(alpha = .82f), lines = 2, most = 1.15f) } }
    Kid(st, "l-gone", 2, Modifier.at(24f, 320f).width(342.dp), on = { gone }) { T(quiet("This memory is not here any more. *It may be in the bin.*"), 28f, 36f, track = -.02f) }

    Kid(st, "l-photo", 0, Modifier.fillMaxSize(), on = { on(it) && it.view }) { if (st.view) Viewer(st) }
    Kid(st, "l-many", 0, Modifier.fillMaxWidth().padding(top = (st.h - 60).dp), on = { on(it) && it.view && (it.open?.photos?.size ?: 0) > 1 }) { Box(Modifier.align(Alignment.Center).background(Color(30, 20, 40, 120), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) { T("${st.frame + 1} of ${mem?.photos?.size ?: 1}", 16f, 22f, most = 1.2f) } }

    if (st.menu && st.s == "letter") Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { st.menu = false } })
    Kid(st, "l-back", 0, on = on) { Tap("Back", { f.back() }, Modifier.at(16f, 50f).box(48f, 48f).frost(st, { 16f }, { 50f }, { 24f }, GLASS)) { Glyph(Icon.Back) } }
    Kid(st, "l-share", 0, on = { on(it) && it.open != null }) {
        Tap("Share", { st.menu = !st.menu }, Modifier.at(326f, 50f).box(48f, 48f).graphicsLayer { m.tick; alpha = (1 - m["mn"] * 4).coerceIn(0f, 1f) }.frost(st, { 326f }, { 50f }, { 24f }, GLASS), enabled = !st.menu) { Glyph(Icon.Share) }
        val items = buildList<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, () -> Unit>> {
            if (mem?.photos?.isNotEmpty() == true) add(Triple("Just the photo", Icon.Photo) { st.menu = false; st.solo = true; a.go("share/${mem.id}") })
            add(Triple("Make a card", Icon.Card) { st.menu = false; st.solo = false; a.go("share/${mem!!.id}") }); add(Triple("Change it", Icon.Pen) { st.menu = false; a.go("edit/${mem!!.id}") })
        }
        run { if (m.seen { m["mn"] > .01f } || st.menu) {
            val tall = 16f + 52 * items.size
            Box(Modifier.spot(m, { 374 - (48 + 172 * max(0f, m["mn"])) }, { 50f }, { 48 + 172 * max(0f, m["mn"]) }, { 48 + (tall - 48) * max(0f, m["mn"]) }).graphicsLayer { m.tick; val n = max(0f, m["mn"]); alpha = (n * 6).coerceIn(0f, 1f); clip = true; shape = RoundedCornerShape(((24 + 4 * n) * density)) }
                .frost(st, { 374 - (48 + 172 * max(0f, m["mn"])) }, { 50f }, { 24 + 4 * max(0f, m["mn"]) }, Color(30, 20, 40, 102))) {
                Column(Modifier.at(8f, 8f).graphicsLayer { m.tick; alpha = ((m["mn"] - .45f) * 2.4f).coerceIn(0f, 1f) }) { for ((name, icon, go) in items) Tap(null, go, Modifier.box(204f, 52f), RoundedCornerShape(20.dp), enabled = st.menu, align = Alignment.CenterStart) { Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(icon); T(name, 17f, 24f, lines = 1, most = 1.15f) } } }
            }
        } }
    }
}

/** The photo on its own: pinch, move, double tap, swipe to the next, swipe up to go back to the words. */
@Composable private fun Viewer(st: Stage) {
    val m = st.m
    fun edge(z: Float): Triple<Float, Float, Float> { val p = st.sprites.firstOrNull { it.key == "m:${st.last}" }?.picture?.ratio ?: .8f; val tall = st.h + st.foot; val cw = max(390f, tall * p); return Triple(max(0f, (cw * z - 390) / 2), max(0f, (cw / p * z - tall) / 2), min(1f, 390 / cw * 1.006f)) }
    fun settle(z: Float, x: Float, y: Float) { val q = z.coerceIn(edge(1f).third, 4f); val e = edge(q); m.to("zm", q, 9f); m.to("zx", x.coerceIn(-e.first, e.first), 9f); m.to("zy", y.coerceIn(-e.second, e.second), 9f) }
    val total = st.open?.photos?.size ?: 1
    Box(Modifier.fillMaxSize().semantics { contentDescription = "The photo. Double tap to zoom" }.pointerInput(total) {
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
                "" -> if (at - began < 300) { if (began - tapped < 330) { tapped = 0; val z = if (m["zm"] > 1.1f) 1f else 2.4f; settle(z, if (z == 1f) 0f else (195 - px) * (z - 1), if (z == 1f) 0f else (st.h / 2 - py) * (z - 1)) } else tapped = began }
                else -> settle(m["zm"], m["zx"], m["zy"])
            }
            if (mode.isNotEmpty() || m.spring("zm").goal != 1f) st.touch()
            } finally { st.held = false }
        }
    })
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
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) { for (i in 0..4) { val w by androidx.compose.animation.core.animateFloatAsState(if (i == st.look) 18f else 6f, androidx.compose.animation.core.tween(if (st.still) 0 else 350, easing = androidx.compose.animation.core.CubicBezierEasing(.32f, .72f, 0f, 1f)), label = "dot"); Box(Modifier.size(w.dp, 6.dp).background(Color.White.copy(alpha = .38f + .62f * (w - 6) / 12), CircleShape)) } }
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
