package com.peterish8.rosit.ui.guide

import com.peterish8.rosit.data.AssetRecord
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.ui.LibraryState
import org.junit.Assert.*
import org.junit.Test

class JourneyModelTest {
    @Test fun `guide is opt-in and reminder survives round trip`() {
        val initial = JourneyPreferences()
        assertFalse(initial.visible(100))
        val later = initial.copy(enabled = true).remindLater(100)
        assertEquals(later, JourneyPreferences.decode(later.encode()))
        assertFalse(later.visible(later.remindAfter - 1))
        assertTrue(later.visible(later.remindAfter))
        assertEquals(initial, JourneyPreferences.decode("bad data"))
    }

    @Test fun `optional media skip advances but chooser is a distinct final step`() {
        val facts = JourneyFacts(true, true, false, true)
        val progress = JourneyProgress(facts, JourneyPreferences(enabled = true))
        assertEquals(JourneyStep.AddMedia, progress.next)
        val skipped = progress.copy(preferences = progress.preferences.copy(mediaSkipped = true))
        assertEquals(JourneyStep.SharePostcard, skipped.next)
        assertFalse(skipped.complete(JourneyStep.SharePostcard))
        // Opening a system chooser cannot establish that anything was sent.
        assertEquals(JourneyStep.SharePostcard, skipped.copy(preferences = skipped.preferences.copy(chooserOpened = true)).next)
    }

    @Test fun `memories in deleted buckets and unrelated media do not count`() {
        val bucket = BucketEntity(id = "b", name = "Together", color = 0)
        val media = AssetRecord("a", "image/jpeg", 10, "sha")
        fun memory(id: String, buckets: List<String>, assets: List<AssetRecord>) = MemoryRecord(
            id, null, "note", 1, 1, 1, false, null, assets = assets, buckets = buckets,
        )
        val unrelated = memory("1", listOf("deleted"), listOf(media))
        val filed = memory("2", listOf("b"), emptyList())
        val facts = JourneyFacts.from(LibraryState(loading = false, buckets = listOf(bucket), memories = listOf(unrelated, filed)), false)
        assertTrue(facts.bucketExists)
        assertTrue(facts.memoryInBucket)
        assertFalse(facts.bucketMemoryHasMedia)
        assertTrue(JourneyFacts.from(LibraryState(loading = false, buckets = listOf(bucket), memories = listOf(filed.copy(assets = listOf(media)))), false).bucketMemoryHasMedia)
    }
}
