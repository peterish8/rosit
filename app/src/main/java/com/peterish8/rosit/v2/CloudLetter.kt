package com.peterish8.rosit.v2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.features.sharing.SharedAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min

/** Why something online did not happen: signin, wait, long, offline, busy, or off when it was never switched on. */
internal class CloudProblem(val reason: String) : Exception(reason)

/** Permission only lasts for this explicit request. Recovery jobs stay local. */
internal class CloudLetter(private val context:Context, private val requestId:String):LetterWriter {
    override suspend fun write(said:String,voice:Int):Letter? = withContext(Dispatchers.IO) {
        if(BuildConfig.DEBUG || said.isBlank() || said.length>3000) return@withContext null
        val payload=JSONObject().put("requestId",requestId).put("words",said).put("voice",voice).apply { if(V2Store.now(context).helpers) put("allowGroq",true).put("allowRouter",true) }.toString().toByteArray()
        post(context,"letter","application/json",payload,42000)?.optString("text")?.let { parseLetter(it,said) }
    }
}

internal sealed interface Heard { data class Words(val text:String):Heard; data object Silence:Heard; data object Failed:Heard }

/** Up to two minutes, only when the owner asks for this one recording. */
internal suspend fun transcribeRecording(context: Context, file: java.io.File): Heard = withContext(Dispatchers.IO) {
    // Only ever sound: a clip that was once mistaken for a recording is not sent anywhere.
    if (com.peterish8.rosit.data.MediaBytes.inside(file) != com.peterish8.rosit.data.Inside.Sound) return@withContext Heard.Failed
    if(BuildConfig.DEBUG || file.length() !in 46L..LONGEST_ONLINE) return@withContext Heard.Failed
    val reply=try { post(context,"transcribe","audio/wav",file.readBytes(),55000) } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(_:Exception) { null } ?: return@withContext Heard.Failed
    val words=reply.optString("text").trim()
    when { words.isNotEmpty() && words.length<=6000 -> Heard.Words(words); reply.optBoolean("silent") -> Heard.Silence; else -> Heard.Failed }
}
internal const val LONGEST_ONLINE=3840044L

internal data class CloudVisionSuggestion(val labels: List<String>, val bucketId: String?, val newBucketName: String?)

/** Sends one downscaled JPEG and a small amount of local bucket context after an explicit tap. */
internal suspend fun cloudVisionSuggestion(context: Context, file: File, buckets: List<BucketEntity>,
    recent: List<MemoryRecord>): CloudVisionSuggestion? = withContext(Dispatchers.IO) {
    if (BuildConfig.DEBUG || !file.isFile) return@withContext null
    val photo = visionJpeg(file) ?: return@withContext null
    val account = SharedAccount(context)
    val uid = account.currentUser?.uid ?: return@withContext null
    val payload = JSONObject().apply {
        put("image", android.util.Base64.encodeToString(photo, android.util.Base64.NO_WRAP))
        put("buckets", org.json.JSONArray().apply {
            buckets.take(100).forEach { bucket -> put(JSONObject().put("id", bucket.id).put("name", bucket.name.take(40))) }
        })
        put("recent", org.json.JSONArray().apply {
            recent.asSequence().filter { it.trashedAt == null && !it.title.isNullOrBlank() }
                .sortedByDescending { it.eventDate }
                .flatMap { memory -> memory.buckets.asSequence().map { bucketId -> bucketId to memory.title.orEmpty() } }
                .take(100).forEach { (bucketId, title) -> put(JSONObject().put("bucketId", bucketId).put("title", title.take(120))) }
        })
    }.toString().toByteArray(Charsets.UTF_8)
    if (payload.size > 2_800_000) return@withContext null
    val reply = try { post(context, "vision", "application/json", payload, 28_000) }
        catch (failure: kotlinx.coroutines.CancellationException) { throw failure }
        catch (_: Exception) { null } ?: return@withContext null
    if (account.currentUser?.uid != uid) return@withContext null
    val labels = reply.optJSONArray("labels") ?: return@withContext null
    val clean = (0 until labels.length()).mapNotNull { labels.optString(it).trim().takeIf { label -> label.isNotEmpty() && label.length <= 60 } }.take(6)
    if (clean.isEmpty()) return@withContext null
    val returnedId = reply.optString("bucketId").takeIf { id -> buckets.any { it.id == id } }
    val newName = reply.optString("newBucketName").trim().takeIf { name -> returnedId == null && name.isNotEmpty() && name.length <= 40 }
    CloudVisionSuggestion(clean, returnedId, newName)
}

internal fun visionJpeg(file: File): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
    var bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
    }
    if (orientation != ExifInterface.ORIENTATION_NORMAL && orientation != ExifInterface.ORIENTATION_UNDEFINED) {
        val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (oriented !== bitmap) bitmap.recycle()
        bitmap = oriented
    }
    val scale = min(1f, 768f / maxOf(bitmap.width, bitmap.height))
    if (scale < 1f) {
        val resized = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        if (resized !== bitmap) bitmap.recycle()
        bitmap = resized
    }
    ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        bitmap.recycle()
        out.toByteArray().takeIf { bytes -> bytes.size in 4..2_000_000 &&
            bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() &&
            bytes[bytes.size - 2] == 0xff.toByte() && bytes.last() == 0xd9.toByte() }
    }
}.getOrNull()

private suspend fun post(context:Context,path:String,type:String,payload:ByteArray,timeout:Int): JSONObject? {
        val account=SharedAccount(context)
        val uid=account.currentUser?.uid ?: return null
        val token=try { account.idToken(uid) } catch(_:com.peterish8.rosit.features.sharing.SharedRequestException) { throw CloudProblem("signin") }
        val connection=URL("https://rosit-letters.fitsync-ojt.workers.dev/$path").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.connectTimeout=4000
            connection.readTimeout=timeout
            connection.requestMethod="POST"
            connection.setRequestProperty("Authorization","Bearer $token")
            connection.setRequestProperty("Content-Type",type)
            connection.doOutput=true
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            val code=connection.responseCode
            if(account.currentUser?.uid!=uid) return null
            if(code!=200) throw CloudProblem(when(code) { 401->"signin"; 429->"wait"; 413->"long"; else->"busy" })
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } catch(_:java.io.IOException) { throw CloudProblem("offline") }
        finally { connection.disconnect() }
}
