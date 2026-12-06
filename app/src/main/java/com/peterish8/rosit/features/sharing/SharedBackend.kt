package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Authenticated network operations for opt-in shared content. */
class SharedBackend(
    convexUrl: String,
    workerUrl: String,
    private val token: suspend () -> String,
) {
    private val convex = checkedUrl(convexUrl)
    private val worker = checkedUrl(workerUrl)

    suspend fun query(path: String, args: JSONObject): Any = call("query", path, args)
    suspend fun mutation(path: String, args: JSONObject): Any = call("mutation", path, args)

    /** The caller must persist operationId and the selected bytes until success or cancellation. */
    suspend fun upload(bucketId: String, mimeType: String, bytes: ByteArray, operationId: String): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_MEDIA_BYTES) { "Media must be between 1 byte and 20 MiB" }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val mediaId = mutation("media:prepare", JSONObject().put("bucketId", bucketId).put("mimeType", mimeType)
            .put("size", bytes.size).put("sha256", digest).put("operationId", operationId)) as String
        require(mediaId.matches(Regex("[A-Za-z0-9]{16,128}"))) { "Invalid media ID" }
        request("$worker/media/$mediaId", "PUT", token(), mimeType, bytes)
        return mutation("contributions:addMedia", JSONObject().put("mediaId", mediaId).put("operationId", operationId)) as String
    }

    private suspend fun call(kind: String, path: String, args: JSONObject): Any {
        require(path.matches(Regex("[A-Za-z0-9_]+:[A-Za-z0-9_]+"))) { "Invalid operation" }
        val payload = JSONObject().put("path", path).put("args", args).put("format", "json").toString().toByteArray(Charsets.UTF_8)
        val response = JSONObject(request("$convex/api/$kind", "POST", token(), "application/json", payload).toString(Charsets.UTF_8))
        check(response.optString("status") == "success") { "Shared service request failed" }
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
            check(connection.responseCode in 200..299) { "Shared service request failed (${connection.responseCode})" }
            connection.inputStream.use { it.readBytes() }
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
