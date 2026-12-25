package com.peterish8.rosit.features.sharing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

internal fun operation() = UUID.randomUUID().toString()
internal fun backendFor(context: Context, uid: String): SharedBackend {
    val account = SharedAccount(context)
    return SharedBackend(BuildConfig.SHARED_CONVEX_URL, BuildConfig.SHARED_WORKER_URL) { account.idToken(uid) }
}

internal object ChatUpdates {
    val wake = MutableStateFlow(0L)
    fun changed() { wake.update { it + 1 } }
    val errors = MutableStateFlow<Map<Pair<String, String>, String>>(emptyMap())
    val lock = Mutex()
}

// The app owns this collector, so editing outside the thread also updates the other phone.
// No worker opens the library while the screen is locked.
@Composable
internal fun ObserveChatEdits() {
    val app = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(app, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withContext(Dispatchers.IO) {
                val db = RositData.database(app)
                val account = SharedAccount(app)
                val changes = db.invalidationTracker.createFlow("memories", "memory_assets", "assets")
                combine(changes, ChatUpdates.wake) { _, _ -> Unit }.conflate().collect {
                    val uid = account.currentUser?.uid ?: return@collect
                    launch { MomentWidget.refresh(app) }
                    val sync = ChatSync(app, uid)
                    var wait = 2000L
                    while (isActive && sync.flush()) {
                        val signal = ChatUpdates.wake.value
                        withTimeoutOrNull(wait) { ChatUpdates.wake.first { it != signal } }
                        wait = (wait * 2).coerceAtMost(60000L)
                    }
                }
            }
        }
    }
}

internal fun MemoryRecord.contentKey(): String {
    val content = JSONArray().put(title.orEmpty()).put(body.orEmpty()).put(story.orEmpty())
        .put(transcript.orEmpty()).put(eventDate)
    assets.forEach { content.put(it.sha256) }
    return java.security.MessageDigest.getInstance("SHA-256").digest(content.toString().toByteArray())
        .joinToString("") { "%02x".format(it) }
}

/** Why a memory can not go into a chat, or null when it can. Checked before anything leaves the phone. */
internal fun shareBlock(memory: MemoryRecord): String? {
    val assets = memory.assets.distinctBy { it.sha256 }
    val words = memory.body.orEmpty().length + memory.story.orEmpty().length + memory.transcript.orEmpty().length
    return when {
        assets.any { it.byteCount > SharedBackend.MAX_MEDIA_BYTES } -> "file_too_large"
        assets.size > 32 || words > 180_000 || memory.title.orEmpty().length > 1024 ||
            assets.any { !it.mimeType.startsWith("image/") && !it.mimeType.startsWith("audio/") } -> "too_much"
        else -> null
    }
}

internal class ChatSync(private val context: Context, private val uid: String) {
    private val db = RositData.database(context)
    val dao = db.sharedCacheDao()
    private val repository = RositData.repository(context)
    private val backend by lazy { backendFor(context, uid) }

    private suspend fun store(key: String, json: JSONObject) {
        dao.put(SharedCacheEntity(uid, key, json.toString(), System.currentTimeMillis()))
    }

    suspend fun send(bucket: String, text: String) {
        val id = operation()
        store("out:$bucket:$id", JSONObject().put("bucket", bucket).put("operationId", id).put("text", text.trim()))
        ChatUpdates.changed()
    }

    suspend fun share(bucket: String, local: String) = ChatUpdates.lock.withLock {
        val key = "link:$bucket:$local"
        val link = dao.get(uid, key)?.let { JSONObject(it.payload) }
            ?: JSONObject().put("bucket", bucket).put("local", local).put("link", operation())
        // Choosing it again takes back a stop that has not been sent yet.
        link.remove("stop")
        store(key, link.put("post", true))
        ChatUpdates.changed()
    }

    suspend fun unshare(bucket: String, link: String) = ChatUpdates.lock.withLock {
        val entry = dao.prefix(uid, "link:$bucket:").firstOrNull { JSONObject(it.payload).getString("link") == link }
        if (entry == null) {
            backend.mutation("chat:unshare", JSONObject().put("bucketId", bucket).put("link", link))
        } else {
            store(entry.cacheKey, JSONObject(entry.payload).put("stop", true))
            ChatUpdates.changed()
        }
    }

    suspend fun forget(bucket: String) {
        MomentWidget.drop(context, bucket)
        for (prefix in listOf("out:$bucket:", "link:$bucket:", "chat:$bucket")) {
            dao.prefix(uid, prefix).forEach { dao.remove(uid, it.cacheKey) }
        }
    }

    suspend fun flush(): Boolean {
        var retry = false
        val failed = mutableMapOf<Pair<String, String>, String>()
        val blocked = mutableSetOf<String>()
        for (row in dao.prefix(uid, "out:") + dao.prefix(uid, "link:")) {
            currentCoroutineContext().ensureActive()
            val bucket = row.cacheKey.split(':')[1]
            if (bucket in blocked) continue
            try {
                if (row.cacheKey.startsWith("out:")) {
                    val args = JSONObject(row.payload)
                    args.remove("bucket")
                    backend.mutation("chat:send", args.put("bucketId", bucket))
                    dao.remove(uid, row.cacheKey)
                } else ChatUpdates.lock.withLock {
                    val current = dao.get(uid, row.cacheKey) ?: return@withLock
                    sync(current.cacheKey, JSONObject(current.payload))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val reason = (e as? SharedRequestException)?.reason ?: "service"
                if (reason == "access") {
                    forget(bucket)
                    blocked.add(bucket)
                }
                // Unshared from another phone: only this memory stops; the rest of the chat goes on.
                if (reason == "unshared") dao.remove(uid, row.cacheKey)
                // Refused for good (an upload that expired, say): start this one afresh the next time.
                if (row.cacheKey.startsWith("link:") && reason in listOf("expired", "invalid", "conflict")) dao.get(uid, row.cacheKey)?.let {
                    val link = JSONObject(it.payload)
                    for (name in listOf("pending", "next", "files", "op", "preparing", "nextDetail", "fingerprint")) link.remove(name)
                    store(row.cacheKey, link)
                }
                if (reason in listOf("network", "storage")) retry = true
                if (row.cacheKey.startsWith("out:")) blocked.add(bucket)
                failed[uid to bucket] = sharedErrorMessage(reason)
            }
        }
        ChatUpdates.errors.value = failed
        return retry
    }

    private suspend fun sync(key: String, link: JSONObject) {
        val bucket = link.getString("bucket")
        val memory = repository.memory(link.getString("local"))
        val args = JSONObject().put("bucketId", bucket).put("link", link.getString("link"))
        if (link.optBoolean("stop") || memory == null || memory.trashedAt != null) {
            backend.mutation("chat:unshare", args)
            dao.remove(uid, key)
            return
        }
        val fingerprint = memory.contentKey()
        if (link.optString("saved") == fingerprint && !link.optBoolean("post") && !link.has("pending")) return

        // Replay a lost acknowledgement with the exact same operation and file IDs.
        if (link.has("pending")) {
            commit(key, link)
            if (link.optString("saved") == fingerprint) return
        }
        val op = link.optString("op").ifBlank { operation() }
        val detailKey = memory.copy(title = null, eventDate = 0).contentKey()
        args.put("operationId", op).put("expected", link.optInt("revision")).put("post", link.optBoolean("post"))
            .put("title", memory.title.orEmpty()).put("day", memory.eventDate)
        link.put("op", op).put("nextDetail", detailKey)
        if (link.optString("detail") == detailKey) {
            link.put("pending", args).put("fingerprint", fingerprint)
            store(key, link)
            commit(key, link)
            return
        }
        if (link.optString("preparing") != fingerprint) store(key, link.put("preparing", fingerprint))
        shareBlock(memory)?.let { throw SharedRequestException(it) }
        val assets = memory.assets.distinctBy { it.sha256 }
        val photos = assets.filter { it.mimeType.startsWith("image/") }
        val ordered = photos + assets.filter { it.mimeType.startsWith("audio/") }
        val previous = link.optJSONObject("files") ?: JSONObject()
        val next = JSONObject()
        val media = PrivateMediaStore(context)
        suspend fun upload(asset: AssetRecord, small: Boolean): String {
            val tag = (if (small) "thumb" else "file") + asset.sha256
            val cached = previous.optString(tag)
            val id = cached.ifBlank {
                val file = media.file(checkNotNull(db.memoryDao().asset(asset.id)).relativePath)
                val bytes = if (small) thumbnail(file.path) else file.readBytes()
                backend.uploadChat(bucket, if (small) "image/jpeg" else asset.mimeType, bytes, op + tag)
            }
            next.put(tag, id)
            return id
        }
        val ids = JSONArray()
        for (asset in ordered) ids.put(upload(asset, false))
        photos.firstOrNull()?.let { args.put("cover", upload(it, true)) }
        args.put("files", ids)
            .put("photos", photos.size).put("body", memory.body.orEmpty()).put("story", memory.story.orEmpty())
            .put("transcript", memory.transcript.orEmpty())
        link.put("pending", args).put("next", next).put("fingerprint", fingerprint)
        store(key, link)
        commit(key, link)
    }

    private suspend fun commit(key: String, link: JSONObject) {
        val args = link.getJSONObject("pending")
        val posting = args.optBoolean("post")
        val revision = backend.mutation(if (args.has("files")) "chat:publish" else "chat:label", args) as Number
        link.put("revision", revision).put("saved", link.remove("fingerprint")).put("detail", link.remove("nextDetail"))
        if (link.has("next")) link.put("files", link.remove("next"))
        link.remove("preparing")
        link.remove("pending")
        link.remove("op")
        // A tap on Share made while an older edit was on its way still has to post.
        if (posting) link.remove("post")
        store(key, link)
    }

    private fun thumbnail(path: String): ByteArray {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 440) options.inSampleSize *= 2
        val image = checkNotNull(BitmapFactory.decodeFile(path, options))
        return ByteArrayOutputStream().use {
            try { check(image.compress(Bitmap.CompressFormat.JPEG, 78, it)); it.toByteArray() }
            finally { image.recycle() }
        }
    }
}
