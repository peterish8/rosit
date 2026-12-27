package com.peterish8.rosit.v2

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class SuggestionRulesTest {
    private fun shot(i: Int, day: Int = 1, seconds: Int = 60 * i, source: Long = 7, hash: Long = i.toLong()) =
        Candidate(i.toLong(), "rev", LocalDate.of(2026, 1, day).atTime(9, 0).atZone(ZoneId.systemDefault())
            .plusSeconds(seconds.toLong()).toInstant().toEpochMilli(), source, hash, i, setOf("Food"))
    private fun ideas(rows: List<Candidate>, excluded: Set<String> = emptySet(), hidden: Set<String> = emptySet()) =
        proposals(rows, excluded, hidden, true, true)

    @Test fun sameLabelDoesNotBridgeIncidentsOrDates() {
        val rows = listOf(shot(1), shot(2), shot(3, seconds = 16000), shot(4, seconds = 16100),
            shot(5, day = 2), shot(6, day = 2), shot(7, day = 2, source = 8))
        val result = ideas(rows)
        assertEquals(2, result.count { it.journal })
        assertEquals(3, result.count { !it.journal })
        assertTrue(result.all { it.photos.all { p -> p.day == it.day } })
        assertTrue(result.filterNot { it.journal }.all { it.photos.map { p -> p.source }.distinct().size == 1 })
    }

    @Test fun duplicatesBurstsAndDismissals() {
        val rows = listOf(shot(1), shot(2), shot(3, seconds = 122), shot(4, hash = 3))
        val event = ideas(rows).single { !it.journal }
        assertEquals(2, event.photos.size)
        val record = "event:${event.day}:${event.fingerprints.joinToString(",")}"
        assertTrue(ideas(rows + shot(8), hidden = setOf(record)).none { !it.journal })
        assertTrue(ideas(rows, excluded = rows.map { it.identity }.toSet()).isEmpty())
    }

    @Test fun boundedSelectionsForLargeAlbums() {
        val rows = List(6000) { i -> shot(i, day = 1 + i / 200, seconds = (i % 200) * 200) }
        val result = ideas(rows)
        assertEquals(30, result.count { it.journal })
        assertTrue(result.all { it.photos.size in 1..8 })
        assertTrue(result.all { it.photos == it.photos.sortedBy { p -> p.time } })
        assertEquals(result.size, result.map { it.key }.distinct().size)
    }

    @Test fun excludedPhotoStaysHiddenAfterReindexingAndOtherDaysStayVisible() {
        val old = shot(4, hash = 123L)
        val rediscovered = old.copy(id = 91L, revision = "changed source")
        val otherDay = shot(5, day = 2, hash = 456L)
        val result = ideas(listOf(rediscovered, otherDay), excluded = setOf(old.identity, "f${old.fingerprint}"))
        assertEquals(listOf(otherDay), result.single().photos)
    }

    @Test fun albumReadOrderCannotChangeTheIdentityOfAnUnchangedSuggestion() {
        val rows = listOf(shot(1, seconds = 300, hash = 10L), shot(2, seconds = 300, hash = 10L),
            shot(3, seconds = 300, hash = -1L))
        val ordered = ideas(rows)
        assertEquals(ordered, ideas(rows.reversed()))
        assertEquals(ordered, ideas(listOf(rows[1], rows[2], rows[0])))
    }

    @Test fun aDismissedIncidentStaysHiddenWhenCaptureMetadataMovesItToAnotherDay() {
        val original = ideas(listOf(shot(1, hash = 24L), shot(2, hash = -17L))).single { !it.journal }
        val decision = "event:${original.day}:${original.fingerprints.joinToString(",")}"
        val rescanned = listOf(
            shot(1, day = 2, hash = 24L), shot(2, day = 2, hash = -17L),
            shot(9, day = 2, seconds = 15_000, hash = 125L),
            shot(10, day = 2, seconds = 15_060, hash = -125L),
        )
        val offered = ideas(rescanned, hidden = setOf(decision)).filterNot { it.journal }
        assertEquals(listOf(listOf(9L, 10L)), offered.map { it.photos.map(Candidate::id) })
    }
}
