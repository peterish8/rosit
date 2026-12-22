@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.MemoryCard
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

enum class TimelineFilter(val label: String) { All("All"), Photos("Photos"), Notes("Notes"), Voice("Voice"), Favorites("Favourites") }

fun TimelineFilter.matches(memory: MemoryRecord): Boolean = when (this) {
    TimelineFilter.All -> true
    TimelineFilter.Photos -> memory.kind == MemoryKind.Photo
    TimelineFilter.Notes -> memory.kind == MemoryKind.Note
    TimelineFilter.Voice -> memory.assets.any { it.mimeType.startsWith("audio/") }
    TimelineFilter.Favorites -> memory.favorite
}

/** Calendar cells for a month, with leading nulls so day one lands under its weekday. */
fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
    val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    return List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
}

@Composable
fun TimelineScreen(
    state: LibraryState,
    onMemory: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onCapture: () -> Unit,
    onWrite: () -> Unit,
    onDraft: (draftId: String) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(TimelineFilter.All) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    val selection = LocalSelection.current

    val filtered = state.memories.filter(filter::matches)
    val shown = filtered.filter {
        val date = it.eventDate.toLocalDate()
        !calendar || (YearMonth.from(date).toString() == month && (day == null || date.toString() == day))
    }
    val groups = shown.groupBy { it.eventDate.toLocalDate() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = RositSpace.l),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item {
            if (selection?.active == true) {
                SelectionTopBar(selection)
            } else {
                RositHeader("Diary", RositTint.Diary, RositIcons.Diary, info = InfoTopic.Diary)
            }
        }
        if (state.drafts.isNotEmpty()) {
            item { SectionTitle("Unfinished drafts") }
            items(state.drafts, key = { "draft-" + it.draft.id }) { recovered ->
                val draft = recovered.draft
                MemoryCard(
                    title = draft.title ?: draft.body?.lineSequence()?.firstOrNull()?.take(60) ?: "Untitled draft",
                    metadata = draft.eventDate.displayDate(),
                    typeLabel = if (draft.id.startsWith(EDIT_DRAFT_PREFIX)) "Unsaved edit" else "Draft",
                    onClick = { onDraft(draft.id) },
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(bottom = RositSpace.s),
                horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
            ) {
                RositTextButton(
                    if (calendar) "List" else "Calendar",
                    { calendar = !calendar; day = null },
                    Modifier.weight(1f),
                )
                RositTextButton("Write a note", onWrite, Modifier.weight(1f))
            }
            // One scrolling line of filter chips, so the diary never grows a wall of buttons.
            LazyRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                items(TimelineFilter.entries) { option ->
                    RositSelectionCard(option.label, filter == option, { _ -> filter = option }, singleChoice = true)
                }
            }
        }
        if (calendar) {
            item {
                Calendar(
                    YearMonth.parse(month),
                    filtered.map { it.eventDate.toLocalDate() }.toSet(),
                    day?.let(LocalDate::parse),
                    onMonth = { month = it.toString(); day = null },
                    onDay = { day = if (day == it.toString()) null else it.toString() },
                )
            }
        }
        if (shown.isEmpty() && !state.loading) {
            item {
                if (state.memories.isEmpty()) {
                    Text("Your days will gather here. Write a note or use Add to keep your first memory.")
                } else {
                    Text("No memories match this view.")
                }
            }
        }
        groups.forEach { (date, memories) ->
            item(key = "date-$date") { SectionTitle(date.display()) }
            items(memories, key = { it.id }) { memory ->
                MemoryItem(memory, { onMemory(memory.id) }, { onFavorite(memory.id, it) }, selectable = true)
            }
        }
    }
}

@Composable
internal fun Calendar(
    month: YearMonth,
    marked: Set<LocalDate>,
    selected: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RositTextButton("Earlier", { onMonth(month.minusMonths(1)) })
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            RositTextButton("Later", { onMonth(month.plusMonths(1)) })
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep weekday columns aligned on narrow devices and at large text sizes.
            // Scroll only when the available width cannot fit readable day numbers.
            val minimumWidth = (7 * maxOf(36f, 24f * LocalDensity.current.fontScale)).dp
            val gridWidth = maxOf(maxWidth, minimumWidth)
            val scroll = rememberScrollState()
            val scrolling = if (maxWidth < minimumWidth) Modifier.horizontalScroll(scroll) else Modifier
            Box(scrolling) {
                Column(Modifier.width(gridWidth)) {
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { offset ->
                            val weekday = firstDay.plus(offset.toLong())
                            Box(
                                Modifier.weight(1f).heightIn(min = 40.dp)
                                    .semantics { contentDescription = weekday.getDisplayName(TextStyle.FULL, Locale.getDefault()) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(weekday.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault()),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    monthCells(month, firstDay).chunked(7).forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { index ->
                                val date = week.getOrNull(index)
                                if (date == null) {
                                    Box(Modifier.weight(1f).heightIn(min = 48.dp))
                                } else {
                                    val has = date in marked
                                    val isSelected = date == selected
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 48.dp)
                                            .then(if (has) Modifier.background(RositTheme.colors.softSurface, RositShape.photo) else Modifier)
                                            .then(if (isSelected) Modifier.border(2.dp, RositTheme.colors.accent, RositShape.photo) else Modifier)
                                            .selectable(isSelected, enabled = has) { onDay(date) }
                                            .semantics { contentDescription = date.display() + if (has) ", has memories" else "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            date.dayOfMonth.toString(),
                                            color = if (has) RositTheme.colors.onSoftSurface else RositTheme.colors.mutedInk,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
