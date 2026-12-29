package com.peterish8.rosit.data

import androidx.room.withTransaction
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock

private const val NO_BUCKET = "Bucket not found"
private const val NO_MEMORY = "Memory not found or is in Trash"
private const val IMAGE = "image/"

/** Storage boundary for UI and later feature phases. Invoke from a ViewModel/repository scope. */
class MemoryRepository(context: Context, private val db: RositDatabase) {
    private val dao = db.memoryDao()
    private val files = PrivateMediaStore(context)

    suspend fun save(draft: MemoryDraft): SaveReceipt = withContext(Dispatchers.IO) {
      require(draft.media.isNotEmpty() || listOf(draft.title, draft.body, draft.story, draft.transcript, draft.sourceText).any { !it.isNullOrBlank() }) { "A memory needs text or an attachment" }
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
            draft.journal?.let { require(it.id == draft.id); db.stories().journal(it) }
            dao.insertMemory(MemoryEntity(id = draft.id, clientSaveId = draft.clientSaveId, title = draft.title, body = draft.body, story = draft.story, transcript = draft.transcript, eventDate = draft.eventDate, createdAt = now, updatedAt = now, favorite = draft.favorite, sourceText = draft.sourceText))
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
            draft.journal?.let { require(it.id == draft.id); db.stories().journal(it) }
            dao.insertDraft(DraftEntity(id = draft.id, clientSaveId = draft.clientSaveId, title = draft.title, body = draft.body, eventDate = draft.eventDate, favorite = draft.favorite, updatedAt = now, story = draft.story, transcript = draft.transcript, sourceText = draft.sourceText, recordingTargetId = draft.recordingTargetId))
            dao.updateDraft(draft.id, draft.clientSaveId, draft.title, draft.body, draft.story, draft.transcript, draft.personIds.sorted().joinToString(","), draft.tagIds.sorted().joinToString(","), draft.bucketIds.sorted().joinToString(","), draft.sourceText, draft.recordingTargetId, draft.eventDate, draft.favorite, now)
            dao.clearDraftAssets(draft.id)
            draft.media.forEachIndexed { index, media -> dao.insertDraftAsset(DraftAssetEntity(draft.id, media.stagingId, media.mimeType, media.byteCount, media.sha256, index)) }
        }
    }
    suspend fun recoveredDraftsWithMedia(): List<RecoveredDraft> = withContext(Dispatchers.IO) {
        dao.drafts().map { entity ->
            val staged = dao.draftAssets(entity.id).map { StagedMedia(it.stagingId, it.mimeType, it.byteCount, it.sha256) }
            fun ids(csv: String) = csv.split(',').filter(String::isNotBlank).toSet()
            RecoveredDraft(MemoryDraft(entity.id, entity.clientSaveId, entity.title, entity.body, entity.story, entity.transcript, entity.eventDate, entity.favorite, ids(entity.peopleIdsCsv), ids(entity.tagIdsCsv), ids(entity.bucketIdsCsv), staged, entity.sourceText, db.stories().entry(entity.id), entity.recordingTargetId))
        }
    }
    /** Explicitly keep a recovered recording as a new memory; compare before clearing stale UI state. */
    suspend fun clearRecordingTarget(draftId: String, memoryId: String): Boolean = withContext(Dispatchers.IO) {
        db.withTransaction { dao.clearRecordingTarget(draftId, memoryId, System.currentTimeMillis()) == 1 }
    }
    suspend fun deleteDraft(id: String) = withContext(Dispatchers.IO) { db.withTransaction { dao.deleteDraft(id); db.stories().forgetDraft(id) } }
    suspend fun memory(id: String): MemoryRecord? = withContext(Dispatchers.IO) { dao.memory(id)?.toRecord(dao) }
    suspend fun timeline(): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.liveMemories().map { it.toRecord(dao) } }
    suspend fun trash(): List<MemoryRecord> = withContext(Dispatchers.IO) { dao.trashedMemories().map { it.toRecord(dao) } }
    suspend fun search(query: String): List<MemoryRecord> = withContext(Dispatchers.IO) { if (query.isBlank()) emptyList() else dao.search(query.trim()).map { it.toRecord(dao) } }
    suspend fun moveToTrash(id: String) = withContext(Dispatchers.IO) { dao.moveToTrash(id, System.currentTimeMillis()) }
    suspend fun restore(id: String) = withContext(Dispatchers.IO) { dao.restore(id, System.currentTimeMillis()) }
    suspend fun removeFromBucket(memoryId: String, bucketId: String) = withContext(Dispatchers.IO) { dao.removeFromBucket(memoryId, bucketId) }
    suspend fun permanentlyDelete(id: String) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val day = db.stories().entry(id)?.day
            check(db.stories().all().none { story ->
                val refs = org.json.JSONArray(story.refs)
                (0 until refs.length()).any { n ->
                    val ref = refs.getString(n)
                    ref == "memory:$id" || day != null && ref == "day:$day"
                }
            }) { "Remove this from its collection or chapter first." }
            dao.deleteReceipts(id)
            dao.permanentlyDelete(id)
            db.stories().forgetDraft(id)
            dao.allAssets().filter { dao.assetReferenceCount(it.id) == 0 }.forEach { dao.deleteAsset(it.id) } }
        reconcileMedia()
    }

    suspend fun setDay(id: String, day: Long) = db.withTransaction {
        check(db.stories().entry(id) == null) { "A journal entry belongs to its original day" }
        check(dao.setDay(id, day, System.currentTimeMillis()) == 1) { NO_MEMORY }
    }
    /** Puts more files behind what a memory has. Gives back the ones it did not have yet. */
    suspend fun addMedia(id: String, items: List<StagedMedia>, most: Int = Int.MAX_VALUE, voiceDraft: MemoryDraft? = null): List<String> = withContext(Dispatchers.IO) { PrivateMediaStore.mediaWriteLock.withLock {
        check(dao.memoryEntity(id)?.trashedAt == null && dao.memoryEntity(id) != null) { NO_MEMORY }
        if (voiceDraft != null) {
            check(items.size == 1 && items.single().mimeType.startsWith("audio/"))
            check(voiceDraft.recordingTargetId == id && dao.draft(voiceDraft.id)?.recordingTargetId == id) { "This recording is no longer waiting for that memory" }
        }
        // Chosen before anything is copied, so nothing is left over.
        val before = dao.orderedAssets(id); val room = (most - before.count { it.mimeType.startsWith(IMAGE) }).coerceAtLeast(0)
        val fresh = items.distinctBy { it.sha256 }.filter { item -> before.none { it.sha256 == item.sha256 } }; check(fresh.isEmpty() || room > 0) { "No room for more photos" }
        val promoted = fresh.take(room).map { it to files.promote(it) }; val now = System.currentTimeMillis()
        val attached = try { db.withTransaction {
            check(dao.touch(id, now) == 1) { NO_MEMORY }
            if (voiceDraft != null) {
                check(voiceDraft.recordingTargetId == id && dao.draft(voiceDraft.id)?.recordingTargetId == id) { "This recording is no longer waiting for that memory" }
                val old = checkNotNull(dao.memoryEntity(id))
                val extra = voiceDraft.transcript
                fun append(previous: String?) = listOfNotNull(previous, extra).filter(String::isNotBlank).joinToString("\n\n").ifBlank { null }
                val original = old.sourceText ?: if (old.transcript.isNullOrBlank())
                    listOfNotNull(old.body, old.story).filter(String::isNotBlank).joinToString("\n\n").ifBlank { null }
                else null
                check(dao.appendVoiceWords(id, append(old.transcript), original?.let(::append)) == 1)
                dao.deleteDraft(voiceDraft.id)
            }
            var at = dao.lastPosition(id)
            promoted.map { (item, file) ->
                dao.insertAsset(AssetEntity(newId(), item.sha256, item.mimeType, item.byteCount, files.relativePath(file), now))
                val asset = dao.assetByHash(item.sha256) ?: error("Asset metadata insert failed")
                dao.linkAsset(MemoryAssetEntity(id, asset.id, ++at)); asset.id
            }
        } } catch (e: Exception) {
            // Only the new copy goes. The draft and its staged sound are still there to try again.
            withContext(NonCancellable) { promoted.forEach { (item, file) -> if (dao.assetByHash(item.sha256) == null) file.discard() } }
            throw e
        }
        if (voiceDraft != null) items.forEach { runCatching { files.discardStage(it.stagingId) } }
        attached
    } }
    /** Reorder existing links only. Reject stale edits, including Undo after a photo was added. */
    suspend fun orderPhotos(id: String, expected: List<String>, next: List<String>) = db.withTransaction {
        val all = dao.orderedAssets(id)
        val photos = all.filter { it.mimeType.startsWith(IMAGE) }.map { it.id }
        require(photos == expected && next.size == photos.size && next.toSet() == photos.toSet())
        check(dao.touch(id, System.currentTimeMillis()) == 1)
        val ordered = next.iterator()
        all.forEachIndexed { index, asset ->
            val key = if (asset.mimeType.startsWith(IMAGE)) ordered.next() else asset.id
            check(dao.position(id, key, index) == 1)
        }
    }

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
    suspend fun deleteBucket(bucketId: String) = withContext(Dispatchers.IO) { dao.deleteBucket(bucketId) }
    /** Files each memory in exactly the buckets given, all together or not at all. Gives back where they were, so it can be undone. */
    suspend fun setBuckets(where: Map<String, Set<String>>): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        db.withTransaction { place(where) }
    }
    /** The same, but [change] starts from the buckets each memory is in at that moment, so two quick taps never undo each other. */
    suspend fun refile(ids: Collection<String>, change: (Set<String>) -> Set<String>): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        db.withTransaction {
            val known = dao.buckets().map { it.id }.toSet()
            place(ids.associateWith { id -> val now = dao.bucketLinks(id).map { it.bucketId }.toSet(); change(now).also { require(known.containsAll(it - now)) { NO_BUCKET } } })
        }
    }
    private suspend fun place(where: Map<String, Set<String>>): Map<String, Set<String>> {
        val known = dao.buckets().map { it.id }.toSet()
        return where.filterKeys { dao.memoryEntity(it) != null }.mapValues { (memoryId, wanted) ->
            val before = dao.bucketLinks(memoryId).map { it.bucketId }.toSet()
            // A bucket that is gone by now is passed over, but never at the price of every other one.
            require(wanted.isEmpty() || wanted.any { it in known }) { NO_BUCKET }
            (before - wanted).forEach { dao.removeFromBucket(memoryId, it) }
            ((wanted intersect known) - before).forEach { dao.linkBucket(MemoryBucketEntity(memoryId, it)) }
            before
        }
    }
    /** The name must be free, whatever its capitals. The bucket keeps its id, so every memory stays in it. */
    suspend fun renameBucket(bucketId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val clean = name.trim(); require(clean.isNotEmpty())
        db.withTransaction {
            val all = dao.buckets(); val old = checkNotNull(all.firstOrNull { it.id == bucketId }) { NO_BUCKET }
            if (all.any { it.id != bucketId && it.name.equals(clean, true) }) false
            else { dao.updateBucket(bucketId, clean, old.color, old.coverAssetId, old.pinned, System.currentTimeMillis()); true }
        }
    }
    /** Reads the bucket as it is now, so quick taps each count. */
    suspend fun changeBucket(bucketId: String, change: (BucketEntity) -> BucketEntity) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val next = change(checkNotNull(dao.buckets().firstOrNull { it.id == bucketId }) { NO_BUCKET })
            require(next.coverAssetId == null || dao.asset(next.coverAssetId) != null) { "Bucket cover asset not found" }
            dao.updateBucket(bucketId, next.name, next.color, next.coverAssetId, next.pinned, System.currentTimeMillis())
        }
    }
    /** Takes a bucket away, moving what it held [into] another when one is given. The memories themselves are never touched, in the bin or out of it. */
    suspend fun removeBucket(bucketId: String, into: String? = null): RemovedBucket = withContext(Dispatchers.IO) {
        db.withTransaction {
            val all = dao.buckets(); val old = checkNotNull(all.firstOrNull { it.id == bucketId }) { NO_BUCKET }
            require(into == null || into != bucketId && all.any { it.id == into }) { NO_BUCKET }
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
            check(dao.editMemory(draft.id, draft.title, draft.body, draft.story, draft.transcript, draft.sourceText, draft.eventDate, draft.favorite, System.currentTimeMillis()) == 1) { NO_MEMORY }
            val existingPeople = dao.personLinks(draft.id).map { it.personId }.toSet()
            val existingTags = dao.tagLinks(draft.id).map { it.tagId }.toSet()
            (existingPeople - draft.personIds).forEach { db.openHelper.writableDatabase.execSQL("DELETE FROM memory_people WHERE memoryId=? AND personId=?", arrayOf(draft.id, it)) }
            (existingTags - draft.tagIds).forEach { db.openHelper.writableDatabase.execSQL("DELETE FROM memory_tags WHERE memoryId=? AND tagId=?", arrayOf(draft.id, it)) }
            (draft.personIds - existingPeople).forEach { dao.linkPerson(MemoryPersonEntity(draft.id, it)) }
            (draft.tagIds - existingTags).forEach { dao.linkTag(MemoryTagEntity(draft.id, it)) }
        }
    }
    suspend fun createPerson(name: String): PersonEntity = withContext(Dispatchers.IO) { val n = name.trim(); require(n.isNotEmpty()); dao.insertPerson(PersonEntity(name = n)); dao.people().first { it.name.equals(n, true) } }

    private suspend fun MemoryWithAssets.toRecord(dao: MemoryDao): MemoryRecord = MemoryRecord(memory.id, memory.title, memory.body, memory.eventDate, memory.createdAt, memory.updatedAt, memory.favorite, memory.trashedAt, dao.orderedAssets(memory.id).map { AssetRecord(it.id, it.mimeType, it.byteCount, it.sha256) }, dao.bucketLinks(memory.id).map { it.bucketId }, dao.peopleFor(memory.id), dao.tagsFor(memory.id), memory.story, memory.transcript, memory.sourceText)
}
