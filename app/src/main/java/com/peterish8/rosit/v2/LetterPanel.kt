package com.peterish8.rosit.v2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What the glass can turn into. */
const val MENU = "menu"; const val SHARE = "share"; const val EDIT = "edit"; const val DATE = "date"; const val DIAL = "dial"; const val PS = "ps"
private const val ORDER = "order"
private const val LISTEN = "listen"
internal val MENUS = setOf(MENU, SHARE, EDIT, LISTEN, ORDER)
private const val WIDE = 358f
private const val DIAL_TALL = 236f
private const val FIRST_YEAR = 1950
private fun weeksOf(m: YearMonth) = (m.atDay(1).dayOfWeek.value - 1 + m.lengthOfMonth() + 6) / 7
private fun tall(m: YearMonth) = 158f + 48 * weeksOf(m)

/** The three dots, and the glass they open into. The same glass grows into the calendar and the slider, and lets the P.S. out of its own small button. */
@Composable fun LetterPanel(f: Flow, today: LocalDate, tape: Tape) {
    val st = f.st; val a = f.a; val m = st.m; val mem = st.open; val on = { s: Stage -> s.s == "letter" }
    val ps = held(mem?.ps?.isNotEmpty() == true, mem?.ps).orEmpty(); val k = min(LocalText.current, 1.4f)
    val measurer = rememberTextMeasurer(2)
    val psTall = remember(ps, k) { min(440f, measurer.measure(ps, style(18f * k, 27f * k, 500), constraints = Constraints(maxWidth = 310), density = Density(1f, 1f)).size.height + 92f) }
    var picked by remember(mem?.id, st.shown) { mutableStateOf(mem?.day ?: today) }; var month by remember(mem?.id, st.shown) { mutableStateOf(YearMonth.from(picked)) }; var step by remember(mem?.id, st.shown) { mutableIntStateOf(0) }
    fun open(to: String) = st.show(to, when (to) { DATE -> tall(month); DIAL -> DIAL_TALL; PS -> psTall; SHARE -> if (mem?.photos.isNullOrEmpty()) 172f else 224f; EDIT -> if (st.reel) 380f else 328f; ORDER -> 224f; LISTEN -> 224f; else -> if (mem?.voice == null) 224f else 276f })
    fun save() { val it = mem ?: return; st.menu = false; if (picked != it.day) a.redate(it, picked) }

    Kid(st, "l-ps", 0, on = { on(it) && it.open?.ps?.isNotEmpty() == true }) {
        Tap("P.S. Read what was added later", { open(PS) }, Modifier.at(250f, 50f).box(64f, 48f).graphicsLayer { m.tick; alpha = if (st.panel == PS) (1 - m["mn"] * 4).coerceIn(0f, 1f) else 1f }.frost(st, { 250f }, { 50f }, { 24f }, GLASS), RoundedCornerShape(24.dp), enabled = !st.menu) { T("P.S.", 16f, 22f, lines = 1, most = 1.15f) } }
    Kid(st, "l-share", 0, on = { on(it) && it.open != null }) {
        val card = { st.menu = false; st.solo = false; a.go("share/${mem?.id}") }; val pictured = mem?.photos?.isNotEmpty() == true
        val menu = listOfNotNull(
            Item("Share", Icon.Share, true) { open(SHARE) },
            Item("Edit", Icon.Pen, true) { open(EDIT) },
            Item("Move or copy", Icon.Bucket) { st.menu = false; a.go("file/${mem?.id}") },
            if (mem?.voice != null) Item("Listen", Icon.Play, true) { open(LISTEN) } else null,
            Item("Delete", Icon.Trash, ink = Color(0xFFFF7A72)) { st.menu = false; st.sure = true })
        val share = listOfNotNull(
            if (pictured) Item("Just the photo", Icon.Photo) { st.menu = false; st.solo = true; a.go("share/${mem?.id}") } else null,
            Item("As a card", Icon.Card, go = card),
            Item("Save text file", Icon.Pen) { st.menu = false; mem?.let { f.exportLetter(it.id) } })
        val edit = listOfNotNull(
            Item("Words and P.S.", Icon.Pen) { st.menu = false; a.go("edit/${mem?.id}") },
            Item("Add photos", Icon.Plus) { st.menu = false; mem?.let { f.openMore(it.id) } },
            Item("Add videos", Icon.Play) { st.menu = false; mem?.let { f.openVideos(it.id) } },
            if (st.reel) Item("Photo order", Icon.Photo, true) { open(ORDER) } else null,
            Item("Change the day", Icon.Calendar) { open(DATE) },
            Item(if (mem?.id in a.library.excluded) "Suggest again" else "Skip in rotation", Icon.Home) {
                st.menu = false
                mem?.let { a.excludeFromRotation(it.id, it.id !in a.library.excluded) }
            })
        Tap("More", { open(MENU) }, Modifier.at(326f, 50f).box(48f, 48f).graphicsLayer { m.tick; alpha = if (st.panel == PS) 1f else (1 - m["mn"] * 4).coerceIn(0f, 1f) }.frost(st, { 326f }, { 50f }, { 24f }, GLASS), enabled = !st.menu) { Glyph(Icon.More) }
        if (m.seen { m["mn"] > .01f } || st.menu) {
            fun n() = max(0f, m["mn"])
            fun small() = if (st.panel == PS) 64f else 48f
            fun w() = small() + (m["mw"] - small()) * n()
            fun left() = 374f - (if (st.panel == PS) 60f * (1 - n()) else 0f) - w()
            Box(Modifier.spot(m, ::left, { 50f }, ::w, { 48 + (m["mh"] - 48) * n() }).graphicsLayer { m.tick; alpha = (n() * 6).coerceIn(0f, 1f); clip = true; shape = RoundedCornerShape((24 + 4 * n()) * density) }
                .background(Color(st.open?.tint ?: DEFAULT_TINT)).frost(st, ::left, { 50f }, { 24 + 4 * n() }, Color(30, 20, 40, 130))) {
                CompositionLocalProvider(LocalLive provides st.menu) { Turn(st.panel, st.still, Modifier.graphicsLayer { m.tick; alpha = ((n() - .45f) * 2.4f).coerceIn(0f, 1f) }) { panel -> when (panel) {
                    DATE -> Calendar(month, picked, today, picked != mem?.day, { month = it; st.show(DATE, tall(it)) }, { picked = it }, { open(EDIT) }, { step = 0; open(DIAL) }, ::save)
                    DIAL -> Dials(step, picked, today, st.still, { picked = it }, { if (step == 0) { month = YearMonth.from(picked); open(DATE) } else step-- }, { if (step < 2) step++ else save() })
                    PS -> Box(Modifier.requiredSize(WIDE.dp, psTall.dp)) {
                        T("P.S.", 18f, 26f, Modifier.at(24f, 19f), color = SOFT, lines = 1, most = 1.15f)
                        Tap("Close", { st.menu = false }, Modifier.at(304f, 6f).box(48f, 48f), enabled = st.menu) { Glyph(Icon.Close) }
                        Box(Modifier.at(24f, 62f).size(310.dp, (psTall - 86).dp).verticalScroll(rememberScrollState())) { T(ps, 18f, 27f, weight = 500, most = 1.4f) }
                    }
                    ORDER -> {
                        val index = st.frame
                        val end = (mem?.photos?.size ?: 1) - 1
                        fun move(to: Int) {
                            st.menu = false
                            st.touch()
                            mem?.let { a.movePhoto(it, index, to) }
                            st.frame = to.coerceIn(0, end.coerceAtLeast(0))
                        }
                        Rows("Photo ${index + 1}", listOfNotNull(
                            if (index > 0) Item("Use as cover", Icon.Photo) { move(0) } else null,
                            if (index > 1) Item("Move earlier", Icon.Back) { move(index - 1) } else null,
                            if (index < end) Item("Move later", Icon.Next) { move(index + 1) } else null
                        ), st.menu) { open(EDIT) }
                    }
                    LISTEN -> Rows("Listen", listOf(
                        Item("Back 10 sec", Icon.Back) { tape.skip(-10) },
                        Item("Ahead 10 sec", Icon.Next) { tape.skip(10) },
                        Item("Speed ${tape.speed}x", Icon.Play) { tape.changeSpeed() }
                    ), st.menu) { open(MENU) }
                    SHARE -> Rows("Share", share, st.menu) { open(MENU) }
                    EDIT -> Rows("Edit", edit, st.menu) { open(MENU) }
                    else -> Column(Modifier.padding(8.dp)) {
                        menu.forEach { Line(it, st.menu) }
                    }
                } } }
            }
        }
    }
}

/** One thing leaves before the next comes, so their words are never on top of each other. */
@Composable internal fun <T> Turn(what: T, still: Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val come = ms(200); val wait = ms(100); val go = ms(90)
    AnimatedContent(what, modifier, { ((if (still) EnterTransition.None else fadeIn(tween(come, wait))) togetherWith (if (still) ExitTransition.None else fadeOut(tween(go)))) using null }, label = "turn") { content(it) }
}
private class Item(val name: String, val icon: ImageVector, val more: Boolean = false, val ink: Color = Color.White, val go: () -> Unit)
@Composable private fun Line(row: Item, live: Boolean) = Tap(null, row.go, Modifier.box(204f, 52f), RoundedCornerShape(20.dp), enabled = live, align = Alignment.CenterStart) {
    Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(row.icon, color = row.ink); T(row.name, 17f, 24f, color = row.ink, lines = 1, most = 1.15f) }
    if (row.more) Glyph(Icon.Next, 16f, SOFT, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
}
/** The few things behind one line of the menu, with the way back on top. */
@Composable private fun Rows(name: String, rows: List<Item>, live: Boolean, back: () -> Unit) = Column(Modifier.padding(8.dp)) {
    Tap("Back to the menu", back, Modifier.box(204f, 52f), RoundedCornerShape(20.dp), enabled = live, align = Alignment.CenterStart) { Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(Icon.Back, color = SOFT); T(name, 17f, 24f, color = SOFT, lines = 1, most = 1.15f) } }
    rows.forEach { Line(it, live) }
}
@Composable private fun White(text: String, modifier: Modifier, enabled: Boolean = true, go: () -> Unit) =
    Tap(null, go, modifier.box(96f, 48f).graphicsLayer { alpha = if (enabled) 1f else .35f }, RoundedCornerShape(24.dp), Color.White, enabled = enabled) { T(text, 17f, 24f, color = WHITE_INK, lines = 1, most = 1.15f) }
private fun said(d: LocalDate) = d.format(day("EE d MMM yyyy"))

/** One month. Swiped sideways it turns; its name opens the slider for days that are far away. */
@Composable private fun Calendar(month: YearMonth, picked: LocalDate, today: LocalDate, changed: Boolean, turn: (YearMonth) -> Unit, pick: (LocalDate) -> Unit, back: () -> Unit, dial: () -> Unit, save: () -> Unit) {
    val last = month >= YearMonth.from(today); val high = tall(month)
    Box(Modifier.requiredSize(WIDE.dp, high.dp).pointerInput(month) { var x = 0f; detectHorizontalDragGestures({ x = 0f }, { if (abs(x) > 56 * density) { if (x > 0) turn(month.minusMonths(1)) else if (!last) turn(month.plusMonths(1)) } }) { c, by -> c.consume(); x += by } }) {
        Tap("Back to Edit", back, Modifier.at(6f, 6f).box(48f, 48f)) { Glyph(Icon.Back) }
        Tap("${month.format(day("MMMM yyyy"))}. Choose the year, the month and the day", dial, Modifier.at(54f, 6f).height(48.dp), RoundedCornerShape(24.dp)) { Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { T(month.format(day("MMMM yyyy")), 18f, 26f, lines = 1, most = 1.1f); Glyph(Icon.Down, 18f) } }
        Tap("The month before", { turn(month.minusMonths(1)) }, Modifier.at(256f, 6f).box(48f, 48f)) { Glyph(Icon.Back, 20f) }
        Tap("The month after", { turn(month.plusMonths(1)) }, Modifier.at(304f, 6f).box(48f, 48f).graphicsLayer { alpha = if (last) .3f else 1f }, enabled = !last) { Glyph(Icon.Next, 20f) }
        for (i in 0..6) Box(Modifier.at(7.5f + 49 * i, 58f).box(49f, 22f), Alignment.Center) { T(java.time.DayOfWeek.of(i + 1).getDisplayName(TextStyle.NARROW, Locale.getDefault()), 13f, 18f, color = SOFT, lines = 1, most = 1.1f) }
        for (n in 1..month.lengthOfMonth()) { val d = month.atDay(n); val i = month.atDay(1).dayOfWeek.value - 2 + n; val on = d == picked; val ahead = d > today
            Tap(d.format(day("d MMMM yyyy")), { pick(d) }, Modifier.at(7.5f + 49 * (i % 7), 82f + 48 * (i / 7)).box(49f, 48f), enabled = !ahead, chosen = on) { Box(Modifier.size(40.dp).background(if (on) Color.White else Color.Transparent, CircleShape), Alignment.Center) { T("$n", 17f, 22f, weight = if (on) 600 else 500, color = if (on) WHITE_INK else if (ahead) Color.White.copy(alpha = .3f) else Color.White, most = 1.05f) } } }
        T(said(picked), 17f, 24f, Modifier.at(24f, high - 48).width(210.dp), lines = 1, most = 1.15f)
        White("Save", Modifier.at(246f, high - 60), changed, save)
    }
}

/** The year, then the month, then the day, one after the other. */
@Composable private fun Dials(step: Int, picked: LocalDate, today: LocalDate, still: Boolean, pick: (LocalDate) -> Unit, back: () -> Unit, next: () -> Unit) = Box(Modifier.requiredSize(WIDE.dp, DIAL_TALL.dp)) {
    // The list of years stays the same while a finger is on it.
    val first = remember { min(FIRST_YEAR, picked.year) }
    fun put(y: Int, mo: Int, d: Int) { val at = YearMonth.of(y, mo).coerceAtMost(YearMonth.from(today)); pick(at.atDay(d.coerceAtMost(at.lengthOfMonth())).coerceAtMost(today)) }
    Tap(if (step == 0) "Back to the calendar" else "One step back", back, Modifier.at(6f, 6f).box(48f, 48f)) { Glyph(Icon.Back) }
    T(listOf("Which year?", "Which month?", "Which day?")[step], 18f, 26f, Modifier.at(62f, 17f), lines = 1, most = 1.15f)
    Turn(step, still, Modifier.at(0f, 68f)) { s -> when (s) {
        0 -> Dial("Year", remember(today.year) { (first..today.year).map(Int::toString) }, picked.year - first, 92f, still) { put(first + it, picked.monthValue, picked.dayOfMonth) }
        1 -> Dial("Month", remember(picked.year) { (1..if (picked.year == today.year) today.monthValue else 12).map { Month.of(it).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()) } }, picked.monthValue - 1, 136f, still) { put(picked.year, it + 1, picked.dayOfMonth) }
        else -> Dial("Day", remember(picked.year, picked.month) { (1..if (YearMonth.from(picked) == YearMonth.from(today)) today.dayOfMonth else picked.lengthOfMonth()).map(Int::toString) }, picked.dayOfMonth - 1, 68f, still) { put(picked.year, picked.monthValue, it + 1) }
    } }
    T(said(picked), 17f, 24f, Modifier.at(24f, DIAL_TALL - 48).width(210.dp), color = SOFT, lines = 1, most = 1.15f)
    White(if (step < 2) "Next" else "Save", Modifier.at(246f, DIAL_TALL - 60), go = next)
}

/** A row of names that slides under a window and always stops on one of them. */
@Composable private fun Dial(label: String, names: List<String>, at: Int, gap: Float, still: Boolean, put: (Int) -> Unit) {
    val scope = rememberCoroutineScope(); val pace = LocalPace.current; val x = remember(names) { Animatable(at.toFloat()) }
    fun go(to: Int) { val n = to.coerceIn(names.indices); put(n); scope.launch { if (still) x.snapTo(n.toFloat()) else x.animateTo(n.toFloat(), bounce(.86f, 220f, pace)) } }
    val drag = rememberDraggableState { by -> scope.launch { x.snapTo((x.value - by).coerceIn(-.4f, names.lastIndex + .4f)) } }
    Box(Modifier.box(WIDE, 84f).clipToBounds()
        .clearAndSetSemantics { contentDescription = label; stateDescription = names.getOrElse(at) { "" }; progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..max(1, names.lastIndex).toFloat(), max(0, names.size - 2)); setProgress { go(it.roundToInt()); true } }
        .pointerInput(names) { detectTapGestures { go((x.value + (it.x / density - WIDE / 2) / gap).roundToInt()) } }
        .pointerInput(names) {
            val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
            fun stop() { go((x.value - (speed.calculateVelocity().x / density / gap * .22f).coerceIn(-14f, 14f)).roundToInt()) }
            detectHorizontalDragGestures({ speed.resetTracking() }, { stop() }, { stop() }) { c, by -> c.consume(); speed.addPosition(c.uptimeMillis, c.position); drag.dispatchRawDelta(by / density / gap) }
        }, Alignment.Center) {
        Box(Modifier.box(gap - 4, 60f).background(Color.White.copy(alpha = .14f), RoundedCornerShape(22.dp)))
        val near = x.value.roundToInt()
        for (i in max(0, near - 3)..min(names.lastIndex, near + 3)) Box(Modifier.box(gap, 60f).graphicsLayer { val off = i - x.value; translationX = off * gap * density; val k = 1 - .22f * abs(off).coerceAtMost(1f); scaleX = k; scaleY = k; alpha = (1 - .42f * abs(off)).coerceIn(0f, 1f) }, Alignment.Center) { T(names[i], 24f, 32f, track = -.01f, lines = 1, most = 1.05f, tabular = true) }
    }
}
