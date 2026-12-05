package com.peterish8.rosit.features.intelligence

import com.peterish8.rosit.data.AssetRecord
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.PersonEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset

class ContextEngineTest {
    private fun memory(id: String, favorite: Boolean = false, trashed: Boolean = false, person: PersonEntity? = null, story: String? = null, eventDate: Long = 100) = MemoryRecord(
        id, "Beach trip", null, eventDate, 100, 100, favorite, if (trashed) 101 else null,
        assets = listOf(AssetRecord("asset-$id", "image/jpeg", 10, "hash-$id")),
        people = listOfNotNull(person), story = story,
    )

    @Test fun rankIsDeterministicAndUsesExplicitProvenance() {
        val memories = listOf(memory("b", person = PersonEntity("p", "Mina")), memory("a", favorite = true))
        val prefs = ContextPreferences(preferredTopics = setOf("beach"))
        val first = ContextEngine.rank(memories, prefs)
        assertEquals(first, ContextEngine.rank(memories.reversed(), prefs))
        assertEquals("a", first.first().memoryId)
        assertTrue(first.first().provenance.contains("topic you chose"))
    }

    @Test fun trashHiddenExclusionsAndDismissalsAreRespected() {
        val memories = listOf(memory("trashed", trashed = true), memory("hidden", person = PersonEntity("p", "Mina")), memory("kept"))
        assertEquals(listOf("kept"), ContextEngine.rank(memories, ContextPreferences(excludedMemoryIds = setOf("hidden"))).map { it.memoryId })
        val suggestion = ContextEngine.rank(memories, ContextPreferences()).first { it.memoryId == "kept" }
        assertTrue(ContextEngine.rank(memories, ContextPreferences(dismissedPromptKeys = setOf(suggestion.key))).none { it.key == suggestion.key })
        assertTrue(ContextEngine.rank(memories, ContextPreferences(excludedPersonIds = setOf("p"))).all { it.memoryId != "hidden" || !it.question.contains("Mina") })
        assertTrue(ContextEngine.rank(memories, ContextPreferences(enabled = false)).isEmpty())
    }

    @Test fun storyAlreadyPresentDoesNotGetRepeatedPrompt() {
        assertTrue(ContextEngine.rank(listOf(memory("done", story = "We laughed")), ContextPreferences()).isEmpty())
    }

    @Test fun hiddenCalendarDaysExcludeMemoriesFromContextPrompts() {
        val hidden = LocalDate.of(2020, 5, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val visible = LocalDate.of(2020, 5, 6).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val preferences = ContextPreferences(excludedDays = setOf(MonthDay.of(5, 5)))

        assertEquals(listOf("visible"), ContextEngine.rank(listOf(memory("hidden", eventDate = hidden), memory("visible", eventDate = visible)), preferences, ZoneOffset.UTC).map { it.memoryId })
    }
}
