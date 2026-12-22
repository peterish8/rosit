package com.peterish8.rosit.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.util.Locale

/** Copy incoming grants immediately; persisted progress never depends on a temporary URI grant. */
class ShareImportCoordinator(context: Context, private val db: RositDatabase, private val repository: MemoryRepository) {
    private val resolver = context.contentResolver
    private val files = PrivateMediaStore(context)
    private val dao = db.memoryDao()

    suspend fun importIntent(intent: Intent): ImportResult {
        val uris = sharedUris(intent)
        require(uris.isNotEmpty()) { "The share did not include a file" }
        return importUris(uris)
    }

    /** Collect every standard Android share location so mixed attachments stay in one capture. */
    fun sharedUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> (listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri, intent.data) + clipUris(intent)).distinct()
        Intent.ACTION_SEND_MULTIPLE -> ((intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: arrayListOf()) + listOfNotNull(intent.data) + clipUris(intent)).distinct()
        else -> emptyList()
    }

    suspend fun importUris(uris: List<Uri>): ImportResult = withContext(Dispatchers.IO) {
        val batchId = newId(); val now = System.currentTimeMillis()
        dao.insertImportBatch(ImportBatchEntity(batchId, now))
        uris.forEachIndexed { i, uri -> dao.insertImportItem(ImportItemEntity(batchId, i, null, uri.toString().take(512), "pending")) }
        val saved = mutableListOf<String>(); val failed = mutableListOf<ImportFailure>()
        uris.forEachIndexed { i, uri ->
            var staged: StagedMedia? = null
            try {
                require(isAllowedExternalUri(uri, contextPackageName)) { "Only readable content shared by another app is supported" }
                try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { /* copying below remains sufficient while the transient grant is active */ } catch (_: IllegalArgumentException) { }
                staged = files.stage(resolver, uri)
                val item = staged!!
                db.withTransaction { dao.updateImportItem(batchId, i, "staged", null, item.stagingId, item.mimeType, item.byteCount, item.sha256) }
                val key = "share:${item.sha256}"
                val receipt = repository.save(MemoryDraft(clientSaveId = key, title = null, body = null, eventDate = now, media = listOf(item)))
                saved += receipt.memoryId
                db.withTransaction { dao.updateImportItem(batchId, i, "saved", null, item.stagingId, item.mimeType, item.byteCount, item.sha256) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.message ?: "Could not save this item"
                failed += ImportFailure(uri, reason)
                db.withTransaction { dao.updateImportItem(batchId, i, "failed", reason.take(500), staged?.stagingId, staged?.mimeType, staged?.byteCount, staged?.sha256) }
            }
        }
        if (failed.isEmpty()) dao.completeImportBatch(batchId, System.currentTimeMillis())
        ImportResult(saved, failed)
    }

    suspend fun incompleteImports(): List<Pair<ImportBatchEntity, List<ImportItemEntity>>> = withContext(Dispatchers.IO) {
        dao.incompleteImportBatches().map { it to dao.importItems(it.id) }
    }

    /** Attach a reselected item after a temporary share grant expired or a copy failed. */
    suspend fun retryWithReselectedUri(batchId: String, ordinal: Int, uri: Uri): SaveReceipt = withContext(Dispatchers.IO) {
        require(isAllowedExternalUri(uri)) { "Only readable content shared by another app is supported" }
        require(dao.importItems(batchId).any { it.ordinal == ordinal }) { "Import item not found" }
        val staged = files.stage(resolver, uri)
        dao.updateImportItem(batchId, ordinal, "staged", null, staged.stagingId, staged.mimeType, staged.byteCount, staged.sha256)
        val receipt = repository.save(MemoryDraft(clientSaveId = "share:${staged.sha256}", eventDate = System.currentTimeMillis(), media = listOf(staged)))
        dao.updateImportItem(batchId, ordinal, "saved", null, staged.stagingId, staged.mimeType, staged.byteCount, staged.sha256)
        if (dao.importItems(batchId).all { it.state == "saved" }) dao.completeImportBatch(batchId, System.currentTimeMillis())
        receipt
    }

    suspend fun resumeStagedImports(): ImportResult = withContext(Dispatchers.IO) {
        val saved = mutableListOf<String>(); val failures = mutableListOf<ImportFailure>()
        incompleteImports().forEach { (batch, items) ->
            items.filter { it.state == "staged" || it.state == "pending" }.forEach { row ->
                val uri = Uri.parse(row.sourceLabel)
                try {
                    val stageId = row.stagingId ?: error("The source needs to be selected again")
                    val media = StagedMedia(stageId, row.mimeType ?: error("Missing media type"), row.byteCount ?: error("Missing file size"), row.sha256 ?: error("Missing media checksum"))
                    val receipt = repository.save(MemoryDraft(clientSaveId = "share:${media.sha256}", eventDate = batch.createdAt, media = listOf(media)))
                    saved += receipt.memoryId
                    dao.updateImportItem(batch.id, row.ordinal, "saved", null, stageId, media.mimeType, media.byteCount, media.sha256)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = e.message ?: "The shared item needs to be selected again"
                    failures += ImportFailure(uri, message)
                    dao.updateImportItem(batch.id, row.ordinal, "failed", message.take(500), row.stagingId, row.mimeType, row.byteCount, row.sha256)
                }
            }
            val rows = dao.importItems(batch.id)
            if (rows.all { it.state == "saved" || it.state == "failed" }) dao.completeImportBatch(batch.id, System.currentTimeMillis())
        }
        ImportResult(saved, failures)
    }

    private fun clipUris(intent: Intent): List<Uri> = buildList {
        val clip = intent.clipData ?: return@buildList
        for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(::add)
    }

    private val contextPackageName = context.packageName

    internal fun isAllowedExternalUri(uri: Uri): Boolean = isAllowedExternalUri(uri, contextPackageName)

    companion object {
        internal fun isAllowedExternalUri(uri: Uri, packageName: String): Boolean {
            if (uri.scheme != ContentResolver.SCHEME_CONTENT) return false
            val authority = (uri.authority ?: return false).lowercase(Locale.ROOT)
            val ownAuthority = packageName.lowercase(Locale.ROOT)
            return authority != ownAuthority && !authority.startsWith("$ownAuthority.")
        }
    }
}
