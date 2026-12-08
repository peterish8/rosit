package com.peterish8.rosit.features.keepsakes

import com.peterish8.rosit.data.MemoryRecord
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Pure rules for Phase 05. Nothing here infers a person, a date or a relationship:
// every input was saved explicitly by the user.

data class Quote(
    val id: String,
    val text: String,
    val insideJoke: Boolean,
    val personId: String?,
    val createdAt: Long,
)

data class TimeCapsule(
    val id: String,
    val title: String,
    val message: String,
    val openOn: LocalDate,
    val memoryId: String?,
    val createdAt: Long,
) {
    fun isOpen(today: LocalDate): Boolean = !today.isBefore(openOn)
}

/** Enum names are persisted in drafts: never rename, only add. */
enum class KeepsakeTemplate(val label: String) {
    Letter("Letter"),
    Polaroid("Polaroid"),
    Scrapbook("Scrapbook"),
    StrawberryMilk("Strawberry Milk"),
    SunnyDay("Sunny Day"),
    MintSoda("Mint Soda"),
    LavenderDream("Lavender Dream"),
    BlueberryNight("Blueberry Night"),
    PeachPicnic("Peach Picnic"),
    Airmail("Airmail"),
    ConfettiParty("Confetti Party"),
    CherryBlossom("Cherry Blossom"),
    FilmStrip("Film Strip"),
    HeartFrame("Heart Frame"),
    StickerBomb("Sticker Bomb"),
}

data class PostcardDraft(
    val id: String,
    val template: KeepsakeTemplate,
    val message: String,
    val memoryId: String?,
    val updatedAt: Long,
    val stickers: List<StickerPlacement> = emptyList(),
    // Null preserves the original draft behaviour (the first photo) for older drafts.
    val photoAssetId: String? = null,
)

/** The saved Life Lately draft for an ended month. Holds IDs only; content is re-read each time. */
data class RecapDraft(val month: YearMonth, val selectedIds: List<String>, val template: KeepsakeTemplate = KeepsakeTemplate.Scrapbook)

/** User-authored Phase 05 content. */
data class KeepsakeData(
    val quotes: List<Quote> = emptyList(),
    val capsules: List<TimeCapsule> = emptyList(),
    val postcards: List<PostcardDraft> = emptyList(),
    val birthdays: Map<String, MonthDay> = emptyMap(),
    val hiddenDays: Set<MonthDay> = emptySet(),
    val recaps: List<RecapDraft> = emptyList(),
)

/** Memory and person exclusions come from the Phase 03 store; hidden days are Phase 05. */
data class Exclusions(
    val memoryIds: Set<String> = emptySet(),
    val personIds: Set<String> = emptySet(),
    val days: Set<MonthDay> = emptySet(),
)

data class LifeLately(val month: YearMonth, val memories: List<MemoryRecord>)

data class FriendshipStory(val personId: String, val name: String, val memories: List<MemoryRecord>, val quotes: List<Quote>)

data class BirthdaySuggestion(val personId: String, val name: String, val date: LocalDate, val memories: List<MemoryRecord>)

object KeepsakeRules {
    const val RECAP_MIN_MEMORIES = 3
    const val RECAP_MIN_DAYS = 2
    const val BIRTHDAY_WINDOW_DAYS = 14L

    fun dateOf(memory: MemoryRecord, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(memory.eventDate).atZone(zone).toLocalDate()

    /**
     * Anything trashed, excluded, tagged with a hidden person or dated on a hidden day never
     * resurfaces. One hidden person hides the whole memory, even when others are tagged too.
     */
    fun eligible(memories: List<MemoryRecord>, exclusions: Exclusions, zone: ZoneId): List<MemoryRecord> =
        memories.filter { memory ->
            memory.trashedAt == null &&
                memory.id !in exclusions.memoryIds &&
                memory.people.none { it.id in exclusions.personIds } &&
                MonthDay.from(dateOf(memory, zone)) !in exclusions.days
        }

    /** 29 February is observed on 28 February in other years. */
    fun fallsOn(day: MonthDay, date: LocalDate): Boolean =
        MonthDay.from(date) == day ||
            (day == MonthDay.of(Month.FEBRUARY, 29) && !date.isLeapYear && date.month == Month.FEBRUARY && date.dayOfMonth == 28)

    /** [eligible] memories from this calendar day in earlier years, newest first. */
    fun onThisDay(eligible: List<MemoryRecord>, today: LocalDate, hiddenDays: Set<MonthDay>, zone: ZoneId): List<MemoryRecord> {
        if (MonthDay.from(today) in hiddenDays) return emptyList()
        return eligible.filter {
            val date = dateOf(it, zone)
            date.year < today.year && fallsOn(MonthDay.from(date), today)
        }.sortedByDescending { it.eventDate }
    }

    /** Avoids showing the same memory twice in a row when there is another choice. */
    fun surprise(eligible: List<MemoryRecord>, previousId: String?, pick: (Int) -> Int): MemoryRecord? {
        val pool = eligible.filter { it.id != previousId }.ifEmpty { eligible }
        return if (pool.isEmpty()) null else pool[pick(pool.size)]
    }

    /**
     * A month qualifies once it has fully ended and holds at least [RECAP_MIN_MEMORIES] eligible
     * memories on at least [RECAP_MIN_DAYS] different days. Sparse months get no recap.
     */
    fun lifeLately(eligible: List<MemoryRecord>, today: LocalDate, zone: ZoneId): List<LifeLately> {
        val current = YearMonth.from(today)
        return eligible.groupBy { YearMonth.from(dateOf(it, zone)) }
            .filter { (month, items) ->
                month.isBefore(current) &&
                    items.size >= RECAP_MIN_MEMORIES &&
                    items.map { dateOf(it, zone) }.distinct().size >= RECAP_MIN_DAYS
            }
            .map { (month, items) -> LifeLately(month, items.sortedBy { it.eventDate }) }
            .sortedByDescending { it.month }
    }

    /**
     * Adds a draft for each qualifying month that has none. Existing drafts are never rewritten,
     * so running this again keeps the user's choices. Favourites and photos are preselected.
     */
    fun withRecapDrafts(existing: List<RecapDraft>, qualifying: List<LifeLately>, maxSelected: Int): List<RecapDraft> {
        val saved = existing.map { it.month }.toSet()
        return existing + qualifying.filter { it.month !in saved }.map { recap ->
            val picks = recap.memories.sortedWith(
                compareByDescending<MemoryRecord> { it.favorite }
                    .thenByDescending { memory -> memory.assets.any { it.mimeType.startsWith("image/") } },
            ).take(maxSelected).map { it.id }.toSet()
            RecapDraft(recap.month, recap.memories.filter { it.id in picks }.map { it.id })
        }
    }

    /**
     * [visible] is what may be shown now. Hidden selections are kept for when they are unhidden and
     * do not count towards [maxSelected].
     */
    fun toggleRecap(selected: List<String>, id: String, on: Boolean, visible: Set<String>, maxSelected: Int): List<String> = when {
        !on -> selected - id
        id in selected || selected.count { it in visible } >= maxSelected -> selected
        else -> selected + id
    }

    /** Quotes by a hidden person are hidden with them. */
    fun visibleQuotes(quotes: List<Quote>, exclusions: Exclusions): List<Quote> =
        quotes.filter { it.personId == null || it.personId !in exclusions.personIds }.sortedByDescending { it.createdAt }

    /** One story per explicitly tagged person, oldest memory first. Quote-only people count too. */
    fun stories(
        eligible: List<MemoryRecord>,
        quotes: List<Quote>,
        names: Map<String, String>,
        exclusions: Exclusions,
    ): List<FriendshipStory> {
        val shownQuotes = visibleQuotes(quotes, exclusions)
        return names.entries.filter { it.key !in exclusions.personIds }.mapNotNull { (id, name) ->
            val memories = eligible.filter { memory -> memory.people.any { it.id == id } }.sortedBy { it.eventDate }
            val said = shownQuotes.filter { it.personId == id }
            if (memories.isEmpty() && said.isEmpty()) null else FriendshipStory(id, name, memories, said)
        }.sortedBy { it.name.lowercase() }
    }

    fun nextOccurrence(day: MonthDay, today: LocalDate): LocalDate {
        val thisYear = day.atYear(today.year) // atYear maps 29 February to the 28th when needed.
        return if (thisYear.isBefore(today)) day.atYear(today.year + 1) else thisYear
    }

    /** Only for a saved birthday, within the window, with eligible memories tagged with that person. */
    fun birthdaySuggestions(
        birthdays: Map<String, MonthDay>,
        eligible: List<MemoryRecord>,
        names: Map<String, String>,
        exclusions: Exclusions,
        today: LocalDate,
    ): List<BirthdaySuggestion> = birthdays.mapNotNull { (personId, day) ->
        val name = names[personId] ?: return@mapNotNull null
        if (personId in exclusions.personIds || day in exclusions.days) return@mapNotNull null
        val next = nextOccurrence(day, today)
        if (ChronoUnit.DAYS.between(today, next) > BIRTHDAY_WINDOW_DAYS) return@mapNotNull null
        val memories = eligible.filter { memory -> memory.people.any { it.id == personId } }
        if (memories.isEmpty()) null else BirthdaySuggestion(personId, name, next, memories)
    }.sortedBy { it.date }
}

enum class ReminderMode(val label: String, val detail: String, val periodDays: Long?) {
    Quiet("Quiet Companion", "No reminders.", null),
    NowAndThen("Every Now and Then", "About once a week.", 7),
    Daily("Daily Little Moments", "About once a day.", 1),
    Anniversaries("Memory Anniversaries", "Only on days with a memory from an earlier year.", 1);

    /** [permitted] is the live OS answer; [hasAnniversary] is only consulted for anniversaries. */
    fun shouldNotify(permitted: Boolean, hasAnniversary: Boolean): Boolean =
        permitted && periodDays != null && (this != Anniversaries || hasAnniversary)
}
