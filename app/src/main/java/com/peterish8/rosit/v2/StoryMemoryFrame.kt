package com.peterish8.rosit.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.*

internal fun Modifier.storyLetterGesture(key: Any, onUp: (() -> Unit)?, onDown: (() -> Unit)?, onStart: () -> Unit = {}): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var distance = 0f
        var tracking = true
        while (tracking) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) tracking = false else {
                val dy = change.positionChange().y
                distance += dy
                if (dy != 0f) onStart()
                tracking = change.pressed
            }
        }
        if (distance < -56f) onUp?.invoke() else if (distance > 56f) onDown?.invoke()
    }
}

/** A collection entry keeps the photo first and the saved words immediately below it. */
@Composable
internal fun StoryMemoryFrame(
    stage: Stage,
    item: StoryItem,
    words: String,
    position: Int,
    count: Int,
    playing: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
    onInteraction: () -> Unit,
    onOpen: () -> Unit,
    onExit: () -> Unit,
) {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val mode = stage.storyMode
    val gestures = Modifier.pointerInput(item.ref, position, count, mode) {
        var x = 0f; var y = 0f
        detectDragGestures(
            onDragStart = { onInteraction() },
            onDrag = { change, amount -> change.consume(); x += amount.x; y += amount.y },
            onDragEnd = {
                if (kotlin.math.abs(y) > kotlin.math.abs(x) && kotlin.math.abs(y) > 56f) {
                    if (y > 0 && mode == 0) stage.storyLook(1)
                    else if (y < 0 && mode == 1) stage.storyLook(0)
                } else if (kotlin.math.abs(x) > 56f) {
                    if (x > 0) previous() else next()
                }
                x = 0f; y = 0f
            },
            onDragCancel = { x = 0f; y = 0f },
        )
    }
    val letterGesture = Modifier.storyLetterGesture(item.ref to position to mode,
        onUp = { if (mode == 0) stage.storyLook(2) },
        onDown = { if (mode == 2) stage.storyLook(0) },
        onStart = onInteraction)
    Box(Modifier.fillMaxSize()) {
        if (item.photo != null) Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().then(if (mode == 1) Modifier.fillMaxHeight() else Modifier.height(470.dp)).then(gestures)
                .semantics { contentDescription = item.title },
        )
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = 80.dp, end = 26.dp, top = 104.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(count) { at ->
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (at <= position) Color.White.copy(alpha = if (at == position && playing) .9f else .66f) else Color.White.copy(alpha = .16f))
                    .semantics { contentDescription = "Memory ${at + 1} of $count" })
            }
        }
        if (mode == 0) Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 404.dp).fillMaxHeight().then(letterGesture)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                T(item.title, 25f, 32f)
                item.date?.let { T(it.format(day("d MMMM yyyy")), 15f, 21f, color = Color.White.copy(alpha = .84f)) }
            }
            if (words.isNotBlank()) T(words, 18f, 27f, weight = 400)
            else T("No words saved with this memory.", 17f, 24f, weight = 400, color = Color.White.copy(alpha = .84f))
            if (item.photo == null && !item.hasVideo) T("This photo isn’t available on this phone.", 15f, 21f, color = Color.White.copy(alpha = .84f))
            if (item.hasVideo) {
                T("Video plays in the memory view.", 15f, 21f, color = Color.White.copy(alpha = .84f))
                RositSecondaryButton("Play video in memory", onOpen, Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RositSecondaryButton("Open photo", { stage.storyLook(1) }, Modifier.weight(1f), enabled = item.photo != null)
                RositSecondaryButton("Read all", { stage.storyLook(2) }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RositSecondaryButton(if (playing) "Pause" else "Play", onPlay, Modifier.weight(1f), enabled = !item.hasVideo)
                RositSecondaryButton("Previous", onPrevious, Modifier.weight(1f), enabled = position > 0)
                RositSecondaryButton("Next", onNext, Modifier.weight(1f), enabled = position < count - 1)
            }
            RositTextButton("Open memory", onOpen)
            RositTextButton("Exit story", onExit)
        }
        if (mode == 1) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RositSecondaryButton("Close photo", { stage.storyLook(0) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RositSecondaryButton("Previous", onPrevious, enabled = position > 0)
                RositSecondaryButton("Next", onNext, enabled = position < count - 1)
            }
        }
    }
}
