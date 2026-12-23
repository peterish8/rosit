package com.peterish8.rosit.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.util.Locale

/** Reads what another app shared, and finishes imports an older version had started. */
class ShareImportCoordinator(context: Context, private val db: RositDatabase, private val repository: MemoryRepository) {
    private val dao = db.memoryDao()

    /** Collect every standard Android share location so mixed attachments stay in one capture. */
    fun sharedUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> (listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri, intent.data) + clipUris(intent)).distinct()
        Intent.ACTION_SEND_MULTIPLE -> ((intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: arrayListOf()) + listOfNotNull(intent.data) + clipUris(intent)).distinct()
        else -> emptyList()
    }

    suspend fun incompleteImports(): List<Pair<ImportBatchEntity, List<ImportItemEntity>>> = withContext(Dispatchers.IO) {
        dao.incompleteImportBatches().map { it to dao.importItems(it.id) }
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
