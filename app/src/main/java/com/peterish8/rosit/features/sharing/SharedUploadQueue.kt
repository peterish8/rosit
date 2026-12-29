package com.peterish8.rosit.features.sharing

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.Inside
import com.peterish8.rosit.data.MediaBytes
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val OPERATION_ID = "[a-f0-9]{32}"
private const val PLAIN_TEXT = "text/plain"

/** Copies an explicitly selected file into private storage before scheduling upload. */
class SharedUploadQueue(private val context: Context) {
    suspend fun enqueue(bucketId: String, mimeType: String, uri: Uri): UUID = withContext(Dispatchers.IO) {
        require(mimeType in ALLOWED_TYPES) { "Unsupported file type" }
        val uid = checkNotNull(SharedAccount(context).currentUser?.uid) { "Sign in required" }
        val operationId = UUID.randomUUID().toString().replace("-", "")
        val directory = File(context.filesDir, DIRECTORY)
        check(directory.isDirectory || directory.mkdirs()) { "Cannot prepare upload" }
        val destination = File(directory, operationId)
        var submitted = false
        try {
            val source = checkNotNull(context.contentResolver.openInputStream(uri)) { "Cannot open file" }
            source.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= SharedBackend.MAX_MEDIA_BYTES) { "File exceeds 20 MiB" }
                        output.write(buffer, 0, count)
                    }
                    require(size > 0) { "File is empty" }
                    output.fd.sync()
                }
            }
            // Looked at, not trusted: an "audio" file from a camera app can be a video.
            val bytes = safeToShare(destination, mimeType) ?: throw SharedRequestException(whyNot(destination))
            if (bytes.size.toLong() != destination.length()) destination.outputStream().use { it.write(bytes); it.fd.sync() }
            val metadata = File(directory, "$operationId.json")
            metadata.outputStream().use { output ->
                output.write(JSONObject().put("bucketId", bucketId).put("mimeType", mimeType).put("uid", uid).put("kind", "media").toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            val work = request(bucketId, mimeType, uid, operationId, "media")
            // Once submitted, keep the copy even if this caller is interrupted
            // while waiting for WorkManager's acknowledgement.
            submitted = true
            schedule(work, operationId)
            work.id
        } catch (e: Exception) {
            if (!submitted) { destination.discard(); File(directory, "$operationId.json").discard() }
            throw e
        }
    }

    /** Save a note locally before scheduling it, including when offline. */
    suspend fun enqueueNote(bucketId: String, text: String, operationId: String): UUID = withContext(Dispatchers.IO) {
        require(operationId.matches(Regex(OPERATION_ID)))
        val clean = text.trim()
        require(clean.isNotEmpty() && clean.length <= 10000) { "Invalid note" }
        val uid = checkNotNull(SharedAccount(context).currentUser?.uid) { "Sign in required" }
        val directory = File(context.filesDir, DIRECTORY)
        check(directory.isDirectory || directory.mkdirs()) { "Cannot prepare note" }
        val data = File(directory, operationId)
        val metadata = File(directory, "$operationId.json")
        val bytes = clean.toByteArray(Charsets.UTF_8)
        if (data.exists()) check(data.readBytes().contentEquals(bytes)) { "Operation ID conflict" }
        else {
            val temp = File(directory, "$operationId.tmp")
            temp.outputStream().use { output -> output.write(bytes); output.fd.sync() }
            check(temp.renameTo(data)) { "Cannot prepare note" }
        }
        if (metadata.exists()) {
            val old = JSONObject(metadata.readText())
            check(old.optString("uid") == uid && old.optString("bucketId") == bucketId && old.optString("kind") == "note") { "Operation ID conflict" }
        } else metadata.outputStream().use { output ->
            output.write(JSONObject().put("bucketId", bucketId).put("mimeType", PLAIN_TEXT).put("uid", uid).put("kind", "note").toString().toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        val work = request(bucketId, PLAIN_TEXT, uid, operationId, "note")
        schedule(work, operationId)
        work.id
    }

    /** Retry a failed operation with the same ID and private file. */
    suspend fun retry(operationId: String): UUID = withContext(Dispatchers.IO) {
        require(operationId.matches(Regex(OPERATION_ID)))
        val directory = File(context.filesDir, DIRECTORY)
        val metadata = JSONObject(File(directory, "$operationId.json").readText())
        val uid = metadata.getString("uid")
        if (SharedAccount(context).currentUser?.uid != uid) throw SharedRequestException("account_changed")
        check(File(directory, operationId).isFile) { "File unavailable" }
        val work = request(metadata.getString("bucketId"), metadata.getString("mimeType"), uid, operationId, metadata.optString("kind", "media"))
        schedule(work, operationId)
        work.id
    }

    /** A retired server reservation needs a new operation, but keeps the user's file. */
    suspend fun restartExpired(operationId: String): UUID = withContext(Dispatchers.IO) {
        require(operationId.matches(Regex(OPERATION_ID)))
        val manager = WorkManager.getInstance(context)
        val prior = manager.getWorkInfosForUniqueWork("shared-upload:$operationId").get()
        check(prior.isNotEmpty() && prior.all { it.state.isFinished } && prior.none { it.state == androidx.work.WorkInfo.State.SUCCEEDED }) { "Upload is still active" }
        val directory = File(context.filesDir, DIRECTORY)
        val oldFile = File(directory, operationId)
        val oldMetadata = File(directory, "$operationId.json")
        val metadata = JSONObject(oldMetadata.readText())
        val uid = metadata.getString("uid")
        if (SharedAccount(context).currentUser?.uid != uid) throw SharedRequestException("account_changed")
        check(oldFile.isFile && oldFile.length() in 1..SharedBackend.MAX_MEDIA_BYTES.toLong()) { "File unavailable" }
        val next = UUID.randomUUID().toString().replace("-", "")
        val nextFile = File(directory, next)
        val nextMetadata = File(directory, "$next.json")
        var submitted = false
        try {
            oldFile.inputStream().use { input -> nextFile.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
            nextMetadata.outputStream().use { output -> output.write(metadata.toString().toByteArray(Charsets.UTF_8)); output.fd.sync() }
            val work = request(metadata.getString("bucketId"), metadata.getString("mimeType"), uid, next, metadata.optString("kind", "media"))
            submitted = true
            schedule(work, next)
            // If interruption occurs here, both copies remain recoverable.
            oldFile.discard(); oldMetadata.discard()
            work.id
        } catch (e: Exception) {
            if (!submitted) { nextFile.discard(); nextMetadata.discard() }
            throw e
        }
    }

    /** Reconcile a crash between writing a durable copy and recording the work. */
    suspend fun recoverPending() = withContext(Dispatchers.IO) {
        val uid = SharedAccount(context).currentUser?.uid ?: return@withContext
        val directory = File(context.filesDir, DIRECTORY)
        val manager = WorkManager.getInstance(context)
        directory.listFiles()?.forEach { metadataFile ->
            val match = Regex("^([a-f0-9]{32})\\.json$").matchEntire(metadataFile.name) ?: return@forEach
            val operation = match.groupValues[1]
            val metadata = try { JSONObject(metadataFile.readText()) } catch (_: Exception) { return@forEach }
            if (metadata.optString("uid") != uid || !File(directory, operation).isFile) return@forEach
            val mime = metadata.optString("mimeType")
            val kind = metadata.optString("kind", "media")
            val bucket = metadata.optString("bucketId")
            if (!validKind(kind, mime) || bucket.isBlank()) return@forEach
            // Keep finished failures visible for an explicit retry. A success
            // may still have its cleanup continuation pending.
            val prior = manager.getWorkInfosForUniqueWork("shared-upload:$operation").get()
            if (prior.isNotEmpty()) return@forEach
            schedule(request(bucket, mime, uid, operation, kind), operation)
        }
    }

    suspend fun pendingOperations(): Set<String> = withContext(Dispatchers.IO) {
        val uid = SharedAccount(context).currentUser?.uid ?: return@withContext emptySet()
        val directory = File(context.filesDir, DIRECTORY)
        directory.listFiles().orEmpty().mapNotNull { file ->
            val operation = Regex("^([a-f0-9]{32})\\.json$").matchEntire(file.name)?.groupValues?.get(1) ?: return@mapNotNull null
            val owner = try { JSONObject(file.readText()).optString("uid") } catch (_: Exception) { return@mapNotNull null }
            operation.takeIf { owner == uid }
        }.toSet()
    }

    /** Remove only a finished failed local copy; this does not delete remote objects. */
    suspend fun discardFailed(operationId: String) = withContext(Dispatchers.IO) {
        require(operationId.matches(Regex(OPERATION_ID)))
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("shared-upload:$operationId").get()
        check(infos.isNotEmpty() && infos.all { it.state.isFinished } && infos.none { it.state == androidx.work.WorkInfo.State.SUCCEEDED }) { "Upload is still active" }
        val directory = File(context.filesDir, DIRECTORY)
        val data = File(directory, operationId)
        val metadata = File(directory, "$operationId.json")
        val owner = JSONObject(metadata.readText()).getString("uid")
        if (SharedAccount(context).currentUser?.uid != owner) throw SharedRequestException("account_changed")
        check(!data.exists() || data.delete()) { "Unable to remove local file" }
        check(!metadata.exists() || metadata.delete()) { "Unable to remove local metadata" }
    }

    private fun schedule(work: androidx.work.OneTimeWorkRequest, operationId: String) {
        val cleanup = OneTimeWorkRequestBuilder<SharedUploadCleanupWorker>()
            .setInputData(workDataOf("operationId" to operationId))
            .build()
        WorkManager.getInstance(context).beginUniqueWork("shared-upload:$operationId", ExistingWorkPolicy.KEEP, work)
            .then(cleanup).enqueue().result.get()
    }

    private fun request(bucketId: String, mimeType: String, uid: String, operationId: String, kind: String): androidx.work.OneTimeWorkRequest {
        require(validKind(kind, mimeType))
        val builder = if (kind == "note") OneTimeWorkRequestBuilder<SharedNoteWorker>() else OneTimeWorkRequestBuilder<SharedUploadWorker>()
        return builder
        .setInputData(workDataOf("bucketId" to bucketId, "mimeType" to mimeType, "uid" to uid, "operationId" to operationId))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        .addTag(TAG).addTag("bucket:$bucketId").addTag("operation:$operationId").addTag("kind:$kind")
        .build()
    }

    companion object {
        const val TAG = "shared-upload"
        internal const val DIRECTORY = "shared-pending"
        val ALLOWED_TYPES = setOf("image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/mpeg", "audio/ogg", "audio/webm")
        private fun validKind(kind: String, mime: String) = (kind == "note" && mime == PLAIN_TEXT) || (kind == "media" && mime in ALLOWED_TYPES)
    }
}

class SharedNoteWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val bucket = inputData.getString("bucketId") ?: return Result.failure()
        val uid = inputData.getString("uid") ?: return Result.failure()
        val operation = inputData.getString("operationId") ?: return Result.failure()
        if (!operation.matches(Regex(OPERATION_ID))) return Result.failure()
        val account = SharedAccount(applicationContext)
        if (account.currentUser?.uid != uid) return Result.failure(workDataOf("reason" to "account_changed"))
        if (BuildConfig.SHARED_CONVEX_URL.isBlank() || BuildConfig.SHARED_WORKER_URL.isBlank()) return Result.failure(workDataOf("reason" to "not_configured"))
        val file = File(File(applicationContext.filesDir, SharedUploadQueue.DIRECTORY), operation)
        if (!file.isFile || file.length() !in 1L..40000L) return Result.failure(workDataOf("reason" to "file_unavailable"))
        return try {
            val note = withContext(Dispatchers.IO) { file.readText(Charsets.UTF_8) }
            if (note.isBlank() || note.length > 10000) return Result.failure(workDataOf("reason" to "invalid"))
            val service = SharedService(SharedBackend(BuildConfig.SHARED_CONVEX_URL, BuildConfig.SHARED_WORKER_URL) {
                account.idToken(uid)
            })
            val id = service.addNote(bucket, note, operation)
            Result.success(workDataOf("contributionId" to id))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: SharedRequestException) {
            if (e.reason in terminalUploadErrors) Result.failure(workDataOf("reason" to e.reason))
            else if (runAttemptCount >= MAX_UPLOAD_RETRIES) Result.failure(workDataOf("reason" to "service")) else Result.retry()
        } catch (_: Exception) {
            if (runAttemptCount >= MAX_UPLOAD_RETRIES) Result.failure(workDataOf("reason" to "service")) else Result.retry()
        }
    }
}

class SharedUploadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val bucket = inputData.getString("bucketId") ?: return Result.failure()
        val mime = inputData.getString("mimeType") ?: return Result.failure()
        val uid = inputData.getString("uid") ?: return Result.failure()
        val operation = inputData.getString("operationId") ?: return Result.failure()
        if (!operation.matches(Regex(OPERATION_ID)) || mime !in SharedUploadQueue.ALLOWED_TYPES) return Result.failure()
        val account = SharedAccount(applicationContext)
        // Do not upload a previous account's selected content under a different account.
        if (account.currentUser?.uid != uid) return Result.failure(workDataOf("reason" to "account_changed"))
        if (BuildConfig.SHARED_CONVEX_URL.isBlank() || BuildConfig.SHARED_WORKER_URL.isBlank()) return Result.failure(workDataOf("reason" to "not_configured"))
        val file = File(File(applicationContext.filesDir, SharedUploadQueue.DIRECTORY), operation)
        if (!file.isFile || file.length() !in 1..SharedBackend.MAX_MEDIA_BYTES.toLong()) return Result.failure(workDataOf("reason" to "file_unavailable"))
        return try {
            val bytes = withContext(Dispatchers.IO) { safeToShare(file, mime) } ?: return Result.failure(workDataOf("reason" to whyNot(file)))
            val client = SharedBackend(BuildConfig.SHARED_CONVEX_URL, BuildConfig.SHARED_WORKER_URL) {
                account.idToken(uid)
            }
            val contributionId = client.upload(bucket, mime, bytes, operation)
            Result.success(workDataOf("contributionId" to contributionId))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SharedRequestException) {
            if (e.reason in terminalUploadErrors) Result.failure(workDataOf("reason" to e.reason))
            else if (runAttemptCount >= MAX_UPLOAD_RETRIES) Result.failure(workDataOf("reason" to "service")) else Result.retry()
        } catch (_: Exception) {
            // Keep the private copy and operation ID for a duplicate-safe retry.
            if (runAttemptCount >= MAX_UPLOAD_RETRIES) Result.failure(workDataOf("reason" to "service")) else Result.retry()
        }
    }
}

/** The bytes of a picked file that may be uploaded, or null when it holds video or is not what it says. */
internal fun safeToShare(file: File, mimeType: String): ByteArray? {
    val photo = mimeType.startsWith("image/")
    if (MediaBytes.inside(file) != (if (photo) Inside.Photo else Inside.Sound)) return null
    return file.readBytes().let { if (photo) MediaBytes.stillOnly(it) else it }
}

/** Why [safeToShare] said no. */
private fun whyNot(file: File) = if (MediaBytes.inside(file) == Inside.Moving) "video" else "unverified"

private val terminalUploadErrors = setOf("access", "authentication", "quota", "invalid", "conflict", "expired", "account_changed", "not_configured", "file_unavailable", "file_too_large", "invitation", "not_found")
private const val MAX_UPLOAD_RETRIES = 5

/** Runs only after WorkManager has durably recorded a successful upload. */
class SharedUploadCleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val operation = inputData.getString("operationId") ?: return@withContext Result.failure()
        if (!operation.matches(Regex(OPERATION_ID))) return@withContext Result.failure()
        val directory = File(applicationContext.filesDir, SharedUploadQueue.DIRECTORY)
        val data = File(directory, operation)
        val metadata = File(directory, "$operation.json")
        if ((!data.exists() || data.delete()) && (!metadata.exists() || metadata.delete())) Result.success() else Result.retry()
    }
}
