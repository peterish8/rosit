package com.peterish8.rosit.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.rise
import kotlin.math.abs

/** How far a finger has to go before a swipe counts. */
private val SWIPE = 40.dp

/** Watches an up or down pull without taking it from what scrolls underneath. */
internal fun Modifier.storyLetterGesture(key: Any, onUp: (() -> Unit)?, onDown: (() -> Unit)?, onStart: () -> Unit = {}): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var across = 0f; var along = 0f
        var tracking = true
        while (tracking) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            if (change == null) tracking = false else {
                val by = change.positionChange()
                across += by.x; along += by.y
                if (by.y != 0f) onStart()
                tracking = change.pressed
            }
        }
        if (abs(along) > abs(across)) { if (along < -SWIPE.toPx()) onUp?.invoke() else if (along > SWIPE.toPx()) onDown?.invoke() }
    }
}

/** A sideways swipe goes one step back or on. */
internal fun Modifier.storyStep(key: Any, onStart: () -> Unit, previous: () -> Unit, next: () -> Unit): Modifier = pointerInput(key) {
    var x = 0f
    detectHorizontalDragGestures(onDragStart = { x = 0f; onStart() }, onDragEnd = { if (x > SWIPE.toPx()) previous() else if (x < -SWIPE.toPx()) next() }) { change, by -> change.consume(); x += by }
}

/** Where the story is: one part for each step, or one line when there are too many to tell apart. */
@Composable private fun StoryProgress(position: Int, count: Int, filled: () -> Float, modifier: Modifier) =
    Box(modifier.height(4.dp).semantics { contentDescription = "${position + 1} of $count"; progressBarRangeInfo = ProgressBarRangeInfo(position + 1f, 1f..count.toFloat().coerceAtLeast(2f)) }.drawBehind {
        val round = CornerRadius(size.height / 2)
        fun part(x: Float, wide: Float, done: Float) {
            drawRoundRect(Color.White.copy(alpha = .22f), Offset(x, 0f), Size(wide, size.height), round)
            if (done > 0f) drawRoundRect(Color.White.copy(alpha = .92f), Offset(x, 0f), Size((wide * done).coerceAtLeast(size.height), size.height), round)
        }
        if (count > 24) return@drawBehind part(0f, size.width, (position + filled()) / count)
        val gap = 5.dp.toPx(); val wide = (size.width - gap * (count - 1)) / count
        repeat(count) { at -> part(at * (wide + gap), wide, if (at < position) 1f else if (at == position) filled() else 0f) }
    })

/** The same places on every page of a story, so the thumb does not have to look for them. */
@Composable internal fun StoryControls(position: Int, count: Int, onPrevious: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier, fill: Color = STORY_GLASS, middle: @Composable () -> Unit) =
    Row(modifier, Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
        val first = position > 0; val last = position >= count - 1
        Tap("Previous", onPrevious, Modifier.size(56.dp), fill = fill, enabled = first) { Glyph(Icon.Back, 24f, if (first) Color.White else STORY_FAINT) }
        middle()
        Tap("Next", onNext, Modifier.size(56.dp), fill = fill, enabled = !last) { Glyph(Icon.Next, 24f, if (last) STORY_FAINT else Color.White) }
    }
private val STORY_GLASS = Color(4, 9, 34, 120)
private val STORY_FAINT = Color.White.copy(alpha = .34f)

/** A story entry: the photo first, the saved words right below it, and its controls where the thumb is. */
@Composable
internal fun StoryMemoryFrame(
    stage: Stage,
    item: StoryItem,
    words: String,
    position: Int,
    count: Int,
    playing: Boolean,
    canPlay: Boolean,
    broken: Boolean,
    filled: () -> Float,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
    onInteraction: () -> Unit,
    onOpen: () -> Unit,
) {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val mode = stage.storyMode
    val shown = item.photo != null && !broken
    val gestures = Modifier.pointerInput(item.ref, position, count, mode, shown) {
        var x = 0f; var y = 0f
        detectDragGestures(
            onDragStart = { onInteraction() },
            onDrag = { change, amount -> change.consume(); x += amount.x; y += amount.y },
            onDragEnd = {
                if (abs(y) > abs(x)) {
                    if (y > SWIPE.toPx() && mode == 0 && shown) stage.storyLook(1)
                    else if (y < -SWIPE.toPx()) stage.storyLook(if (mode == 1) 0 else 2)
                } else if (abs(x) > SWIPE.toPx()) { if (x > 0) previous() else next() }
                x = 0f; y = 0f
            },
            onDragCancel = { x = 0f; y = 0f },
        )
    }.pointerInput(item.ref, mode, shown) { detectTapGestures { onInteraction(); if (mode == 1) stage.storyLook(0) else if (shown) stage.storyLook(1) } }
    Box(Modifier.fillMaxSize()) {
        // The Stage draws the photo; this is where a finger finds it.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().then(if (mode == 1) Modifier.fillMaxHeight() else Modifier.height((404f + stage.ly).dp)).then(gestures)
            .semantics { if (shown) contentDescription = item.title })
        StoryProgress(position, count, filled, Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = 80.dp, end = 26.dp, top = 104.dp))
        if (mode == 0) Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = (404f + stage.ly).dp).fillMaxHeight()
            .storyLetterGesture(item.ref to position, onUp = { stage.storyLook(2) }, onDown = { if (shown) stage.storyLook(1) }, onStart = onInteraction)
            .storyStep(item.ref to position, onInteraction, { previous() }, { next() }).padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = (stage.foot + 26f).dp)) {
            key(item.ref) {
                Column(Modifier.weight(1f).fillMaxWidth().rise(item.ref).fadeOut()) {
                    T(item.title, 25f, 32f, lines = 3)
                    item.date?.let { T(it.format(day(WHOLE_DATE)), 15f, 21f, color = SOFT) }
                    Spacer(Modifier.height(12.dp))
                    val note = when {
                        item.ref.startsWith("missing:") -> "It may have been removed. The rest of the story is still here."
                        broken -> "This photo can’t be opened on this phone."
                        item.lost -> "This photo isn’t available on this phone."
                        item.hasVideo -> "The video plays when you open the memory."
                        else -> null
                    }
                    if (note != null) T(note, 16f, 23f, Modifier.padding(bottom = 10.dp), color = SOFT)
                    if (words.isNotBlank()) T(words, 18f, 27f, weight = 400)
                    else if (note == null) T("No words saved with this memory.", 17f, 24f, weight = 400, color = SOFT)
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
                if (shown) Chip("Open photo", false, side = 11.dp) { onInteraction(); stage.storyLook(1) }
                if (words.isNotBlank()) Chip("Read all", false, side = 11.dp) { onInteraction(); stage.storyLook(2) }
                if (item.route != null) Chip(if (item.hasVideo) "Play video in memory" else "Open memory", item.hasVideo, side = 11.dp, onClick = onOpen)
            }
            StoryControls(position, count, onPrevious, onNext, Modifier.align(Alignment.CenterHorizontally)) {
                if (canPlay) Tap(if (playing) "Pause" else "Play", onPlay, Modifier.size(64.dp), fill = Color.White) { Glyph(if (playing) Icon.Pause else Icon.Play, 28f, WHITE_INK) }
                else T("${position + 1} of $count", 16f, 22f, Modifier.width(64.dp), color = SOFT, lines = 1, most = 1.1f, tabular = true, align = TextAlign.Center)
            }
        }
        if (mode == 1) StoryControls(position, count, onPrevious, onNext, Modifier.align(Alignment.BottomCenter).padding(bottom = (stage.foot + 26f).dp)) {
            Tap("Close photo", { stage.storyLook(0) }, Modifier.size(64.dp), fill = Color.White) { Glyph(Icon.Close, 26f, WHITE_INK) }
        }
    }
}

/** What does not fit goes softly out of sight instead of being cut; pulling up shows the rest. */
private fun Modifier.fadeOut() = clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val from = size.height - 44.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, size.height), Offset(0f, from), Size(size.width, size.height - from), blendMode = BlendMode.DstIn)
}.wrapContentHeight(Alignment.Top, unbounded = true)

/** Every word of the entry, on its own page. */
@Composable internal fun StoryFullLetter(
    stage: Stage, item: StoryItem, words: String, position: Int, count: Int,
    close: () -> Unit, previous: () -> Unit, next: () -> Unit,
) = Box(Modifier.fillMaxSize().background(Color(4, 7, 26)).storyStep(item.ref to position, {}, previous, next)) {
    // Another memory starts at its first line, not where the last one was left.
    key(item.ref) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().storyLetterGesture(item.ref to position, onUp = null, onDown = { if (scroll.value == 0) close() }).verticalScroll(scroll)
            .padding(start = 26.dp, end = 26.dp, top = 122.dp, bottom = (stage.foot + 122f).dp).rise(item.ref), Arrangement.spacedBy(14.dp)) {
            T(item.title, 27f, 35f)
            item.date?.let { T(it.format(day(WHOLE_DATE)), 16f, 22f, color = NIGHT_META) }
            if (words.isBlank()) T("No words saved with this memory.", 18f, 27f, weight = 400, color = NIGHT_META)
            else T(words, 20f, 30f, weight = 400)
        }
    }
    Box(Modifier.fillMaxWidth().height(112.dp).background(Brush.verticalGradient(0f to Color(4, 7, 26), .84f to Color(4, 7, 26), 1f to Color(4, 7, 26, 0))))
    Round(Icon.Back, "Back to story", 16f, onClick = close)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((stage.foot + 124f).dp).background(Brush.verticalGradient(0f to Color(4, 7, 26, 0), .34f to Color(4, 7, 26))))
    StoryControls(position, count, previous, next, Modifier.align(Alignment.BottomCenter).padding(bottom = (stage.foot + 26f).dp), Color.White.copy(alpha = .13f)) {
        T("${position + 1} of $count", 16f, 22f, Modifier.width(64.dp), color = NIGHT_META, lines = 1, most = 1.1f, tabular = true, align = TextAlign.Center)
    }
}
