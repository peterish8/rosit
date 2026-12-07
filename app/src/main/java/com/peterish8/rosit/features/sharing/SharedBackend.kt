package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Authenticated network operations for opt-in shared content. */
interface SharedTransport {
    suspend fun query(path: String, args: JSONObject): Any
    suspend fun mutation(path: String, args: JSONObject): Any
    suspend fun download(mediaId: String): ByteArray
}

class SharedRequestException(val reason: String) : Exception(reason)

class SharedBackend(
    convexUrl: String,
    workerUrl: String,
    private val token: suspend () -> String,
) : SharedTransport {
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
                check(connection.responseCode in 200..299) { "Shared media unavailable (${connection.responseCode})" }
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

    /** The caller must persist operationId and the selected bytes until success or cancellation. */
    suspend fun upload(bucketId: String, mimeType: String, bytes: ByteArray, operationId: String): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_MEDIA_BYTES) { "Media must be between 1 byte and 20 MiB" }
        val digest = withContext(Dispatchers.Default) {
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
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
        if (response.optString("status") != "success") {
            val message = response.optString("errorMessage")
            val reason = when {
                "Daily shared upload limit reached" in message -> "quota"
                "Upload expired" in message -> "expired"
                "Access denied" in message || "Sign in required" in message -> "access"
                "Invalid media" in message || "Operation ID conflict" in message -> "invalid"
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
            if (status !in 200..299) throw SharedRequestException(if (status == 401 || status == 403 || status == 404) "access" else "service")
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
