package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.data.AssetRecord
import com.peterish8.rosit.data.Inside
import com.peterish8.rosit.data.MemoryRecord

/**
 * The part of a memory that may leave the phone. Every count, limit, fingerprint, cover and upload
 * uses this one answer. Videos are never in it.
 */
internal class Shareable(
    val photos: List<AssetRecord>,
    val voices: List<AssetRecord>,
    /** Hashes of what stays because it is video, whatever it was called. */
    val videos: Set<String>,
    /** Files that could not be checked, and kinds chat does not carry. Either one stops a share. */
    val unsure: Int,
    val other: Int,
) {
    /** In the order they are uploaded: photos as arranged, then recordings. */
    val files get() = photos + voices
}

/** [inside] is what the file itself holds, or null when the file is not there. */
internal fun MemoryRecord.shareable(inside: (AssetRecord) -> Inside?): Shareable {
    val photos = mutableListOf<AssetRecord>()
    val voices = mutableListOf<AssetRecord>()
    val videos = mutableSetOf<String>()
    var unsure = 0
    var other = 0
    for (asset in assets.distinctBy { it.sha256 }) {
        val image = asset.mimeType.startsWith("image/")
        when {
            asset.mimeType.startsWith("video/") -> videos += asset.sha256
            !image && !asset.mimeType.startsWith("audio/") -> other++
            else -> when (inside(asset)) {
                Inside.Moving -> videos += asset.sha256
                Inside.Photo -> if (image) photos += asset else unsure++
                Inside.Sound -> if (image) unsure++ else voices += asset
                Inside.Unsure, null -> unsure++
            }
        }
    }
    return Shareable(photos, voices, videos, unsure, other)
}

/** Words the owner meant to keep. A title alone may be one Rosit made up, so it does not count. */
internal fun MemoryRecord.hasWords() = !body.isNullOrBlank() || !story.isNullOrBlank() || !transcript.isNullOrBlank()

/** Why a memory can not go into a chat, or null when it can. Checked before anything leaves the phone. */
internal fun shareBlock(memory: MemoryRecord, share: Shareable): String? {
    val words = memory.body.orEmpty().length + memory.story.orEmpty().length + memory.transcript.orEmpty().length
    return when {
        share.unsure > 0 -> "unverified"
        share.other > 0 -> "unsupported"
        share.files.isEmpty() && !memory.hasWords() -> if (share.videos.isEmpty()) "nothing_to_share" else "only_video"
        share.files.any { it.byteCount > SharedBackend.MAX_MEDIA_BYTES } -> "file_too_large"
        share.files.size > 32 || words > 180_000 || memory.title.orEmpty().length > 1024 -> "too_much"
        else -> null
    }
}

/**
 * What the other phone has been told. [videos] are left out, so changing only a clip changes nothing there.
 * A memory with no video gives the same key as before this existed.
 */
internal fun MemoryRecord.contentKey(videos: Set<String> = emptySet()): String {
    val content = org.json.JSONArray().put(title.orEmpty()).put(body.orEmpty()).put(story.orEmpty())
        .put(transcript.orEmpty()).put(eventDate)
    assets.forEach { if (it.sha256 !in videos) content.put(it.sha256) }
    return java.security.MessageDigest.getInstance("SHA-256").digest(content.toString().toByteArray())
        .joinToString("") { "%02x".format(it) }
}
