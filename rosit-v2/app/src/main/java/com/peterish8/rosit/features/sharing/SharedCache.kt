package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.data.SharedCacheDao
import com.peterish8.rosit.data.SharedCacheEntity
import org.json.JSONArray
import org.json.JSONObject

/** A private, per-account snapshot; it does not imply current membership. */
class SharedCache(private val dao: SharedCacheDao) {
    suspend fun saveBuckets(uid: String, page: SharedPage<SharedBucket>) = save(uid, "buckets", page.items.map {
        JSONObject().put("id", it.id).put("name", it.name).put("role", it.role)
    }, page.nextCursor)

    suspend fun buckets(uid: String): SharedPage<SharedBucket>? = read(uid, "buckets") { item ->
        SharedBucket(item.getString("id"), item.getString("name"), item.getString("role"))
    }

    suspend fun saveContributions(uid: String, bucketId: String, page: SharedPage<SharedContribution>) = save(uid, "bucket:$bucketId", page.items.map {
        JSONObject().put("id", it.id).put("kind", it.kind).put("author", it.author)
            .put("text", it.text ?: JSONObject.NULL).put("mediaId", it.mediaId ?: JSONObject.NULL)
    }, page.nextCursor)

    suspend fun contributions(uid: String, bucketId: String): SharedPage<SharedContribution>? = read(uid, "bucket:$bucketId") { item ->
        SharedContribution(item.getString("id"), item.getString("kind"), item.getString("author"), if (item.isNull("text")) null else item.getString("text"), if (item.isNull("mediaId")) null else item.getString("mediaId"))
    }

    suspend fun removeBucket(uid: String, bucketId: String) = dao.remove(uid, "bucket:$bucketId")
    suspend fun removeBuckets(uid: String) = dao.remove(uid, "buckets")

    private suspend fun save(uid: String, key: String, items: List<JSONObject>, cursor: String?) {
        require(uid.isNotBlank())
        // Keep each snapshot within a bounded SQLite row even after many pages.
        val array = JSONArray().apply { items.take(MAX_SNAPSHOT_ITEMS).forEach { put(it) } }
        val payload = JSONObject().put("items", array).put("cursor", cursor ?: JSONObject.NULL).toString()
        dao.put(SharedCacheEntity(uid, key, payload, System.currentTimeMillis()))
    }

    private suspend fun <T> read(uid: String, key: String, convert: (JSONObject) -> T): SharedPage<T>? {
        require(uid.isNotBlank())
        val entry = dao.get(uid, key) ?: return null
        return try {
            val payload = JSONObject(entry.payload)
            val array = payload.getJSONArray("items")
            val items = (0 until array.length()).map { convert(array.getJSONObject(it)) }
            SharedPage(items, if (payload.isNull("cursor")) null else payload.getString("cursor"))
        } catch (_: org.json.JSONException) { null }
    }

    companion object { const val MAX_SNAPSHOT_ITEMS = 30 }
}
