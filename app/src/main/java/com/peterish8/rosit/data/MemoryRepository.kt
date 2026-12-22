package com.peterish8.rosit.data

import androidx.room.withTransaction
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock

/** Storage boundary for UI and later feature phases. Invoke from a ViewModel/repository scope. */
class MemoryRepository(context: Context, private val db: RositDatabase) {
    private val dao = db.memoryDao()
    private val files = PrivateMediaStore(context)

    suspend fun save(draft: MemoryDraft): SaveReceipt = withContext(Dispatchers.IO) {
      require(draft.media.isNotEmpty() || listOf(draft.title, draft.body, draft.story, draft.transcript).any { !it.isNullOrBlank() }) { "A memory needs text or an attachment" }
      PrivateMediaStore.mediaWriteLock.withLock {
        dao.receipt(draft.clientSaveId)?.let {
            draft.media.forEach { item -> files.discardStage(item.stagingId) }
            return@withLock SaveReceipt(it.memoryId, it.savedAt)
        }
        val promoted = draft.media.map { it to files.promote(it) }
        val now = System.currentTimeMillis()
        val receipt = db.withTransaction {
            val existingMemory = dao.memoryEntity(draft.id)
            require(existingMemory == null) { "This memory ID is already in use" }
            dao.insertMemory(MemoryEntity(id = draft.id, clientSaveId = draft.clientSaveId, title = draft.title, body = draft.body, story = draft.story, transcript = draft.transcript, eventDate = draft.eventDate, createdAt = now, updatedAt = now, favorite = draft.favorite))
            promoted.forEachIndexed { index, (item, file) ->
                dao.insertAsset(AssetEntity(newId(), item.sha256, item.mimeType, item.byteCount, files.relativePath(file), now))
                val asset = dao.assetByHash(item.sha256) ?: error("Asset metadata insert failed")
                dao.linkAsset(MemoryAssetEntity(draft.id, asset.id, index))
            }
            draft.bucketIds.forEach { dao.linkBucket(MemoryBucketEntity(draft.id, it)) }
            draft.personIds.forEach { dao.linkPerson(MemoryPersonEntity(draft.id, it)) }
            draft.tagIds.forEach { dao.linkTag(MemoryTagEntity(draft.id, it)) }
            dao.insertReceipt(SaveReceiptEntity(draft.clientSaveId, draft.id, now))
            dao.deleteDraft(draft.id)
            SaveReceipt(draft.id, now)
        }
        draft.media.forEach { files.discardStage(it.stagingId) }
        receipt
      }
    }

    suspend fun saveDraft(draft: MemoryDraft) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.insertDraft(DraftEntity(id = draft.id, clientSaveId = draft.clientSaveId, title = draft.title, body = draft.body, eventDate = draft.eventDate, favorite = draft.favorite, updatedAt = now, story = draft.story, transcript = draft.transcript))
            dao.updateDraft(draft.id, draft.clientSaveId, draft.title, draft.body, draft.story, draft.transcript, draft.personIds.sorted().joinToString(","), draft.tagIds.sorted().joinToString(","), draft.bucketIds.sorted().joinToString(","), draft.eventDate, draft.favorite, now)
            dao.clearDraftAssets(draft.id)
            draft.media.forEachIndexed { index, media -> dao.insertDraftAsset(DraftAssetEntity(draft.id, media.stagingId, media.mimeType, media.byteCount, media.sha256, index)) }
        }
    }
    suspend fun recoveredDrafts(): List<DraftEntity> = withContext(Dispatchers.IO) { dao.drafts() }
    suspend fun recoveredDraftsWithMedia(): List<RecoveredDraft> = withContext(Dispatchers.IO) {
        dao.drafts().map { entity ->
            val staged = dao.draftAssets(entity.id).map { StagedMedia(it.stagingId, it.mimeType, it.byteCount, it.sha256) }
            fun ids(csv: String) = csv.split(',').filter(String::isNotBlank).toSet()
            RecoveredDraft(MemoryDraft(entity.id, entity.clientSaveId, entity.title, entity.body, entity.story, entity.transcript, entity.eventDate, entity.favorite, ids(entity.peopleIdsCsv), ids(entity.tagIdsCsv), ids(entity.bucketIdsCsv), staged))
        }
    }
    suspend fun stagedMediaFile(stagingId: String): java.io.File? = withContext(Dispatchers.IO) {
        files.stagedFile(stagingId).takeIf { it.isFile }
    }
    suspend fun deleteDraft(id: String) = withContext(Dispatchers.IO) { dao.deleteDraft(id) }
    suspend fun memory(id: String): MemoryRecord? = withContext(Dispatchers.IO) { dao.memory(id)?.toRecord(dao) }
    suspend fun timeline(): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.liveMemories().map { it.toRecord(dao) } }
    suspend fun timelineBetween(startInclusive: Long, endExclusive: Long): List<MemoryRecord> = withContext(Dispatchers.IO) {
        require(endExclusive > startInclusive)
        dao.memoriesBetween(startInclusive, endExclusive).map { it.toRecord(dao) }
    }
    suspend fun favorites(): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.favorites().map { it.toRecord(dao) } }
    suspend fun trash(): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.trashedMemories().map { it.toRecord(dao) } }
    suspend fun search(query: String): List<MemoryRecord> = withContext(Dispatchers.IO) { if (query.isBlank()) emptyList() else dao.search(query.trim()).map { it.toRecord(dao) } }
    suspend fun setFavorite(id: String, value: Boolean) = withContext(Dispatchers.IO) { dao.setFavorite(id, value, System.currentTimeMillis()) }
    suspend fun moveToTrash(id: String) = withContext(Dispatchers.IO) { dao.moveToTrash(id, System.currentTimeMillis()) }
    suspend fun restore(id: String) = withContext(Dispatchers.IO) { dao.restore(id, System.currentTimeMillis()) }
    suspend fun removeFromBucket(memoryId: String, bucketId: String) = withContext(Dispatchers.IO) { dao.removeFromBucket(memoryId, bucketId) }
    suspend fun permanentlyDelete(id: String) = withContext(Dispatchers.IO) {
        db.withTransaction { dao.deleteReceipts(id); dao.permanentlyDelete(id); dao.allAssets().filter { dao.assetReferenceCount(it.id) == 0 }.forEach { dao.deleteAsset(it.id) } }
        reconcileMedia()
    }

    suspend fun setDay(id: String, day: Long) = withContext(Dispatchers.IO) { check(dao.setDay(id, day, System.currentTimeMillis()) == 1) { "Memory not found or is in Trash" } }
    /** Puts more files behind what a memory has. Gives back the ones it did not have yet. */
    suspend fun addMedia(id: String, items: List<StagedMedia>, most: Int = Int.MAX_VALUE): List<String> = withContext(Dispatchers.IO) { PrivateMediaStore.mediaWriteLock.withLock {
        check(dao.memoryEntity(id)?.trashedAt == null && dao.memoryEntity(id) != null) { "Memory not found or is in Trash" }
        // Chosen before anything is copied, so nothing is left over.
        val before = dao.orderedAssets(id); val room = (most - before.count { it.mimeType.startsWith("image/") }).coerceAtLeast(0)
        val fresh = items.distinctBy { it.sha256 }.filter { item -> before.none { it.sha256 == item.sha256 } }; check(fresh.isEmpty() || room > 0) { "No room for more photos" }
        val promoted = fresh.take(room).map { it to files.promote(it) }; val now = System.currentTimeMillis()
        db.withTransaction {
            check(dao.touch(id, now) == 1) { "Memory not found or is in Trash" }
            var at = dao.lastPosition(id)
            promoted.map { (item, file) ->
                dao.insertAsset(AssetEntity(newId(), item.sha256, item.mimeType, item.byteCount, files.relativePath(file), now))
                val asset = dao.assetByHash(item.sha256) ?: error("Asset metadata insert failed")
                dao.linkAsset(MemoryAssetEntity(id, asset.id, ++at)); asset.id
            }
        }
    } }
    suspend fun removeMedia(id: String, assets: List<String>) = withContext(Dispatchers.IO) {
        PrivateMediaStore.mediaWriteLock.withLock { db.withTransaction { dao.unlinkAssets(id, assets); dao.touch(id, System.currentTimeMillis()); assets.filter { dao.assetReferenceCount(it) == 0 }.forEach { dao.clearCover(it); dao.deleteAsset(it) } } }
        reconcileMedia()
    }

    suspend fun reconcileMedia() = withContext(Dispatchers.IO) { PrivateMediaStore.mediaWriteLock.withLock {
        val paths = dao.allAssets().map { it.relativePath }.toSet()
        val stages = db.openHelper.readableDatabase.query("SELECT stagingId FROM draft_assets UNION SELECT stagingId FROM import_items WHERE state!='saved' AND stagingId IS NOT NULL").use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        files.reconcile(paths, stages)
    } }

    suspend fun createBucket(name: String, color: Int = 0): BucketEntity = withContext(Dispatchers.IO) {
        val clean = name.trim(); require(clean.isNotEmpty())
        // "chai" and "Chai" are the same bucket to a person, though not to the database.
        db.withTransaction { dao.buckets().firstOrNull { it.name.equals(clean, true) } ?: BucketEntity(name = clean, color = color).also { check(dao.insertBucket(it) != -1L) } }
    }
    suspend fun buckets(): List<BucketEntity> = withContext(Dispatchers.IO) { dao.buckets() }
    suspend fun bucketCount(bucketId: String): Int = withContext(Dispatchers.IO) { dao.bucketCount(bucketId) }
    suspend fun updateBucket(bucketId: String, name: String, color: Int, coverAssetId: String?, pinned: Boolean) = withContext(Dispatchers.IO) {
        val clean = name.trim(); require(clean.isNotEmpty())
        require(coverAssetId == null || dao.asset(coverAssetId) != null) { "Bucket cover asset not found" }
        dao.updateBucket(bucketId, clean, color, coverAssetId, pinned, System.currentTimeMillis())
    }
    suspend fun deleteBucket(bucketId: String) = withContext(Dispatchers.IO) { dao.deleteBucket(bucketId) }
    suspend fun memoriesInBucket(bucketId: String): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.memoriesInBucket(bucketId).map { it.toRecord(dao) } }
    suspend fun addToBucket(memoryId: String, bucketId: String) = withContext(Dispatchers.IO) {
        require(dao.memoryEntity(memoryId) != null && dao.buckets().any { it.id == bucketId }) { "Memory or bucket not found" }
        dao.linkBucket(MemoryBucketEntity(memoryId, bucketId))
    }
    /** Hold-to-sort: all changes land together or not at all, so success can be confirmed honestly. */
    suspend fun fileInBuckets(memoryIds: Collection<String>, add: Set<String>, remove: Set<String> = emptySet()) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val known = dao.buckets().map { it.id }.toSet()
            require(known.containsAll(add)) { "Bucket not found" }
            memoryIds.forEach { memoryId ->
                require(dao.memoryEntity(memoryId) != null) { "Memory not found" }
                add.forEach { dao.linkBucket(MemoryBucketEntity(memoryId, it)) }
                remove.forEach { dao.removeFromBucket(memoryId, it) }
            }
        }
    }
    /** Files each memory in exactly the buckets given, all together or not at all. Gives back where they were, so it can be undone. */
    suspend fun setBuckets(where: Map<String, Set<String>>): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        db.withTransaction { place(where) }
    }
    /** The same, but [change] starts from the buckets each memory is in at that moment, so two quick taps never undo each other. */
    suspend fun refile(ids: Collection<String>, change: (Set<String>) -> Set<String>): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        db.withTransaction {
            val known = dao.buckets().map { it.id }.toSet()
            place(ids.associateWith { id -> val now = dao.bucketLinks(id).map { it.bucketId }.toSet(); change(now).also { require(known.containsAll(it - now)) { "Bucket not found" } } })
        }
    }
    private suspend fun place(where: Map<String, Set<String>>): Map<String, Set<String>> {
        val known = dao.buckets().map { it.id }.toSet()
        return where.filterKeys { dao.memoryEntity(it) != null }.mapValues { (memoryId, wanted) ->
            val before = dao.bucketLinks(memoryId).map { it.bucketId }.toSet()
            // A bucket that is gone by now is passed over, but never at the price of every other one.
            require(wanted.isEmpty() || wanted.any { it in known }) { "Bucket not found" }
            (before - wanted).forEach { dao.removeFromBucket(memoryId, it) }
            ((wanted intersect known) - before).forEach { dao.linkBucket(MemoryBucketEntity(memoryId, it)) }
            before
        }
    }
    /** The name must be free, whatever its capitals. The bucket keeps its id, so every memory stays in it. */
    suspend fun renameBucket(bucketId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val clean = name.trim(); require(clean.isNotEmpty())
        db.withTransaction {
            val all = dao.buckets(); val old = checkNotNull(all.firstOrNull { it.id == bucketId }) { "Bucket not found" }
            if (all.any { it.id != bucketId && it.name.equals(clean, true) }) false
            else { dao.updateBucket(bucketId, clean, old.color, old.coverAssetId, old.pinned, System.currentTimeMillis()); true }
        }
    }
    /** Reads the bucket as it is now, so quick taps each count. */
    suspend fun changeBucket(bucketId: String, change: (BucketEntity) -> BucketEntity) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val next = change(checkNotNull(dao.buckets().firstOrNull { it.id == bucketId }) { "Bucket not found" })
            require(next.coverAssetId == null || dao.asset(next.coverAssetId) != null) { "Bucket cover asset not found" }
            dao.updateBucket(bucketId, next.name, next.color, next.coverAssetId, next.pinned, System.currentTimeMillis())
        }
    }
    /** Takes a bucket away, moving what it held [into] another when one is given. The memories themselves are never touched, in the bin or out of it. */
    suspend fun removeBucket(bucketId: String, into: String? = null): RemovedBucket = withContext(Dispatchers.IO) {
        db.withTransaction {
            val all = dao.buckets(); val old = checkNotNull(all.firstOrNull { it.id == bucketId }) { "Bucket not found" }
            require(into == null || into != bucketId && all.any { it.id == into }) { "Bucket not found" }
            val before = dao.memoryIdsInBucket(bucketId).associateWith { id -> dao.bucketLinks(id).map { it.bucketId }.toSet() }
            if (into != null) before.keys.forEach { dao.linkBucket(MemoryBucketEntity(it, into)) }
            dao.deleteBucket(bucketId)
            RemovedBucket(old, before)
        }
    }
    suspend fun bringBack(removed: RemovedBucket) = withContext(Dispatchers.IO) {
        db.withTransaction { check(dao.insertBucket(removed.bucket) != -1L) { "That bucket name is in use" }; place(removed.where) }
    }
    suspend fun setFavorite(ids: Collection<String>, value: Boolean) = withContext(Dispatchers.IO) {
        db.withTransaction { val now = System.currentTimeMillis(); ids.forEach { dao.setFavorite(it, value, now) } }
    }
    suspend fun restore(ids: Collection<String>) = withContext(Dispatchers.IO) {
        db.withTransaction { val now = System.currentTimeMillis(); ids.forEach { dao.restore(it, now) } }
    }
    suspend fun moveToTrash(ids: Collection<String>) = withContext(Dispatchers.IO) {
        db.withTransaction { val now = System.currentTimeMillis(); ids.forEach { dao.moveToTrash(it, now) } }
    }
    suspend fun editMemory(draft: MemoryDraft) = withContext(Dispatchers.IO) {
        db.withTransaction {
            check(dao.editMemory(draft.id, draft.title, draft.body, draft.story, draft.transcript, draft.eventDate, draft.favorite, System.currentTimeMillis()) == 1) { "Memory not found or is in Trash" }
            val existingPeople = dao.personLinks(draft.id).map { it.personId }.toSet()
            val existingTags = dao.tagLinks(draft.id).map { it.tagId }.toSet()
            (existingPeople - draft.personIds).forEach { db.openHelper.writableDatabase.execSQL("DELETE FROM memory_people WHERE memoryId=? AND personId=?", arrayOf(draft.id, it)) }
            (existingTags - draft.tagIds).forEach { db.openHelper.writableDatabase.execSQL("DELETE FROM memory_tags WHERE memoryId=? AND tagId=?", arrayOf(draft.id, it)) }
            (draft.personIds - existingPeople).forEach { dao.linkPerson(MemoryPersonEntity(draft.id, it)) }
            (draft.tagIds - existingTags).forEach { dao.linkTag(MemoryTagEntity(draft.id, it)) }
        }
    }
    suspend fun assetFile(assetId: String): java.io.File? = withContext(Dispatchers.IO) { dao.asset(assetId)?.let { files.file(it.relativePath).takeIf { file -> file.isFile } } }
    suspend fun persistFirstSaveReceipt(receipt: SaveReceipt, preferences: RositPreferenceStore) = withContext(Dispatchers.IO) {
        val canonical = dao.receiptForMemory(receipt.memoryId) ?: error("The save receipt is not in the local library")
        preferences.markFirstReceipt(SaveReceipt(canonical.memoryId, canonical.savedAt))
    }
    suspend fun recoverFirstSaveReceipt(preferences: RositPreferenceStore): SaveReceipt? = withContext(Dispatchers.IO) {
        val stored = preferences.current().firstSaveReceiptId
        if (stored != null) dao.receiptForMemory(stored)?.let { SaveReceipt(it.memoryId, it.savedAt) }
        else dao.firstReceipt()?.let { SaveReceipt(it.memoryId, it.savedAt).also { receipt -> preferences.markFirstReceipt(receipt) } }
    }
    suspend fun saveFirstMemory(draft: MemoryDraft, preferences: RositPreferenceStore): SaveReceipt {
        val receipt = save(draft)
        persistFirstSaveReceipt(receipt, preferences)
        return receipt
    }
    suspend fun createPerson(name: String): PersonEntity = withContext(Dispatchers.IO) { val n = name.trim(); require(n.isNotEmpty()); dao.insertPerson(PersonEntity(name = n)); dao.people().first { it.name.equals(n, true) } }
    suspend fun createTag(name: String): TagEntity = withContext(Dispatchers.IO) { val n = name.trim(); require(n.isNotEmpty()); dao.insertTag(TagEntity(name = n)); dao.tags().first { it.name.equals(n, true) } }
    suspend fun people(): List<PersonEntity> = withContext(Dispatchers.IO) { dao.people() }
    suspend fun tags(): List<TagEntity> = withContext(Dispatchers.IO) { dao.tags() }

    private suspend fun MemoryWithAssets.toRecord(dao: MemoryDao): MemoryRecord = MemoryRecord(memory.id, memory.title, memory.body, memory.eventDate, memory.createdAt, memory.updatedAt, memory.favorite, memory.trashedAt, dao.orderedAssets(memory.id).map { AssetRecord(it.id, it.mimeType, it.byteCount, it.sha256) }, dao.bucketLinks(memory.id).map { it.bucketId }, dao.peopleFor(memory.id), dao.tagsFor(memory.id), memory.story, memory.transcript)
}
