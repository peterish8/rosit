package com.peterish8.rosit.data

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Width and height as the clip is shown, after its own rotation. */
data class VideoFacts(val width: Int, val height: Int, val millis: Long)

/** Null when this phone cannot read the clip as a video. */
fun videoFacts(file: File): VideoFacts? = retrieve(file) { r ->
    fun number(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
    val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
    val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
    val millis = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
    val turned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt() % 180 != 0
    if (width <= 0 || height <= 0 || millis <= 0) null else VideoFacts(if (turned) height else width, if (turned) width else height, millis)
}

private fun <T> retrieve(file: File, read: (MediaMetadataRetriever) -> T?): T? = runCatching {
    val retriever = MediaMetadataRetriever()
    try { retriever.setDataSource(file.path); read(retriever) } finally { retriever.release() }
}.getOrNull()

/** The type a stored clip is filed under, from its container. */
internal fun videoMime(file: File, provider: String?): String {
    provider?.takeIf { it.startsWith("video/") }?.let { return it }
    val head = ByteArray(12).also { b -> file.inputStream().use { it.read(b) } }
    return when {
        head[0] == 0x1a.toByte() && head[1] == 0x45.toByte() -> "video/webm"
        String(head, 8, 4, Charsets.US_ASCII).startsWith("3g") -> "video/3gpp"
        String(head, 8, 4, Charsets.US_ASCII) == "qt  " -> "video/quicktime"
        else -> "video/mp4"
    }
}

private val lengths = ConcurrentHashMap<String, Long>()

/** How long the clip with this hash runs; a file never changes under its hash, so it is asked once. */
internal fun clipLength(sha: String, file: File): Long = lengths[sha] ?: (videoFacts(file)?.millis ?: 0L).also { if (it > 0) lengths[sha] = it }

/**
 * One still of a clip, for the places that show a memory by its picture. It stays in private storage,
 * is never shared or backed up, and is made again from the clip whenever it is missing.
 */
internal fun poster(folder: File, sha: String, clip: File): File? {
    val target = File(folder, "$sha.jpg")
    if (target.isFile) return target
    if (!clip.isFile) return null
    // Asked for at the size it is kept at: a full frame of a large clip can be more than the app may hold.
    val frame = retrieve(clip) {
        if (Build.VERSION.SDK_INT >= 27) it.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 960, 960)
        else it.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } ?: return null
    val scale = minOf(1f, 960f / maxOf(frame.width, frame.height))
    val small = if (scale == 1f) frame else Bitmap.createScaledBitmap(frame, maxOf(1, (frame.width * scale).toInt()), maxOf(1, (frame.height * scale).toInt()), true)
    return runCatching {
        folder.mkdirs()
        val part = File(folder, "$sha.part")
        part.outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
        check(part.renameTo(target))
        target
    }.getOrNull()
}

/** "0:07", "12:30", "1:02:03". */
fun clipTime(millis: Long): String {
    val s = (millis / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
