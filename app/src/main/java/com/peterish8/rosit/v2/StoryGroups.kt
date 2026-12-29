package com.peterish8.rosit.v2

import com.peterish8.rosit.data.StoryRow
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import org.json.JSONArray

internal const val STORY_REF = "collection:"
internal const val MEMORY_REF = "memory:"

internal data class StoryItem(
    val ref: String, val title: String, val date: LocalDate?, val photo: File? = null,
    val route: String? = null, val themes: Map<String, String> = emptyMap(), val hasVideo: Boolean = false,
    val photos: List<File> = listOfNotNull(photo),
    /** It was kept with a photo that this phone no longer has. */
    val lost: Boolean = false,
)

internal data class StorySlide(val item: StoryItem, val photo: File?)

/** Resolve a grouped reference to its owning memories before making player slides. */
internal fun Library.storyTimelineItems(
    ref: String,
    stories: Map<String, StoryRow>,
    index: Map<String, StoryItem>,
    visited: Set<String> = emptySet(),
): List<StoryItem> {
    val unavailable = StoryItem("missing:$ref", "Unavailable on this phone", null)
    fun Mem.item() = StoryItem("$MEMORY_REF$id", title.ifBlank { "Memory" },
        journals[id]?.day?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: day,
        face.firstOrNull()?.takeIf { it.isFile }, "memory/$id",
        buckets.associate { it.id to it.name }, videos.isNotEmpty(), photos.filter { it.isFile },
        lost = record.assets.any { it.mimeType.startsWith("image/") } && photos.none { it.isFile })
    return when {
    ref.startsWith(MEMORY_REF) -> memories.filter { it.id == ref.removePrefix(MEMORY_REF) }.map { it.item() }.ifEmpty { listOf(unavailable) }
    ref.startsWith("day:") -> memories.filter { journals[it.id]?.day == ref.removePrefix("day:") }
        .sortedBy { journals[it.id]?.created }.map { it.item() }.ifEmpty { listOf(unavailable) }
    ref.startsWith(STORY_REF) && ref in visited -> emptyList()
    ref.startsWith(STORY_REF) -> stories[ref.removePrefix(STORY_REF)]?.members().orEmpty()
        .flatMap { storyTimelineItems(it, stories, index, visited + ref) }.ifEmpty { listOf(unavailable) }
    else -> listOfNotNull(index[ref] ?: unavailable)
    }
}

internal fun Library.storySlides(ref: String, stories: Map<String, StoryRow>, index: Map<String, StoryItem>): List<StorySlide> =
    storyTimelineItems(ref, stories, index).flatMap { item ->
        val stills = item.photos.map { StorySlide(item.copy(hasVideo = false), it) }
        if (item.hasVideo) stills + StorySlide(item, null)
        else stills.ifEmpty { listOf(StorySlide(item, null)) }
    }

internal fun StoryRow.members(): List<String> {
    val array = JSONArray(refs)
    return List(array.length()) { array.getString(it) }.distinct()
}

internal fun StoryRow.withMembers(items: List<String>) = copy(refs = JSONArray(items.distinct()).toString())

internal fun StoryRow.dateProblem(): String? {
    fun parsed(date: String?) = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val from = parsed(start)
    val until = parsed(end)
    return when {
        kind == "chapter" && from == null -> "Enter a start date like 2026-04-18."
        (start != null && from == null) || (end != null && until == null) -> "Use a date like 2026-04-18."
        until != null && from != null && until < from -> "Choose an end on or after the start."
        else -> null
    }
}

internal data class StoryProposal(val story: StoryRow, val reason: String)

/** Only locally kept items. Period keys survive year boundaries and later additions. */
internal fun storyProposals(
    items: List<StoryItem>, weekly: Boolean, monthly: Boolean, themed: Boolean,
): List<StoryProposal> {
    val proposals = mutableListOf<StoryProposal>()
    val dated = items.filter { it.date != null && !it.ref.startsWith(STORY_REF) }.sortedBy { it.date }
    fun propose(id: String, title: String, reason: String, group: List<StoryItem>, from: LocalDate?, until: LocalDate?) {
        if (group.size < 2 || group.first().date == group.last().date) return
        val story = StoryRow(id, id.substringBefore(':'), title, "", from?.toString(), until?.toString(), "[]", 0L, 0L)
        proposals += StoryProposal(story.withMembers(group.map { it.ref }), reason)
    }
    if (weekly) dated.groupBy { it.date!!.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }.forEach { (day, group) ->
        propose("week:$day", "Week of " + day.format(DateTimeFormatter.ofPattern("d MMM yyyy")), "Saved in the same week", group, day, day.plusDays(6))
    }
    if (monthly) dated.groupBy { it.date!!.withDayOfMonth(1) }.forEach { (day, group) ->
        propose("month:$day", day.format(DateTimeFormatter.ofPattern("MMMM yyyy")), "Saved in the same month", group, day, day.plusMonths(1).minusDays(1))
    }
    if (themed) dated.flatMap { item -> item.themes.keys.map { it to item } }
        .groupBy({ it.first }, { it.second }).forEach { (id, group) ->
            val name = group.first().themes.getValue(id)
            propose("theme:$id", name, "Across days in $name", group, null, null)
        }
    return proposals.sortedByDescending { it.story.start }
}
