package com.peterish8.rosit.v2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import java.time.*

@Composable internal fun JournalPage(f: Flow, today: LocalDate) {
    val st = f.st
    val pages = rememberSaveableStateHolder()
    val date = remember(st.s, st.id) { if (st.s == "journal") runCatching { LocalDate.parse(st.id) }.getOrNull() else null }
    val active = st.s == "journal" && date != null
    val selected = held(active, date) ?: return
    pages.SaveableStateProvider(selected.toString()) { JournalDay(f, selected, today, active) }
}

@Composable private fun JournalDay(f: Flow, selected: LocalDate, today: LocalDate, active: Boolean) {
    val st = f.st
    val a = f.a
    var journal by rememberSaveable { mutableStateOf(true) }
    var thoughtId by rememberSaveable { mutableStateOf<String?>(null) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(selected).toString()) }
    val month = YearMonth.parse(monthText)
    val moments = rememberLazyListState()
    var details by remember { mutableStateOf<String?>(null) }
    val lib = a.library
    val entries = remember(lib, selected, journal) {
        if (journal) lib.memories.filter { lib.journals[it.id]?.day == selected.toString() }
            .sortedBy { lib.journals[it.id]?.created }
        else lib.memories.filter { it.id !in lib.journals && it.day == selected }.sortedBy { it.at }
    }
    val drafts = remember(lib, selected) { lib.drafts.filter { it.draft.journal?.day == selected.toString() } }
    LaunchedEffect(active, entries, st.journalFocus) {
        val id = st.journalFocus
        if (active && id != null && entries.any { it.id == id }) {
            thoughtId = id
            st.journalFocus = null
        }
    }
    val thought = entries.firstOrNull { it.id == thoughtId } ?: entries.firstOrNull()
    BackHandler(active && calendar) { calendar = false }
    Sheet(st, "journal", selected.format(day("d MMMM yyyy")), top = 114f,
        back = { if (calendar) calendar = false else a.back() }, headerAction = {
            Round(if (calendar) Icon.Close else Icon.Calendar, if (calendar) "Close calendar" else "Calendar", 326f) {
                calendar = !calendar
            }
        }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
            val motion: FiniteAnimationSpec<IntSize> =
                if (st.still) snap() else bounce(.88f, 420f, st.m.pace)
            AnimatedVisibility(calendar, enter = expandVertically(motion, expandFrom = Alignment.Top),
                exit = shrinkVertically(motion, shrinkTowards = Alignment.Top)) {
                val saved = remember(lib) { lib.memories.map { lib.journals[it.id]?.day ?: it.day.toString() }.toSet() }
                val pending = remember(lib) { lib.drafts.mapNotNull { it.draft.journal?.day }.toSet() }
                val first = month.atDay(1).dayOfWeek.value - 1
                Column(Modifier.fillMaxWidth().heightIn(max = (st.h - 365f).coerceAtLeast(124f).dp)
                    .verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Tap("Previous month", { monthText = month.minusMonths(1).toString() }, Modifier.size(48.dp)) {
                            Glyph(Icon.Back, 20f)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            T(month.format(day("MMMM yyyy")), 18f, 25f, color = SOFT)
                        }
                        Box(Modifier.size(48.dp)) {
                            if (month < YearMonth.from(today)) Tap("Next month", { monthText = month.plusMonths(1).toString() },
                                Modifier.fillMaxSize()) { Glyph(Icon.Next, 20f) }
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        DayOfWeek.entries.forEach {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                T(it.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()),
                                    14f, 22f, color = SOFT)
                            }
                        }
                    }
                    repeat((first + month.lengthOfMonth() + 6) / 7) { week ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { weekday ->
                                val n = week * 7 + weekday - first + 1
                                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                                    if (n in 1..month.lengthOfMonth()) {
                                        val date = month.atDay(n)
                                        val kept = date.toString() in saved
                                        val unfinished = date.toString() in pending
                                        val label = date.format(day("d MMMM yyyy")) +
                                            (if (kept) ", saved" else "") + (if (unfinished) ", unfinished thought" else "")
                                        Tap(label, {
                                            calendar = false
                                            if (date != selected) a.swap("journal/$date")
                                        }, Modifier.fillMaxSize(), RoundedCornerShape(24.dp),
                                            if (date == selected) Color.White.copy(.18f) else Color.Transparent,
                                            chosen = date == selected, enabled = date <= today) {
                                            T(n.toString(), 16f, 22f, color = if (date <= today) Color.White else SOFT)
                                            if (kept || unfinished) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                                                .size(4.dp).background(if (unfinished) Color(0xFFFFD6AF) else SOFT, RoundedCornerShape(2.dp)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Journal", "Memories").forEachIndexed { i, name ->
                    val chosen = journal == (i == 0)
                    Tap(name, { journal = i == 0 }, Modifier.weight(1f).heightIn(min = 50.dp),
                        RoundedCornerShape(25.dp), if (chosen) Color.White.copy(.18f) else Color.Transparent, chosen = chosen) {
                        T(name, 17f, 24f, color = if (chosen) Color.White else SOFT, most = 1.35f)
                    }
                }
                Tap("Suggested photos", { a.go("suggested/$selected") }, Modifier.size(48.dp)) { Glyph(Icon.Photo, 20f, SOFT) }
            }
            if (journal && entries.size > 1) {
                val times = rememberLazyListState()
                LaunchedEffect(thought?.id, entries) {
                    val index = entries.indexOf(thought)
                    if (index >= 0 && times.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                        times.scrollToItem(index)
                    }
                }
                LazyRow(Modifier.fillMaxWidth(), state = times, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                        val label = journalStamp(entry, lib, selected)
                        val chosen = thought?.id == entry.id
                        Tap("Thought ${index + 1}, $label", { thoughtId = entry.id },
                            Modifier.heightIn(min = 48.dp), RoundedCornerShape(24.dp),
                            if (chosen) Color.White.copy(.12f) else Color.Transparent, chosen = chosen) {
                            T(label, 15f, 22f, Modifier.padding(horizontal = 12.dp), color = if (chosen) Color.White else SOFT)
                        }
                    }
                }
            }
            val reading = if (journal && thought != null) Modifier.pointerInput(entries, thought.id) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                    if (kotlin.math.abs(dx) > 54 * density) {
                        val index = entries.indexOf(thought) + if (dx < 0) 1 else -1
                        entries.getOrNull(index)?.let { thoughtId = it.id }
                    }
                }) { change, by -> change.consume(); dx += by }
            } else Modifier
            val thoughts = key(thought?.id) { rememberLazyListState() }
            LazyColumn(Modifier.weight(1f).then(reading), state = if (journal) thoughts else moments,
                contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!lib.loaded) item { T("Opening…", 18f, 26f) }
                else if (lib.problem != null) item { Tap("Try again", { a.reload() }, Modifier.heightIn(min = 48.dp)) { T("Couldn’t open this day. Try again", 17f, 24f) } }
                else {
                    if (journal) items(drafts, key = { "unfinished-" + it.draft.id }) { card ->
                        Tap(null, { f.open(card.draft.id) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), RoundedCornerShape(22.dp), Color.White.copy(.1f)) {
                            T("Continue your thought", 17f, 25f)
                        }
                    }
                    if (entries.isEmpty() && (!journal || drafts.isEmpty())) item {
                        T(if (journal) "Anything from this day you’d like to remember?" else "No memories here yet.",
                            27f, 35f, Modifier.padding(vertical = 32.dp), track = -.02f)
                    }
                    items(if (journal) listOfNotNull(thought) else entries, key = { it.id }) { memory ->
                        val stamp = journalStamp(memory, lib, selected)
                        Column(Modifier.fillMaxWidth().background(Color.White.copy(.085f), RoundedCornerShape(25.dp))
                            .padding(horizontal = 16.dp, vertical = 5.dp)) {
                            Tap("About this entry, $stamp", { details = memory.id }, Modifier.heightIn(min = 48.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    T(stamp, 15f, 22f, color = SOFT)
                                    Glyph(Icon.Info, 16f, SOFT)
                                }
                            }
                            Tap(null, { a.go("memory/${memory.id}") }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                RoundedCornerShape(20.dp), align = Alignment.CenterStart) {
                                Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    memory.face.firstOrNull()?.let { AsyncImage(it, null, Modifier.fillMaxWidth().height(152.dp), contentScale = ContentScale.Crop) }
                                    T(memory.letter.ifBlank { memory.title }, 19f, 29f, weight = 500)
                                    if (memory.voice != null) T("Listen  ›", 16f, 24f, color = SOFT)
                                }
                            }
                        }
                    }
                }
            }
            if (selected <= today) {
                val shape = RoundedCornerShape(30.dp)
                Tap(null, { if (journal) f.newJournal(selected) else f.plus(selected) },
                    Modifier.padding(bottom = (24f + st.foot).dp).fillMaxWidth().heightIn(min = 60.dp)
                        .shadow(5.dp, shape, clip = false), shape, Color.White) {
                    Canvas(Modifier.matchParentSize()) {
                        drawRect(Brush.verticalGradient(0f to Color.White, .42f to Color(0xFFFFFCF8),
                            .92f to Color(0xFFE8EDF9), 1f to Color(0xFFCCD7F0)))
                    }
                    T(if (journal) "Add a thought" else "New memory", 18f, 26f, color = NIGHT_INK)
                }
            }
        }
    }
    if (active) entries.find { it.id == details }?.let { memory ->
        val row = lib.journals[memory.id]
        val zone = row?.let { ZoneId.of(it.zone) } ?: memory.at.zone
        fun stamp(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(day("d MMM yyyy, h:mm a z"))
        Question("About this entry", buildString {
            append("About " + selected.format(day("d MMMM yyyy")))
            append("\nAdded " + stamp(row?.created ?: memory.record.createdAt))
            row?.started?.let { append("\nRecording started " + stamp(it)) }
            row?.ended?.let { append("\nRecording ended " + stamp(it)) }
            if (memory.record.updatedAt > memory.record.createdAt) append("\nUpdated " + stamp(memory.record.updatedAt))
        }, yes = "Add day to a story".takeIf { row != null }, no = "Close", close = { details = null }, run = {
            details = null
            a.go("stories/day:$selected")
        })
    }
}

private fun journalStamp(memory: Mem, library: Library, selected: LocalDate): String {
    val row = library.journals[memory.id]
    val time = row?.let { Instant.ofEpochMilli(it.created).atZone(ZoneId.of(it.zone)) } ?: memory.at
    return if (time.toLocalDate() != selected) "Added later" else time.format(day("h:mm a"))
}
