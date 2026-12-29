package com.peterish8.rosit.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction

data class MemoryWithAssets(
    @Embedded val memory: MemoryEntity,
    @Relation(parentColumn = "id", entityColumn = "id", associateBy = androidx.room.Junction(value = MemoryAssetEntity::class, parentColumn = "memoryId", entityColumn = "assetId")) val assets: List<AssetEntity>,
)

@Dao
interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMemory(entity: MemoryEntity): Long
    @Query("UPDATE memories SET title=:title, body=:body, story=:story, transcript=:transcript, sourceText=:sourceText, eventDate=:eventDate, favorite=:favorite, updatedAt=:at WHERE id=:id AND trashedAt IS NULL") suspend fun editMemory(id: String, title: String?, body: String?, story: String?, transcript: String?, sourceText: String?, eventDate: Long, favorite: Boolean, at: Long): Int
    @Query("UPDATE memories SET eventDate=:day, updatedAt=:at WHERE id=:id AND trashedAt IS NULL") suspend fun setDay(id: String, day: Long, at: Long): Int
    @Query("UPDATE memories SET transcript=:words, sourceText=:original WHERE id=:id AND trashedAt IS NULL")
    suspend fun appendVoiceWords(id: String, words: String?, original: String?): Int
    @Query("UPDATE memories SET updatedAt=:at WHERE id=:id AND trashedAt IS NULL") suspend fun touch(id: String, at: Long): Int
    @Query("SELECT COALESCE(MAX(position), -1) FROM memory_assets WHERE memoryId=:id") suspend fun lastPosition(id: String): Int
    @Query("DELETE FROM memory_assets WHERE memoryId=:id AND assetId IN (:assets)") suspend fun unlinkAssets(id: String, assets: List<String>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAsset(entity: AssetEntity): Long
    @Query("SELECT * FROM assets WHERE sha256=:sha256 LIMIT 1") suspend fun assetByHash(sha256: String): AssetEntity?
    @Query("SELECT * FROM assets WHERE id=:id LIMIT 1") suspend fun asset(id: String): AssetEntity?
    @Query("UPDATE memory_assets SET position=:position WHERE memoryId=:id AND assetId=:asset")
    suspend fun position(id: String, asset: String, position: Int): Int
    @Query("SELECT a.* FROM assets a JOIN memory_assets ma ON ma.assetId=a.id WHERE ma.memoryId=:memoryId ORDER BY ma.position") suspend fun orderedAssets(memoryId: String): List<AssetEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun linkAsset(entity: MemoryAssetEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun linkBucket(entity: MemoryBucketEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun linkPerson(entity: MemoryPersonEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun linkTag(entity: MemoryTagEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertBucket(entity: BucketEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPerson(entity: PersonEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDraft(entity: DraftEntity)
    @Query("UPDATE drafts SET clientSaveId=:clientSaveId, title=:title, body=:body, story=:story, transcript=:transcript, peopleIdsCsv=:peopleIdsCsv, tagIdsCsv=:tagIdsCsv, bucketIdsCsv=:bucketIdsCsv, sourceText=:sourceText, recordingTargetId=:recordingTargetId, eventDate=:eventDate, favorite=:favorite, updatedAt=:updatedAt WHERE id=:id") suspend fun updateDraft(id: String, clientSaveId: String, title: String?, body: String?, story: String?, transcript: String?, peopleIdsCsv: String, tagIdsCsv: String, bucketIdsCsv: String, sourceText: String?, recordingTargetId: String?, eventDate: Long, favorite: Boolean, updatedAt: Long)
    @Query("UPDATE drafts SET recordingTargetId=NULL, updatedAt=:at WHERE id=:draftId AND recordingTargetId=:memoryId") suspend fun clearRecordingTarget(draftId: String, memoryId: String, at: Long): Int
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDraftAsset(entity: DraftAssetEntity)
    @Query("DELETE FROM draft_assets WHERE draftId=:id") suspend fun clearDraftAssets(id: String)
    @Query("SELECT * FROM drafts WHERE id=:id") suspend fun draft(id: String): DraftEntity?
    @Query("SELECT * FROM drafts ORDER BY updatedAt DESC") suspend fun drafts(): List<DraftEntity>
    @Query("SELECT * FROM draft_assets WHERE draftId=:id ORDER BY position") suspend fun draftAssets(id: String): List<DraftAssetEntity>
    @Query("DELETE FROM drafts WHERE id=:id") suspend fun deleteDraft(id: String)
    @Query("SELECT * FROM save_receipts WHERE clientSaveId=:key LIMIT 1") suspend fun receipt(key: String): SaveReceiptEntity?
    @Query("SELECT * FROM memories WHERE id=:id LIMIT 1") suspend fun memoryEntity(id: String): MemoryEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertReceipt(entity: SaveReceiptEntity): Long
    @Query("UPDATE import_items SET state=:state, failure=:failure, stagingId=:stagingId, mimeType=:mimeType, byteCount=:byteCount, sha256=:sha256 WHERE batchId=:batchId AND ordinal=:ordinal") suspend fun updateImportItem(batchId: String, ordinal: Int, state: String, failure: String?, stagingId: String?, mimeType: String?, byteCount: Long?, sha256: String?)
    @Query("UPDATE import_batches SET completedAt=:at WHERE id=:id") suspend fun completeImportBatch(id: String, at: Long)
    @Query("SELECT * FROM import_batches WHERE completedAt IS NULL ORDER BY createdAt") suspend fun incompleteImportBatches(): List<ImportBatchEntity>
    @Query("SELECT * FROM import_items WHERE batchId=:batchId ORDER BY ordinal") suspend fun importItems(batchId: String): List<ImportItemEntity>
    @Query("SELECT COUNT(*) FROM memory_assets WHERE assetId=:id") suspend fun assetReferenceCount(id: String): Int
    @Query("SELECT * FROM assets") suspend fun allAssets(): List<AssetEntity>
    @Query("DELETE FROM assets WHERE id=:id") suspend fun deleteAsset(id: String)
    @Transaction @Query("SELECT * FROM memories WHERE trashedAt IS NULL ORDER BY eventDate DESC, createdAt DESC") suspend fun liveMemories(): List<MemoryWithAssets>
    @Transaction @Query("SELECT * FROM memories WHERE trashedAt IS NOT NULL ORDER BY trashedAt DESC") suspend fun trashedMemories(): List<MemoryWithAssets>
    @Transaction @Query("SELECT * FROM memories WHERE id=:id") suspend fun memory(id: String): MemoryWithAssets?
    @Transaction @Query("SELECT * FROM memories WHERE trashedAt IS NULL AND (title LIKE '%' || :query || '%' COLLATE NOCASE OR body LIKE '%' || :query || '%' COLLATE NOCASE OR story LIKE '%' || :query || '%' COLLATE NOCASE OR transcript LIKE '%' || :query || '%' COLLATE NOCASE OR sourceText LIKE '%' || :query || '%' COLLATE NOCASE OR id IN (SELECT mp.memoryId FROM memory_people mp JOIN people p ON p.id=mp.personId WHERE p.name LIKE '%' || :query || '%' COLLATE NOCASE) OR id IN (SELECT mt.memoryId FROM memory_tags mt JOIN tags t ON t.id=mt.tagId WHERE t.name LIKE '%' || :query || '%' COLLATE NOCASE)) ORDER BY eventDate DESC") suspend fun search(query: String): List<MemoryWithAssets>
    @Query("SELECT * FROM buckets ORDER BY pinned DESC, name COLLATE NOCASE") suspend fun buckets(): List<BucketEntity>
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE") suspend fun people(): List<PersonEntity>
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE") suspend fun tags(): List<TagEntity>
    @Query("SELECT * FROM people WHERE id IN (SELECT personId FROM memory_people WHERE memoryId=:id) ORDER BY name COLLATE NOCASE") suspend fun peopleFor(id: String): List<PersonEntity>
    @Query("SELECT * FROM tags WHERE id IN (SELECT tagId FROM memory_tags WHERE memoryId=:id) ORDER BY name COLLATE NOCASE") suspend fun tagsFor(id: String): List<TagEntity>
    @Query("SELECT * FROM memory_buckets WHERE memoryId=:memoryId") suspend fun bucketLinks(memoryId: String): List<MemoryBucketEntity>
    @Query("SELECT * FROM memory_people WHERE memoryId=:memoryId") suspend fun personLinks(memoryId: String): List<MemoryPersonEntity>
    @Query("SELECT * FROM memory_tags WHERE memoryId=:memoryId") suspend fun tagLinks(memoryId: String): List<MemoryTagEntity>
    @Query("DELETE FROM memory_buckets WHERE memoryId=:memoryId AND bucketId=:bucketId") suspend fun removeFromBucket(memoryId: String, bucketId: String)
    @Query("UPDATE memories SET favorite=:favorite, updatedAt=:at WHERE id=:id") suspend fun setFavorite(id: String, favorite: Boolean, at: Long)
    @Query("UPDATE memories SET trashedAt=:at, updatedAt=:at WHERE id=:id AND trashedAt IS NULL") suspend fun moveToTrash(id: String, at: Long)
    @Query("UPDATE memories SET trashedAt=NULL, updatedAt=:at WHERE id=:id") suspend fun restore(id: String, at: Long)
    @Query("DELETE FROM memories WHERE id=:id") suspend fun permanentlyDelete(id: String)
    @Query("DELETE FROM save_receipts WHERE memoryId=:id") suspend fun deleteReceipts(id: String)
    @Query("UPDATE buckets SET coverAssetId=NULL WHERE coverAssetId=:asset") suspend fun clearCover(asset: String)
    @Query("UPDATE buckets SET name=:name, color=:color, coverAssetId=:cover, pinned=:pinned, updatedAt=:at WHERE id=:id") suspend fun updateBucket(id: String, name: String, color: Int, cover: String?, pinned: Boolean, at: Long)
    @Query("DELETE FROM buckets WHERE id=:id") suspend fun deleteBucket(id: String)
    @Query("SELECT memoryId FROM memory_buckets WHERE bucketId=:id") suspend fun memoryIdsInBucket(id: String): List<String>
}

@Dao
interface SettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun set(setting: SettingEntity)
    @Query("SELECT value FROM settings WHERE `key`=:key") suspend fun get(key: String): String?
}
