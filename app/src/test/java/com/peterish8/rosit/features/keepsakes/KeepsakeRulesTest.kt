package com.peterish8.rosit.features.keepsakes

import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.PersonEntity
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepsakeRulesTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 3, 10)
    private val asha = PersonEntity(id = "asha", name = "Asha", createdAt = 0)
    private val ravi = PersonEntity(id = "ravi", name = "Ravi", createdAt = 0)

    private fun memory(id: String, date: String, people: List<PersonEntity> = emptyList(), trashed: Boolean = false): MemoryRecord {
        val at = LocalDate.parse(date).atTime(12, 0).toInstant(zone).toEpochMilli()
        return MemoryRecord(id, id, null, at, at, at, false, if (trashed) at else null, people = people)
    }

    private fun ids(memories: List<MemoryRecord>) = memories.map { it.id }

    @Test fun trashHiddenMemoriesPeopleAndDaysAreNotEligible() {
        val all = listOf(
            memory("keep", "2025-01-01", listOf(ravi)),
            memory("trash", "2025-01-02", trashed = true),
            memory("hidden", "2025-01-03"),
            memory("withHiddenPerson", "2025-01-04", listOf(ravi, asha)),
            memory("hiddenDay", "2024-05-05"),
        )
        val exclusions = Exclusions(setOf("hidden"), setOf("asha"), setOf(MonthDay.of(5, 5)))
        assertEquals(listOf("keep"), ids(KeepsakeRules.eligible(all, exclusions, zone)))
    }

    @Test fun onThisDayUsesEarlierYearsOnlyAndRespectsAHiddenDate() {
        val all = listOf(memory("old", "2024-03-10"), memory("today", "2026-03-10"), memory("other", "2025-03-11"))
        assertEquals(listOf("old"), ids(KeepsakeRules.onThisDay(all, today, emptySet(), zone)))
        assertTrue(KeepsakeRules.onThisDay(all, today, setOf(MonthDay.of(3, 10)), zone).isEmpty())
    }

    @Test fun leapDayIsObservedOn28FebruaryOnlyInOtherYears() {
        val leap = listOf(memory("leap", "2024-02-29"))
        assertEquals(1, KeepsakeRules.onThisDay(leap, LocalDate.of(2026, 2, 28), emptySet(), zone).size)
        assertTrue(KeepsakeRules.onThisDay(leap, LocalDate.of(2028, 2, 28), emptySet(), zone).isEmpty())
    }

    @Test fun recapNeedsAnEndedMonthWithEnoughMemoriesOnDifferentDays() {
        val all = listOf(
            memory("a", "2026-02-01"), memory("b", "2026-02-01"), memory("c", "2026-02-20"), // qualifies
            memory("d", "2026-01-01"), memory("e", "2026-01-02"), // too few
            memory("f", "2025-12-05"), memory("g", "2025-12-05"), memory("h", "2025-12-05"), // one day
            memory("i", "2026-03-01"), memory("j", "2026-03-02"), memory("k", "2026-03-03"), // not ended
        )
        assertEquals(listOf(YearMonth.of(2026, 2)), KeepsakeRules.lifeLately(all, today, zone).map { it.month })
        assertTrue(KeepsakeRules.lifeLately(emptyList(), today, zone).isEmpty())
    }

    @Test fun recapDraftsAreCreatedOnceAndKeepTheUsersSelection() {
        val february = (1..6).map { memory("m$it", "2026-02-0$it") }
        val qualifying = KeepsakeRules.lifeLately(february, today, zone)
        val first = KeepsakeRules.withRecapDrafts(emptyList(), qualifying, 4)
        assertEquals(listOf("m1", "m2", "m3", "m4"), first.single().selectedIds)
        val edited = listOf(first.single().copy(selectedIds = listOf("m6"), template = KeepsakeTemplate.Letter))
        assertEquals(edited, KeepsakeRules.withRecapDrafts(edited, qualifying, 4))
        // A month that stops qualifying keeps its saved draft for later.
        assertEquals(edited, KeepsakeRules.withRecapDrafts(edited, emptyList(), 4))
    }

    @Test fun hiddenRecapSelectionsAreKeptAndDoNotUseUpTheLimit() {
        val selected = listOf("hidden", "a")
        val visible = setOf("a", "b", "c")
        assertEquals(listOf("hidden", "a", "b"), KeepsakeRules.toggleRecap(selected, "b", true, visible, 2))
        assertEquals(listOf("hidden", "a", "b"), KeepsakeRules.toggleRecap(listOf("hidden", "a", "b"), "c", true, visible, 2))
        assertEquals(listOf("hidden"), KeepsakeRules.toggleRecap(selected, "a", false, visible, 2))
    }

    @Test fun surpriseAvoidsAnImmediateRepeatAndHandlesSmallLibraries() {
        val all = listOf(memory("a", "2025-01-01"), memory("b", "2025-01-02"))
        assertEquals("b", KeepsakeRules.surprise(all, "a") { 0 }?.id)
        assertEquals("a", KeepsakeRules.surprise(all.take(1), "a") { 0 }?.id)
        assertNull(KeepsakeRules.surprise(emptyList(), null) { 0 })
    }

    @Test fun storiesAndQuotesStopForAHiddenPerson() {
        val memories = listOf(memory("a", "2025-01-01", listOf(asha)))
        val quotes = listOf(Quote("q", "Hello", false, "asha", 1))
        val names = mapOf("asha" to "Asha", "ravi" to "Ravi")
        assertEquals(listOf("asha"), KeepsakeRules.stories(memories, quotes, names, Exclusions()).map { it.personId })
        val hidden = Exclusions(personIds = setOf("asha"))
        assertTrue(KeepsakeRules.stories(memories, quotes, names, hidden).isEmpty())
        assertTrue(KeepsakeRules.visibleQuotes(quotes, hidden).isEmpty())
    }

    @Test fun birthdaySuggestionNeedsASavedDateTheWindowAndATaggedEligibleMemory() {
        val names = mapOf("asha" to "Asha")
        val tagged = listOf(memory("a", "2025-01-01", listOf(asha)))
        fun suggest(day: MonthDay?, memories: List<MemoryRecord> = tagged, exclusions: Exclusions = Exclusions()) =
            KeepsakeRules.birthdaySuggestions(day?.let { mapOf("asha" to it) }.orEmpty(), memories, names, exclusions, today)
        assertEquals(1, suggest(MonthDay.of(3, 24)).size)
        assertTrue(suggest(MonthDay.of(3, 25)).isEmpty())
        assertTrue(suggest(null).isEmpty())
        assertTrue(suggest(MonthDay.of(3, 12), memories = emptyList()).isEmpty())
        assertTrue(suggest(MonthDay.of(3, 12), exclusions = Exclusions(personIds = setOf("asha"))).isEmpty())
        assertTrue(suggest(MonthDay.of(3, 12), exclusions = Exclusions(days = setOf(MonthDay.of(3, 12)))).isEmpty())
        assertEquals(LocalDate.of(2027, 3, 9), KeepsakeRules.nextOccurrence(MonthDay.of(3, 9), today))
    }

    @Test fun capsuleOpensOnItsDate() {
        val capsule = TimeCapsule("c", "t", "m", today, null, 0)
        assertFalse(capsule.isOpen(today.minusDays(1)))
        assertTrue(capsule.isOpen(today))
    }

    @Test fun remindersStayQuietWithoutOptInOrPermission() {
        ReminderMode.entries.forEach { assertFalse(it.shouldNotify(permitted = false, hasAnniversary = true)) }
        assertFalse(ReminderMode.Quiet.shouldNotify(permitted = true, hasAnniversary = true))
        assertFalse(ReminderMode.Anniversaries.shouldNotify(permitted = true, hasAnniversary = false))
        assertTrue(ReminderMode.Anniversaries.shouldNotify(permitted = true, hasAnniversary = true))
        assertTrue(ReminderMode.Daily.shouldNotify(permitted = true, hasAnniversary = false))
    }
}
