package com.peterish8.rosit.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Slow work that must outlive the screen that asked for it. The draft it works on is saved first. */
@Entity(tableName = "jobs")
data class JobEntity(
    /** One letter per draft, so asking twice never makes two. */
    @PrimaryKey val draftId: String,
    val state: String,
    val attempts: Int,
    val startedAt: Long,
    val updatedAt: Long,
    val voice: Int,
    val message: String? = null,
)

/** The colour a letter's page takes from its photo. Losing this table loses nothing. */
@Entity(tableName = "photo_tints")
data class PhotoTintEntity(@PrimaryKey val assetId: String, val color: Int)

@Dao
interface V2Dao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putJob(job: JobEntity)
    @Query("SELECT * FROM jobs WHERE draftId=:id") suspend fun job(id: String): JobEntity?
    @Query("SELECT * FROM jobs") fun watchJobs(): Flow<List<JobEntity>>
    @Query("DELETE FROM jobs WHERE draftId=:id") suspend fun deleteJob(id: String)
    @Query("UPDATE drafts SET title=:title, story=:story, bucketIdsCsv=:buckets, updatedAt=:at WHERE id=:id AND title IS NULL AND story IS NULL")
    suspend fun fillDraft(id: String, title: String, story: String, buckets: String, at: Long): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTint(tint: PhotoTintEntity)
    @Query("SELECT * FROM photo_tints") suspend fun tints(): List<PhotoTintEntity>
    @Query("SELECT * FROM drafts ORDER BY updatedAt DESC") fun watchDrafts(): Flow<List<DraftEntity>>
    @Query("SELECT COUNT(*) FROM memories") fun watchMemoryCount(): Flow<Int>
}
