package com.peterish8.rosit.v2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** The one stage, for pages that lie over it. */
internal val LocalStage = staticCompositionLocalOf<Stage?> { null }
internal val ROSE = Color(0xFFFF7A72)
/** Night glass, for a menu with no photo behind it. */
private val DARK = Color(34, 38, 74, 250)

/* ---------- the glass a round button opens into ---------- */
/** One line of it. [rows] are the lines behind this one, and [chosen] marks the one that is on. */
class Item(val name: String, val icon: ImageVector? = null, val more: Boolean = false, val ink: Color = Color.White, val chosen: Boolean? = null, val rows: List<Item>? = null, val go: () -> Unit = {})
class Options(val at: Pose, val rows: List<Item>)
internal fun tallOf(lines: Int) = 16f + 52 * lines

/** It grows out of a button of [small] and back into it. [left] and [top] are told how wide and tall it is now. */
@Composable internal fun Glass(st: Stage, small: () -> Float, left: (Float) -> Float, top: (Float) -> Float, under: Color, over: Color, content: @Composable (String) -> Unit) {
    val m = st.m
    fun n() = max(0f, m["mn"])
    fun w() = small() + (m["mw"] - small()) * n()
    fun h() = 48 + (m["mh"] - 48) * n()
    Box(Modifier.spot(m, { left(w()) }, { top(h()) }, ::w, ::h).graphicsLayer { m.tick; alpha = (n() * 6).coerceIn(0f, 1f); clip = true; shape = RoundedCornerShape((24 + 4 * n()) * density) }
        .background(under).frost(st, { left(w()) }, { top(h()) }, { 24 + 4 * n() }, over)) {
        CompositionLocalProvider(LocalLive provides st.menu) { Turn(st.panel, st.still, Modifier.graphicsLayer { m.tick; alpha = ((n() - .45f) * 2.4f).coerceIn(0f, 1f) }, content) }
    }
}
/** The lines of a menu, or the ones behind the line that was touched. */
@Composable internal fun Choices(st: Stage, all: List<Item>, panel: String) {
    val inside = all.firstOrNull { it.name == panel }?.rows
    if (inside != null) Rows(panel, inside, st.menu) { st.show(MENU, tallOf(all.size)) }
    else Column(Modifier.padding(8.dp)) { all.forEach { row -> Line(row, st.menu) { if (row.rows != null) st.show(row.name, tallOf(row.rows.size + 1)) else row.go() } } }
}
/** One thing leaves before the next comes, so their words are never on top of each other. */
@Composable internal fun <T> Turn(what: T, still: Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val come = ms(200); val wait = ms(100); val go = ms(90)
    AnimatedContent(what, modifier, { ((if (still) EnterTransition.None else fadeIn(tween(come, wait))) togetherWith (if (still) ExitTransition.None else fadeOut(tween(go)))) using null }, label = "turn") { content(it) }
}
@Composable private fun Line(row: Item, live: Boolean, go: () -> Unit = row.go) = Tap(null, go, Modifier.box(204f, 52f), RoundedCornerShape(20.dp), enabled = live, chosen = row.chosen, align = Alignment.CenterStart) {
    Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { row.icon?.let { Glyph(it, color = row.ink) }; T(row.name, 17f, 24f, color = row.ink, lines = 1, most = 1.15f) }
    if (row.more || row.rows != null) Glyph(Icon.Next, 16f, SOFT, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
    if (row.chosen == true) Glyph(Icon.Check, 18f, SOFT, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
}
/** The few things behind one line of the menu, with the way back on top. */
@Composable internal fun Rows(name: String, rows: List<Item>, live: Boolean, back: () -> Unit) = Column(Modifier.padding(8.dp)) {
    Tap("Back to the menu", back, Modifier.box(204f, 52f), RoundedCornerShape(20.dp), enabled = live, align = Alignment.CenterStart) { Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(Icon.Back, color = SOFT); T(name, 17f, 24f, color = SOFT, lines = 1, most = 1.15f) } }
    rows.forEach { Line(it, live) }
}
/** The same glass over a conversation. It opens into the screen from whichever corner its button is in. */
@Composable internal fun OptionsPage(st: Stage) {
    val now = st.options ?: return; val m = st.m
    if (st.s != "shared" || !(m.seen { m["mn"] > .01f } || st.menu)) return
    if (st.menu) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { st.menu = false } })
    val at = now.at
    Glass(st, { at.w }, { if (at.x > 195) at.x + at.w - it else at.x }, { if (at.y > st.h / 2) at.y + at.h - it else at.y }, Color.Transparent, DARK) { Choices(st, now.rows, it) }
}

/* ---------- one question ---------- */
/** What the app's own sheet asks. [close] is anything but yes; without a [yes] it only tells. */
class Ask(val title: String, val text: String, val yes: String?, val no: String = "Cancel", val red: Boolean = false, val ready: Boolean = true, val more: (@Composable ColumnScope.() -> Unit)? = null,
    val close: () -> Unit, val run: () -> Unit, val noRun: (() -> Unit)? = null)

/** The sheet of one question: what it asks, and its two answers. */
@Composable internal fun AskCard(title: String, text: String, modifier: Modifier = Modifier, more: (@Composable ColumnScope.() -> Unit)? = null, answers: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().background(Color(34, 24, 44, 252), RoundedCornerShape(30.dp)).pointerInput(Unit) { detectTapGestures { } }.padding(24.dp)) {
        T(title, 25f, 33f, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, track = -.02f, most = 1.2f)
        // The answers are always in sight; what does not fit above them scrolls.
        if (text.isNotEmpty() || more != null) Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
            if (text.isNotEmpty()) T(text, 17f, 25f, Modifier.padding(top = 8.dp), color = SOFT, most = 1.4f)
            more?.invoke(this)
        }
        answers()
    }

@Composable internal fun AskPage(st: Stage) {
    val now = held(st.ask != null, st.ask); val on = { s: Stage -> s.ask != null }
    val focus = LocalFocusManager.current; LaunchedEffect(st.ask != null) { if (st.ask != null) focus.clearFocus() }
    val keys = WindowInsets.ime.getBottom(LocalDensity.current) / st.density
    Kid(st, "ask-veil", 0, Modifier.fillMaxSize(), on = on) { Box(Modifier.fillMaxSize().background(Color(4, 6, 20, 140)).pointerInput(Unit) { detectTapGestures { st.ask?.close?.invoke() } }) }
    Kid(st, "ask", 0, Modifier.fillMaxSize(), on = on) { if (now != null) Box(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = (max(st.foot, keys) + 24).dp), Alignment.Center) {
        AskCard(now.title, now.text, more = now.more) {
            @Composable fun No(modifier: Modifier) = Tap(null, { now.noRun?.invoke() ?: now.close() }, modifier.heightIn(min = 56.dp), RoundedCornerShape(28.dp), Color.White.copy(alpha = .14f)) { T(now.no, 18f, 26f, lines = 1, most = 1.2f) }
            @Composable fun Yes(modifier: Modifier) = now.yes?.let { yes -> Tap(null, now.run, modifier.heightIn(min = 56.dp), RoundedCornerShape(28.dp), if (!now.ready) Color.White.copy(alpha = .1f) else if (now.red) RED.copy(alpha = .85f) else Color.White, enabled = now.ready) {
                T(yes, 18f, 26f, color = if (!now.ready) DIM else if (now.red) Color.White else WHITE_INK, lines = 1, most = 1.2f) } }
            // Side by side when both can be read on one line, otherwise one above the other.
            if (now.yes == null) No(Modifier.padding(top = 22.dp).fillMaxWidth())
            else if (max(now.yes.length, now.no.length) * min(LocalText.current, 1.2f) > 15) Column(Modifier.padding(top = 22.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Yes(Modifier.fillMaxWidth()); No(Modifier.fillMaxWidth()) }
            else Row(Modifier.padding(top = 22.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { No(Modifier.weight(1f)); Yes(Modifier.weight(1f)) }
        }
    } }
}

/** Called like a dialog: the sheet is there for as long as this is. */
@Composable internal fun Question(title: String, text: String = "", yes: String? = null, no: String = "Cancel", red: Boolean = false, ready: Boolean = true, close: () -> Unit, run: () -> Unit = {}, more: (@Composable ColumnScope.() -> Unit)? = null) {
    val st = LocalStage.current ?: return
    val now = Ask(title, text, yes, no, red, ready, more, close = close, run = run); val mine = remember { arrayOfNulls<Ask>(1) }
    SideEffect { mine[0] = now; st.ask = now }
    DisposableEffect(st) { onDispose { if (st.ask === mine[0]) st.ask = null } }
}
