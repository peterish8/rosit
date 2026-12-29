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

    @Test fun individualExclusionSnapshotKeepsOnlyStableLocalIdentity() {
        val photo = shot(42, day = 8, hash = 1234L)
        val restored = excludedCandidate(photo.exclusionSnapshot())
        assertEquals(photo.identity, restored?.identity)
        assertEquals(photo.fingerprint, restored?.fingerprint)
        assertTrue(restored?.labels.orEmpty().isEmpty())
        assertNull(excludedCandidate("not-an-id~time~fingerprint"))
        assertNull(excludedCandidate("partial~snapshot"))
    }

    @Test fun dismissalNeedsTwoDistinctVisualFingerprintsAndIgnoresRecycledRowIds() {
        val original = ideas(listOf(shot(1, hash = 101), shot(2, seconds = 70, hash = 202),
            shot(3, seconds = 140, hash = 303))).single { !it.journal }
        assertEquals(setOf("f101", "f202", "f303"), original.fingerprints)

        val oneMatch = "event:${original.day}:f101,i2,i3"
        val twoMatches = "event:${original.day}:f101,f202,i999"
        val rescanned = listOf(shot(91, seconds = 60, hash = 101), shot(92, seconds = 70, hash = 202),
            shot(5, seconds = 140, hash = 505))
        assertTrue(ideas(rescanned, hidden = setOf(oneMatch)).any { !it.journal })
        assertTrue(Proposal(false, rescanned).hidden(setOf(twoMatches)))
        assertFalse(ideas(rescanned, hidden = setOf(twoMatches)).any { !it.journal })
    }

    @Test fun cachedFeatureRowsRejectMalformedValuesForReanalysis() {
        val photo = shot(42, hash = 1234L)
        val encoded = photo.encode()
        assertEquals(photo, cachedCandidate(photo.id, photo.revision, photo.time, photo.source, encoded))
        assertNull(cachedCandidate(photo.id, photo.revision, photo.time, photo.source, "${photo.revision}|bad|row"))
        assertNull(cachedCandidate(photo.id, photo.revision, photo.time, photo.source,
            "${photo.revision}|${photo.time}|${photo.source}|nope|9|Food"))
        assertNull(cachedCandidate(photo.id, "changed revision", photo.time, photo.source, encoded))
        assertNull(cachedCandidate(photo.id, photo.revision, photo.time, photo.source,
            "${photo.revision}|${photo.time}|${photo.source}|${photo.fingerprint}|-2|Food"))
        assertNull(cachedCandidate(photo.id, photo.revision, photo.time, photo.source,
            "${photo.revision}|${photo.time}|${photo.source}|${photo.fingerprint}|16321|Food"))
        assertEquals(-1, cachedCandidate(photo.id, photo.revision, photo.time, photo.source,
            "${photo.revision}|${photo.time}|${photo.source}|${photo.fingerprint}|-1|")?.quality)
    }

    @Test fun exclusionMatchingBuildsUniqueExactAndFingerprintMatches() {
        val original = shot(7, hash = 123L)
        val changedMetadata = original.copy(time = original.time + 1000, revision = "new")
        val duplicateFingerprint = shot(8, day = 2, hash = original.fingerprint)
        val exact = shot(9, hash = 456L)
        val exactMatches = matchingExcludedCandidates(listOf(original, exact), listOf(changedMetadata, exact), busy = false)
        assertEquals(original, exactMatches[changedMetadata.identity])
        assertEquals(exact, exactMatches[exact.identity])
        val visible = listOf(changedMetadata, duplicateFingerprint, exact)
        val matches = matchingExcludedCandidates(listOf(original, exact), visible, busy = false)
        assertNull(matches[changedMetadata.identity])
        assertNull(matches[duplicateFingerprint.identity])
        assertEquals(exact, matches[exact.identity])
        assertNull(matchingExcludedCandidates(listOf(original), listOf(changedMetadata), busy = true)[changedMetadata.identity])
    }

    @Test fun restoringAnIndividualExclusionDoesNotRemoveLegacyFingerprintBlocks() {
        val old = shot(4, hash = 123L)
        val samePhotoAfterReindex = old.copy(id = 91L, revision = "changed source")
        val other = shot(5, day = 2, hash = 456L)
        val legacyBlocks = setOf("f${old.fingerprint}")
        val offeredAfterIndividualRestore = ideas(listOf(samePhotoAfterReindex, other), excluded = legacyBlocks)
        assertFalse(offeredAfterIndividualRestore.flatMap { it.photos }.contains(samePhotoAfterReindex))
        assertTrue(offeredAfterIndividualRestore.flatMap { it.photos }.contains(other))
    }

    @Test fun individualExclusionStillHidesPhotoAfterCaptureTimeAndIdChange() {
        val excluded = shot(4, hash = 123L)
        val corrected = excluded.copy(id = 91L, time = excluded.time + 86_400_000L, revision = "corrected date")
        val other = shot(5, day = 2, hash = 456L)
        val exclusions = individualFingerprintBlocks(setOf(excluded.exclusionSnapshot()), listOf(corrected, other))
        val offered = ideas(listOf(corrected, other), excluded = exclusions).flatMap { it.photos }
        assertFalse(offered.contains(corrected))
        assertTrue(offered.contains(other))
    }

    @Test fun restoringOneFingerprintKeepsAnotherIndividualExclusionWithSameFingerprint() {
        val first = shot(4, hash = 123L)
        val second = shot(5, day = 2, hash = 123L)
        val both = setOf(first.exclusionSnapshot(), second.exclusionSnapshot())
        val visible = listOf(first, second)
        val fingerprintBlocks = individualFingerprintBlocks(both, visible)
        assertTrue(fingerprintBlocks.isEmpty())
        val afterFirstRestore = both - first.exclusionSnapshot()
        val siblingIds = setOf(second.identity, "i${second.id}")
        assertTrue(individualFingerprintBlocks(afterFirstRestore, visible).isEmpty())
        val stillOffered = ideas(visible, excluded = siblingIds + individualFingerprintBlocks(afterFirstRestore, visible)).flatMap { it.photos }
        assertTrue("restored photo remains visible", stillOffered.contains(first))
        assertFalse("sibling remains excluded", stillOffered.contains(second))
        assertTrue(individualFingerprintBlocks(setOf("bad snapshot"), visible).isEmpty())
    }

    @Test fun recycledIdDoesNotHideOrMatchAnUnrelatedPhoto() {
        val old = shot(7, hash = 123L)
        val replacement = old.copy(time = old.time + 86_400_000L, fingerprint = 456L)
        val saved = listOf(old)
        val exclusions = setOf(old.identity, "i${old.id}") +
            individualFingerprintBlocks(setOf(old.exclusionSnapshot()), listOf(replacement))
        assertTrue(ideas(listOf(replacement), excluded = exclusions).flatMap { it.photos }.contains(replacement))
        assertNull(matchingExcludedCandidate(replacement, saved, listOf(replacement), busy = false))

        val corrected = replacement.copy(fingerprint = old.fingerprint)
        assertEquals(old, matchingExcludedCandidate(corrected, saved, listOf(corrected), busy = false))
        assertNull(matchingExcludedCandidate(corrected, saved, listOf(corrected), busy = true))
        val duplicate = corrected.copy(id = 99)
        assertNull(matchingExcludedCandidate(corrected, saved, listOf(corrected, duplicate), busy = false))
        assertTrue(individualFingerprintBlocks(setOf(old.exclusionSnapshot()), listOf(corrected, duplicate)).isEmpty())
    }

    @Test fun albumScopesMatchCameraAllOrOneVisibleBucket() {
        assertTrue(inAlbumScope("camera", 1L, "Camera"))
        assertTrue(inAlbumScope("camera", 2L, "camera"))
        assertFalse(inAlbumScope("camera", 3L, "Family"))
        assertTrue(inAlbumScope("all", 3L, "Family"))
        assertTrue(inAlbumScope("bucket:3", 3L, "Family"))
        assertFalse(inAlbumScope("bucket:3", 4L, "Family"))
        assertFalse(inAlbumScope("unknown", 3L, "Family"))
    }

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
