package com.peterish8.rosit.v2

import com.peterish8.rosit.data.StoryRow
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoryGroupsTest {
    private fun item(ref: String, date: String) = StoryItem(ref, "Quiet", LocalDate.parse(date), themes = mapOf("b" to "Books"))

    @Test fun stablePeriodsLeaveKeptMembershipUntouched() {
        val first = item("memory:a", "2026-12-28")
        val second = item("day:2026-12-30", "2026-12-30")
        val original = listOf(second, first)
        val choices = storyProposals(original, true, true, true)
        assertEquals(setOf("week:2026-12-28", "month:2026-12-01", "theme:b"), choices.map { it.story.id }.toSet())
        val kept = choices.single { it.story.kind == "week" }.story
        val next = storyProposals(original + item("memory:c", "2027-01-01"), true, false, false).single().story
        assertEquals(kept.id, next.id)
        assertEquals(listOf(first.ref, second.ref), kept.members())
        assertEquals(3, next.members().size)
        assertTrue(storyProposals(original, false, false, false).isEmpty())
        assertTrue(storyProposals(listOf(first, first.copy(ref = "memory:b")), true, true, true).isEmpty())
    }

    @Test fun closingReopeningAndReorderingNeverChangeUnderlyingContent() {
        val source = StoryRow("collection", "collection", "Quiet", "", null, null, "[]", 1, 1).withMembers(listOf("memory:a"))
        val chapter = StoryRow("chapter", "chapter", "Books", "", "2026-01-01", null, "[]", 1, 1)
            .withMembers(listOf("collection:collection", "memory:a", "memory:a"))
        val closed = chapter.copy(end = "2026-02-01")
        assertNull(closed.dateProblem())
        assertNotNull(chapter.copy(end = "2025-01-01").dateProblem())
        assertEquals(chapter, closed.copy(end = null))
        assertEquals(listOf("memory:a", "collection:collection"), chapter.withMembers(chapter.members().reversed()).members())
        assertTrue(chapter.withMembers(emptyList()).members().isEmpty())
        assertEquals(listOf("memory:a"), source.members())
    }
}
