package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Authenticated network operations for opt-in shared content. */
interface SharedTransport {
    suspend fun query(path: String, args: JSONObject): Any
    suspend fun mutation(path: String, args: JSONObject): Any
    suspend fun download(mediaId: String): ByteArray
}

/** The two calls the chat's outgoing side needs, so a test can record exactly what would leave. */
interface ChatWire {
    suspend fun mutation(path: String, args: JSONObject): Any
    suspend fun uploadChat(bucketId: String, mime: String, bytes: ByteArray, operationId: String): String
}

class SharedRequestException(val reason: String, val requestId: String? = null) : Exception(reason)

internal fun sharedHttpErrorReason(code: String?, status: Int): String = when (code) {
    "authentication_required" -> "authentication"
    "media_not_found", "route_not_found" -> "not_found"
    "invalid_upload", "method_not_allowed" -> "invalid"
    "upload_conflict" -> "conflict"
    "storage_unavailable", "completion_pending", "gateway_unavailable" -> "storage"
    "authorization_unavailable", "invalid_media_record" -> "service"
    else -> when (status) {
        401 -> "authentication"
        403 -> "access"
        404 -> "not_found"
        408, 429 -> "network"
        413 -> "file_too_large"
        in 400..499 -> "invalid"
        in 500..599 -> "storage"
        else -> "service"
    }
}

private fun httpFailure(connection: HttpURLConnection, status: Int) = SharedRequestException(
    sharedHttpErrorReason(connection.getHeaderField("X-Rosit-Error"), status),
    connection.getHeaderField("X-Rosit-Request-Id"),
)

internal val pickerFailures = setOf("google_cancelled", "google_no_credential", "google_sign_in")

/** Safe, actionable copy for known service failures; raw server details stay out of the UI. */
internal fun sharedErrorMessage(reason: String): String = when (reason) {
    "not_configured" -> "Shared buckets aren’t enabled in this build. Install the latest app update and try again."
    "google_sign_in" -> "Google sign-in couldn’t open. Check Google Play services and your internet connection, then try again."
    "google_cancelled" -> "Google didn’t finish signing in. Try the account picker."
    "google_picker" -> "Google didn’t approve sign-in. If you didn’t cancel, check Google Play services and the app’s Google sign-in setup."
    "google_provider" -> "Google sign-in isn’t available on this device. Update Google Play services and try again."
    "google_no_credential" -> "No Google account was available. Check the accounts on this device and try again."
    "google_session" -> "Rosit couldn’t save the Google session securely. Try signing in again."
    "authentication" -> "Your sign-in expired. Sign in again, then retry."
    "account_changed" -> "This upload belongs to a different Google account. Sign in with the account that selected it."
    "password" -> "The password is needed again. Go back and open this once more."
    "access" -> "You no longer have access to this bucket. Ask a member for a new invitation."
    "invitation" -> "That invitation is invalid, expired, or already used. Ask for a new code."
    "full" -> "This bucket already has all the people it can hold."
    "quota" -> "The daily shared upload limit has been reached. Try again after midnight UTC."
    "expired" -> "This upload reservation expired. Start it again from the saved file on this device."
    "invalid" -> "This item could not be accepted. Check the selected file or note and try again."
    "conflict" -> "This action conflicts with a newer change. Refresh the bucket and try again."
    "file_unavailable" -> "The saved file is missing. Choose it again to restart the upload."
    "file_too_large" -> "One photo or recording is over 20 MB, so this memory can’t be shared yet. Your diary stays as it is."
    "too_much" -> "This memory has more than a chat can carry. Your diary stays as it is."
    "only_video" -> "Videos stay on this phone. Add a photo or a few words to share this memory."
    "nothing_to_share" -> "Add a photo or a few words to share this memory."
    "unverified" -> "Rosit couldn’t check one file in this memory, so nothing was sent. Your diary stays as it is."
    "unsupported" -> "This memory holds a kind of file that chat can’t carry. Your diary stays as it is."
    "video" -> "Videos stay on this phone. Choose a photo or a voice recording."
    "unshared" -> "That memory is no longer shared. Share it again if you want it back."
    "network" -> "Couldn’t reach shared buckets. Check your internet connection and retry."
    "storage" -> "Shared storage is temporarily unavailable. Your local copy is safe; retry shortly."
    "not_found" -> "That shared item is no longer available. Refresh the bucket."
    else -> "Shared buckets couldn’t complete that request. Your saved local copy is safe; retry shortly."
}

class SharedBackend(
    convexUrl: String,
    workerUrl: String,
    private val token: suspend () -> String,
) : SharedTransport, ChatWire {
    private val convex = checkedUrl(convexUrl)
    private val worker = checkedUrl(workerUrl)

    override suspend fun query(path: String, args: JSONObject): Any = call("query", path, args)
    override suspend fun mutation(path: String, args: JSONObject): Any = call("mutation", path, args)

    /** Fetches media through the membership-checking gateway; never follows redirects. */
    override suspend fun download(mediaId: String): ByteArray {
        require(mediaId.matches(Regex("[A-Za-z0-9]{16,128}"))) { "Invalid media ID" }
        val bearer = token()
        return withContext(Dispatchers.IO) {
            val connection = URL("$worker/media/$mediaId").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("Authorization", "Bearer $bearer")
                val status = connection.responseCode
                if (status !in 200..299) throw httpFailure(connection, status)
                connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(output.size() + count <= MAX_MEDIA_BYTES) { "Shared media is too large" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    override suspend fun uploadChat(bucketId: String, mime: String, bytes: ByteArray, operationId: String): String =
        uploadFile(bucketId, mime, bytes, operationId, true)

    /** The caller must persist operationId and the selected bytes until success or cancellation. */
    suspend fun upload(bucketId: String, mimeType: String, bytes: ByteArray, operationId: String): String =
        uploadFile(bucketId, mimeType, bytes, operationId, false)

    private suspend fun uploadFile(bucketId: String, mimeType: String, bytes: ByteArray, operationId: String, chat: Boolean): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_MEDIA_BYTES) { "Media must be between 1 byte and 20 MiB" }
        val digest = withContext(Dispatchers.Default) {
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
        val mediaId = mutation("media:prepare", JSONObject().apply { if (chat) put("chat", true) }.put("bucketId", bucketId).put("mimeType", mimeType)
            .put("size", bytes.size).put("sha256", digest).put("operationId", operationId)) as String
        require(mediaId.matches(Regex("[A-Za-z0-9]{16,128}"))) { "Invalid media ID" }
        request("$worker/media/$mediaId", "PUT", token(), mimeType, bytes)
        if (chat) return mediaId
        return mutation("contributions:addMedia", JSONObject().put("mediaId", mediaId).put("operationId", operationId)) as String
    }

    private suspend fun call(kind: String, path: String, args: JSONObject): Any {
        require(path.matches(Regex("[A-Za-z0-9_]+:[A-Za-z0-9_]+"))) { "Invalid operation" }
        val payload = JSONObject().put("path", path).put("args", args).put("format", "json").toString().toByteArray(Charsets.UTF_8)
        val response = JSONObject(request("$convex/api/$kind", "POST", token(), "application/json", payload).toString(Charsets.UTF_8))
        if (response.optString("status") != "success") {
            val message = response.optString("errorData").ifBlank { response.optString("errorMessage") }
            val reason = when {
                "Daily shared upload limit reached" in message -> "quota"
                "Bucket is full" in message -> "full"
                "Upload expired" in message -> "expired"
                "Invitation unavailable" in message || "Invalid invitation" in message || "Invite already exists" in message -> "invitation"
                "Operation ID conflict" in message -> "conflict"
                "Sign in required" in message -> "authentication"
                "Password required" in message -> "password"
                "Memory no longer shared" in message -> "unshared"
                "Access denied" in message -> "access"
                "Invalid" in message || "Upload incomplete" in message || "Cannot remove owner" in message || "Owner cannot leave" in message -> "invalid"
                else -> "service"
            }
            throw SharedRequestException(reason)
        }
        return response.get("value")
    }

    private suspend fun request(url: String, method: String, bearer: String, type: String, body: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            connection.setRequestProperty("Content-Type", type)
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            // Convex uses 560 for a function error. Decode its safe reason separately from gateway failures.
            if (status == 560 && url.startsWith("$convex/api/")) {
                return@withContext connection.errorStream?.use { it.readBytes() } ?: throw SharedRequestException("service")
            }
            if (status !in 200..299) throw httpFailure(connection, status)
            connection.inputStream.use { it.readBytes() }
        } catch (e: SharedRequestException) {
            throw e
        } catch (_: IOException) {
            throw SharedRequestException("network")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val MAX_MEDIA_BYTES = 20 * 1024 * 1024
        private fun checkedUrl(value: String): String {
            val url = URL(value)
            require(url.protocol == "https" && url.userInfo == null && url.query == null && url.ref == null && (url.path.isEmpty() || url.path == "/")) { "Expected HTTPS service origin" }
            return value.trimEnd('/')
        }
    }
}
