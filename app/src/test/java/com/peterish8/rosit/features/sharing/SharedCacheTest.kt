package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.data.SharedCacheDao
import com.peterish8.rosit.data.SharedCacheEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedCacheTest {
    private class FakeDao : SharedCacheDao {
        val entries = mutableMapOf<Pair<String, String>, SharedCacheEntity>()
        override suspend fun get(uid: String, key: String) = entries[uid to key]
        override suspend fun put(entry: SharedCacheEntity) { entries[entry.uid to entry.cacheKey] = entry }
        override suspend fun remove(uid: String, key: String) { entries.remove(uid to key) }
    }

    @Test fun snapshotsAreScopedByAccountAndCanBeInvalidated() = runBlocking {
        val dao = FakeDao()
        val cache = SharedCache(dao)
        val page = SharedPage(listOf(SharedBucket("id", "Family", "owner")), "cursor")
        cache.saveBuckets("alice", page)
        assertEquals(page, cache.buckets("alice"))
        assertNull(cache.buckets("bob"))
        cache.removeBuckets("alice")
        assertNull(cache.buckets("alice"))
    }

    @Test fun preservesNullableMediaAndIgnoresMalformedSnapshots() = runBlocking {
        val dao = FakeDao()
        val cache = SharedCache(dao)
        val page = SharedPage(listOf(SharedContribution("id", "note", "member", "Tea", null)), null)
        cache.saveContributions("alice", "bucket", page)
        assertEquals(page, cache.contributions("alice", "bucket"))
        dao.put(SharedCacheEntity("alice", "bucket:bucket", "not-json", 0))
        assertNull(cache.contributions("alice", "bucket"))
    }

    @Test fun keepsOfflineSnapshotsBoundedAfterLoadingMorePages() = runBlocking {
        val cache = SharedCache(FakeDao())
        val rows = (1..80).map { SharedBucket("id$it", "Bucket $it", "member") }
        cache.saveBuckets("alice", SharedPage(rows, null))
        val restored = checkNotNull(cache.buckets("alice"))
        assertEquals(rows.take(SharedCache.MAX_SNAPSHOT_ITEMS), restored.items)
    }
}
