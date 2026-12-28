package com.peterish8.rosit.data

import android.net.Uri

/** User-authored content. All dates are UTC epoch milliseconds; eventDate is user-editable. */
data class MemoryDraft(
    val id: String = newId(),
    val clientSaveId: String = newId(),
    val title: String? = null,
    val body: String? = null,
    val story: String? = null,
    val transcript: String? = null,
    val eventDate: Long = System.currentTimeMillis(),
    val favorite: Boolean = false,
    val personIds: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val bucketIds: Set<String> = emptySet(),
    val media: List<StagedMedia> = emptyList(),
    val sourceText: String? = null,
    val journal: JournalRow? = null,
    /** Existing memory chosen for an in-progress Add recording. Null for ordinary drafts. */
    val recordingTargetId: String? = null,
)

data class StagedMedia(val stagingId: String, val mimeType: String, val byteCount: Long, val sha256: String)
data class MemoryRecord(
    val id: String, val title: String?, val body: String?, val eventDate: Long,
    val createdAt: Long, val updatedAt: Long, val favorite: Boolean, val trashedAt: Long?,
    val assets: List<AssetRecord> = emptyList(), val buckets: List<String> = emptyList(),
    val people: List<PersonEntity> = emptyList(), val tags: List<TagEntity> = emptyList(),
    val story: String? = null, val transcript: String? = null,
    val sourceText: String? = null,
)
data class AssetRecord(val id: String, val mimeType: String, val byteCount: Long, val sha256: String)
/** A bucket that was taken away, and which buckets its memories were in, so it can come back as it was. */
data class RemovedBucket(val bucket: BucketEntity, val where: Map<String, Set<String>>)
data class SaveReceipt(val memoryId: String, val savedAt: Long)
data class RecoveredDraft(val draft: MemoryDraft)
data class ImportFailure(val uri: Uri, val reason: String)
data class ImportResult(val savedMemoryIds: List<String>, val failures: List<ImportFailure>)

internal fun newId(): String = java.util.UUID.randomUUID().toString()
