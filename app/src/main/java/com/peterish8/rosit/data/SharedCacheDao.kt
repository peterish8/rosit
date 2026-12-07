package com.peterish8.rosit.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Private cache keyed by Google subject, so switching accounts never shares entries. */
@Entity(tableName = "shared_cache", primaryKeys = ["uid", "cacheKey"])
data class SharedCacheEntity(val uid: String, val cacheKey: String, val payload: String, val updatedAt: Long)

@Dao
interface SharedCacheDao {
    @Query("SELECT * FROM shared_cache WHERE uid = :uid AND cacheKey = :key LIMIT 1")
    suspend fun get(uid: String, key: String): SharedCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: SharedCacheEntity)

    @Query("DELETE FROM shared_cache WHERE uid = :uid AND cacheKey = :key")
    suspend fun remove(uid: String, key: String)
}
