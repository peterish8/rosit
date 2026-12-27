package com.peterish8.rosit.data

import androidx.room.*

/** The ISO day is the journal identity. A draft retains its id when it becomes a memory. */
@Entity(tableName = "journal_entries")
data class JournalRow(
    @PrimaryKey val id: String, val day: String, val created: Long, val zone: String,
    val started: Long? = null, val ended: Long? = null,
)

@Entity(tableName = "life_stories")
data class StoryRow(
    @PrimaryKey val id: String, val kind: String, val title: String,
    val description: String, val start: String?, val end: String?, val refs: String,
    val created: Long, val updated: Long,
)

@Dao interface StoriesDao {
    @Query("SELECT * FROM life_stories ORDER BY updated DESC") suspend fun all(): List<StoryRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(row: StoryRow)
    @Query("DELETE FROM life_stories WHERE id=:id") suspend fun remove(id: String)
    @Query("SELECT * FROM journal_entries ORDER BY created, id") suspend fun entries(): List<JournalRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun journal(row: JournalRow)
    @Query("SELECT * FROM journal_entries WHERE id=:id") suspend fun entry(id: String): JournalRow?
    @Query("DELETE FROM journal_entries WHERE id=:id AND NOT EXISTS(SELECT 1 FROM memories WHERE id=:id)")
    suspend fun forgetDraft(id: String)
}
