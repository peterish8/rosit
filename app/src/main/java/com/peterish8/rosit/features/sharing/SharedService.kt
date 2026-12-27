package com.peterish8.rosit.features.sharing

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

data class SharedPage<T>(val items: List<T>, val nextCursor: String?)
data class SharedBucket(val id: String, val name: String, val role: String, val peer: String? = null)
data class SharedContribution(val id: String, val kind: String, val author: String, val text: String?, val mediaId: String?)
data class SharedMember(val subject: String, val name: String, val role: String)

/** What the server says to the shared password. */
sealed interface DoorAnswer {
    data object Open : DoorAnswer
    data object Wrong : DoorAnswer
    /** The owner has not set a password on the server. */
    data object Unset : DoorAnswer
    data class Wait(val seconds: Long) : DoorAnswer
}

/** The code inside whatever was pasted: alone, or with the whole message around it. */
fun invitationIn(pasted: String): String? = Regex("(?<![a-f0-9])[a-f0-9]{64}(?![a-f0-9])").find(pasted.lowercase())?.value

/** What an owner sends. The password is never part of it. */
fun invitationMessage(code: String): String = """Join me in Rosit.
1. Open Rosit, then Settings, and hold the small lock at the bottom for five seconds.
2. Sign in with Google and enter the password.
3. Tap Join with a code and paste this whole message.

$code"""

/** Typed operations for the shared service. Callers own retry IDs and drafts. */
class SharedService(private val backend: SharedTransport) {
    suspend fun buckets(cursor: String? = null): SharedPage<SharedBucket> = page(
        backend.query("buckets:listMine", pageArgs(cursor)) as JSONObject,
    ) { item ->
        val bucket = item.getJSONObject("bucket")
        SharedBucket(bucket.getString("_id"), bucket.getString("name"), item.getString("role"), item.optString("peer").takeIf { it.isNotBlank() })
    }

    suspend fun open(password: String): DoorAnswer {
        val answer = backend.mutation("door:open", JSONObject().put("password", password)) as JSONObject
        return when (answer.getString("state")) {
            "open" -> DoorAnswer.Open
            "wrong" -> DoorAnswer.Wrong
            "wait" -> DoorAnswer.Wait(answer.getLong("seconds"))
            "unset" -> DoorAnswer.Unset
            else -> throw SharedRequestException("service")
        }
    }

    suspend fun createBucket(name: String, operationId: String): String = backend.mutation(
        "buckets:create", JSONObject().put("name", name).put("operationId", operationId),
    ) as String

    suspend fun contributions(bucketId: String, cursor: String? = null): SharedPage<SharedContribution> = page(
        backend.query("contributions:list", pageArgs(cursor).put("bucketId", bucketId)) as JSONObject,
    ) { item ->
        SharedContribution(item.getString("_id"), item.getString("kind"), item.getString("author"), item.optString("text").ifEmpty { null }, item.optString("mediaKey").ifEmpty { null })
    }

    suspend fun members(bucketId: String, cursor: String? = null): SharedPage<SharedMember> = page(
        backend.query("buckets:listMembers", pageArgs(cursor).put("bucketId", bucketId)) as JSONObject,
    ) { item -> SharedMember(item.getString("subject"), item.getString("displayName"), item.getString("role")) }

    suspend fun addNote(bucketId: String, text: String, operationId: String): String = backend.mutation(
        "contributions:addNote", JSONObject().put("bucketId", bucketId).put("text", text).put("operationId", operationId),
    ) as String

    suspend fun createInvite(bucketId: String, token: String) {
        require(token.matches(Regex("[a-f0-9]{64}"))) { "Invalid invitation" }
        val hash = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)).hex()
        backend.mutation("invitations:create", JSONObject().put("bucketId", bucketId).put("tokenHash", hash))
    }

    suspend fun acceptInvite(token: String): String = backend.mutation("invitations:accept", JSONObject().put("token", token)) as String
    suspend fun leave(bucketId: String) { backend.mutation("invitations:leave", JSONObject().put("bucketId", bucketId)) }
    suspend fun removeMember(bucketId: String, subject: String) { backend.mutation("invitations:removeMember", JSONObject().put("bucketId", bucketId).put("subject", subject)) }
    suspend fun download(mediaId: String): ByteArray = backend.download(mediaId)

    companion object {
        fun newInviteToken(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
        private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
        private fun pageArgs(cursor: String?) = JSONObject().put("paginationOpts", JSONObject().put("numItems", 30).put("cursor", cursor ?: JSONObject.NULL))
        private fun <T> page(result: JSONObject, transform: (JSONObject) -> T): SharedPage<T> {
            val rows = result.getJSONArray("page")
            val items = (0 until rows.length()).map { transform(rows.getJSONObject(it)) }
            return SharedPage(items, if (result.getBoolean("isDone")) null else result.getString("continueCursor"))
        }
    }
}
