package com.peterish8.rosit.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "memories", indices = [Index("eventDate"), Index("updatedAt"), Index("trashedAt")])
data class MemoryEntity(
    @PrimaryKey val id: String,
    val clientSaveId: String,
    val title: String?,
    val body: String?,
    val story: String? = null,
    val transcript: String? = null,
    val eventDate: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val favorite: Boolean,
    val trashedAt: Long? = null,
    val sourceText: String? = null,
)

@Entity(tableName = "assets", indices = [Index(value = ["sha256"], unique = true)])
data class AssetEntity(
    @PrimaryKey val id: String,
    val sha256: String,
    val mimeType: String,
    val byteCount: Long,
    val relativePath: String,
    val createdAt: Long,
)

@Entity(tableName = "memory_assets", primaryKeys = ["memoryId", "assetId"],
    foreignKeys = [ForeignKey(entity = MemoryEntity::class, parentColumns = ["id"], childColumns = ["memoryId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = AssetEntity::class, parentColumns = ["id"], childColumns = ["assetId"], onDelete = ForeignKey.CASCADE)], indices = [Index("assetId")])
data class MemoryAssetEntity(val memoryId: String, val assetId: String, val position: Int)

@Entity(tableName = "buckets", indices = [Index(value = ["name"], unique = true)])
data class BucketEntity(@PrimaryKey val id: String = newId(), val name: String, val color: Int, val coverAssetId: String? = null, val pinned: Boolean = false, val createdAt: Long = System.currentTimeMillis(), val updatedAt: Long = createdAt)

@Entity(tableName = "memory_buckets", primaryKeys = ["memoryId", "bucketId"], foreignKeys = [ForeignKey(entity = MemoryEntity::class, parentColumns = ["id"], childColumns = ["memoryId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = BucketEntity::class, parentColumns = ["id"], childColumns = ["bucketId"], onDelete = ForeignKey.CASCADE)], indices = [Index("bucketId")])
data class MemoryBucketEntity(val memoryId: String, val bucketId: String)

@Entity(tableName = "people", indices = [Index(value = ["name"], unique = true)])
data class PersonEntity(@PrimaryKey val id: String = newId(), val name: String, val createdAt: Long = System.currentTimeMillis())
@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(@PrimaryKey val id: String = newId(), val name: String, val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "memory_people", primaryKeys = ["memoryId", "personId"], foreignKeys = [ForeignKey(entity = MemoryEntity::class, parentColumns = ["id"], childColumns = ["memoryId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"], onDelete = ForeignKey.CASCADE)], indices = [Index("personId")])
data class MemoryPersonEntity(val memoryId: String, val personId: String)
@Entity(tableName = "memory_tags", primaryKeys = ["memoryId", "tagId"], foreignKeys = [ForeignKey(entity = MemoryEntity::class, parentColumns = ["id"], childColumns = ["memoryId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE)], indices = [Index("tagId")])
data class MemoryTagEntity(val memoryId: String, val tagId: String)

@Entity(tableName = "drafts", indices = [Index("updatedAt")])
data class DraftEntity(@PrimaryKey val id: String, val clientSaveId: String, val title: String?, val body: String?, val eventDate: Long, val favorite: Boolean, val updatedAt: Long, val story: String? = null, val transcript: String? = null, @ColumnInfo(defaultValue = "''") val peopleIdsCsv: String = "", @ColumnInfo(defaultValue = "''") val tagIdsCsv: String = "", @ColumnInfo(defaultValue = "''") val bucketIdsCsv: String = "", val sourceText: String? = null, val recordingTargetId: String? = null)
@Entity(tableName = "draft_assets", primaryKeys = ["draftId", "stagingId"], foreignKeys = [ForeignKey(entity = DraftEntity::class, parentColumns = ["id"], childColumns = ["draftId"], onDelete = ForeignKey.CASCADE)])
data class DraftAssetEntity(val draftId: String, val stagingId: String, val mimeType: String, val byteCount: Long, val sha256: String, @ColumnInfo(defaultValue = "0") val position: Int = 0)

@Entity(tableName = "save_receipts", indices = [Index(value = ["clientSaveId"], unique = true)])
data class SaveReceiptEntity(@PrimaryKey val clientSaveId: String, val memoryId: String, val savedAt: Long)
@Entity(tableName = "import_batches")
data class ImportBatchEntity(@PrimaryKey val id: String, val createdAt: Long, val completedAt: Long? = null)
@Entity(tableName = "import_items", primaryKeys = ["batchId", "ordinal"], foreignKeys = [ForeignKey(entity = ImportBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"], onDelete = ForeignKey.CASCADE)])
data class ImportItemEntity(val batchId: String, val ordinal: Int, val stagingId: String?, val sourceLabel: String, val state: String, val failure: String? = null, val mimeType: String? = null, val byteCount: Long? = null, val sha256: String? = null)

@Entity(tableName = "settings", indices = [Index("key", unique = true)])
data class SettingEntity(@PrimaryKey val key: String, val value: String)
