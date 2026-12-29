package com.peterish8.rosit.v2

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.*

internal data class Candidate(
    val id: Long, val revision: String, val time: Long, val source: Long,
    val fingerprint: Long, val quality: Int, val labels: Set<String>
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
    val day: LocalDate get() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    val identity get() = "$id.$time"
    fun encode() = listOf(revision, time, source, fingerprint, quality, labels.joinToString(",")).joinToString("|")
    fun similar(other: Candidate) = java.lang.Long.bitCount(fingerprint xor other.fingerprint) <= 13
}

/** Exclusion snapshots keep only the MediaStore identity and image fingerprint, not photo labels. */
internal fun Candidate.exclusionSnapshot() = "$id~$time~$fingerprint"

internal fun excludedCandidate(snapshot: String): Candidate? = try {
    val fields = snapshot.split('~', limit = 3)
    if (fields.size != 3) null else Candidate(fields[0].toLong(), "", fields[1].toLong(), 0L, fields[2].toLong(), 0, emptySet())
} catch (_: Exception) { null }

internal fun individualFingerprintBlocks(snapshots: Set<String>, visible: List<Candidate>): Set<String> {
    val storedCounts = snapshots.mapNotNull(::excludedCandidate).groupingBy { it.fingerprint }.eachCount()
    val visibleCounts = visible.groupingBy { it.fingerprint }.eachCount()
    return storedCounts.filter { (fingerprint, count) -> count == 1 && visibleCounts[fingerprint] == 1 }
        .keys.mapTo(mutableSetOf()) { "f$it" }
}

/** Match changed metadata only when the fingerprint identifies one saved and one visible photo. */
internal fun matchingExcludedCandidate(photo: Candidate, saved: List<Candidate>, visible: List<Candidate>, busy: Boolean): Candidate? {
    return matchingExcludedCandidates(saved, visible, busy)[photo.identity]
}

/** Build exclusion matches once per scan instead of rescanning both lists for each visible photo. */
internal fun matchingExcludedCandidates(saved: List<Candidate>, visible: List<Candidate>, busy: Boolean): Map<String, Candidate> {
    val exact = saved.groupBy(Candidate::identity).mapNotNull { (identity, rows) ->
        rows.singleOrNull()?.let { identity to it }
    }.toMap()
    val savedByFingerprint = saved.groupBy(Candidate::fingerprint).mapNotNull { (fingerprint, rows) ->
        rows.singleOrNull()?.let { fingerprint to it }
    }.toMap()
    val visibleFingerprintCounts = visible.groupingBy(Candidate::fingerprint).eachCount()
    return visible.mapNotNull { photo ->
        val match = exact[photo.identity] ?: if (!busy && visibleFingerprintCounts[photo.fingerprint] == 1)
            savedByFingerprint[photo.fingerprint] else null
        match?.let { photo.identity to it }
    }.toMap()
}

internal data class PhotoAlbum(val id: Long, val name: String)

internal fun inAlbumScope(scope: String, bucketId: Long, albumName: String): Boolean = when {
    scope == "all" -> true
    scope == "camera" -> albumName.equals("Camera", true)
    scope.startsWith("bucket:") -> scope.substringAfter("bucket:").toLongOrNull() == bucketId
    else -> false
}

internal data class Proposal(val journal: Boolean, val photos: List<Candidate>) {
    val day get() = photos.first().day
    val kind get() = if (journal) "day" else "event"
    val key get() = "$kind.$day.${photos.first().identity}"
    val title get() = when {
        journal -> "A day in pictures"
        photos.count { "Food" in it.labels } >= 2 -> "At the table"
        photos.count { "Beach" in it.labels } >= 2 -> "By the sea"
        else -> when (Instant.ofEpochMilli(photos.first().time).atZone(ZoneId.systemDefault()).hour) {
            in 5..11 -> "A morning moment"
            in 12..16 -> "That afternoon"
            else -> "An evening moment"
        }
    }
    /** Dismissals follow visual fingerprints, never MediaStore row IDs that can be recycled. */
    val fingerprints get() = photos.map { "f${it.fingerprint}" }.toSet()
    fun hidden(blocks: Set<String>) = blocks.any { record ->
        val parts = record.split(':')
        if (parts.size < 3 || parts[0] != kind) return@any false
        val sameDay = parts[1] == day.toString()
        if (journal) return@any sameDay
        val old = parts[2].split(',').filter { it.startsWith('f') }.toSet()
        val current = fingerprints
        if (!sameDay) {
            // Capture dates can change without changing the photos.
            return@any old.intersect(current).size >= 2
        }
        val overlap = old.intersect(current).size
        val sharedSize = minOf(old.size, current.size)
        overlap >= maxOf(2, (sharedSize + 1) / 2)
    }
}

internal fun proposals(input: List<Candidate>, excluded: Set<String>, dismissed: Set<String>,
                       journals: Boolean, events: Boolean): List<Proposal> = buildList {
    val byDay = input.filterNot { it.identity in excluded || "f${it.fingerprint}" in excluded }
        .sortedWith(compareByDescending<Candidate> { it.time }.thenByDescending { it.id }).groupBy { it.day }
    for ((_, rows) in byDay) {
        val shots = rows.asReversed().distinctBy { it.fingerprint }
        if (journals) {
            val spaced = shots.groupBy { it.time / 10_800_000L }.values.map { group -> group.maxBy { it.quality } }
            val day = Proposal(true, spaced.take(8))
            if (!day.hidden(dismissed)) add(day)
        }
        if (!events) continue
        val set = arrayListOf<Candidate>()
        fun flush() {
            if (set.size > 1) {
                val proposal = Proposal(false, set.sortedByDescending { it.quality }.take(6).sortedBy { it.time })
                if (!proposal.hidden(dismissed)) add(proposal)
            }
            set.clear()
        }
        for (photo in shots) {
            val last = set.lastOrNull()
            if (last != null) {
                val near = photo.time - last.time <= 12 * 60_000L && photo.time - set.first().time < 45 * 60_000L
                val related = photo.similar(last) || photo.labels.intersect(last.labels).any { it !in GENERIC }
                if (last.source != photo.source || !near || !related) flush()
                else if (photo.time - last.time < 5000 && photo.similar(last)) {
                    if (photo.quality > last.quality) set[set.lastIndex] = photo
                    continue
                }
            }
            set.add(photo)
        }
        flush()
    }
}
private val GENERIC = setOf("Person", "Fun", "Sky", "Nature", "Plant", "Photography", "Smile", "Event")

internal data class SuggestionBatch(val photos: List<Candidate>, val cache: Map<String,String>, val done: Boolean)

/** Corrupt/stale preference rows are ignored and reanalysed instead of failing the page scan. */
internal fun cachedCandidate(id: Long, revision: String, time: Long, source: Long, encoded: String): Candidate? = try {
    val fields = encoded.split('|', limit = 6)
    if (fields.size != 6 || fields[0] != revision) null
    else {
        val quality = fields[4].toInt()
        if (quality !in -1..16_320) null
        else Candidate(id, revision, time, source, fields[3].toLong(), quality,
            fields[5].split(',').filter(String::isNotBlank).toSet())
    }
} catch (_: NumberFormatException) { null }

/** Only lists album buckets represented by images the current Android grant can see. */
internal suspend fun photoAlbums(context: Context, allow: () -> Boolean): List<PhotoAlbum> = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val cut = LocalDate.now().minusDays(29).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val hidden = Regex("screenshot|screen.shot|document|receipt|download|scan_|invoice", RegexOption.IGNORE_CASE)
    val found = linkedMapOf<Long, String>()
    val cursor = context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        arrayOf("datetaken", "bucket_id", "bucket_display_name", "_display_name"), "datetaken BETWEEN ? AND ?",
        arrayOf(cut.toString(), now.toString()), "datetaken DESC, _id DESC") ?: error("No gallery")
    cursor.use { c ->
        var scanned = 0
        while (c.moveToNext() && scanned++ < 12_000) {
            ensureActive()
            if (!allow()) throw CancellationException()
            val name = c.getString(2).orEmpty()
            val file = c.getString(3).orEmpty()
            if (name.isBlank() || hidden.containsMatchIn("$name/$file")) continue
            found.putIfAbsent(c.getLong(1), name)
        }
    }
    found.map { PhotoAlbum(it.key, it.value) }
        .sortedWith(compareBy<PhotoAlbum, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id })
}

/** Always reconcile visibility, including changed partial grants. Decode only changed rows in bounded batches. */
internal suspend fun scanSuggestions(context: Context, scope: String, cache: Map<String,*>, allow: () -> Boolean,
                                     publish: suspend (SuggestionBatch) -> Unit) =
    withContext(Dispatchers.IO) {
        val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val now = System.currentTimeMillis()
        val cut = LocalDate.now().minusDays(29).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val columns = mutableListOf("_id", "datetaken", "bucket_id", "bucket_display_name", "_display_name", "date_modified", "_size")
        if (Build.VERSION.SDK_INT >= 30) columns.add("generation_modified")
        val index = LinkedHashMap<String,String>()
        val result = arrayListOf<Candidate>()
        val hidden = Regex("screenshot|screen.shot|document|receipt|download|scan_|invoice", RegexOption.IGNORE_CASE)
        val pending = ArrayList<Candidate>()
        var sinceUpdate = 0
        val labeler = lazy { ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(.75f).build()) }
        var scanned = 0
        try {
            val cursor = context.contentResolver.query(all, columns.toTypedArray(), "datetaken BETWEEN ? AND ?",
                arrayOf(cut.toString(), now.toString()), "datetaken DESC, _id DESC") ?: error("No gallery")
            cursor.use { c ->
                while (c.moveToNext() && scanned++ < 12_000) {
                    ensureActive()
                    if (!allow()) throw CancellationException()
                    val album = c.getString(3).orEmpty()
                    if (hidden.containsMatchIn(album + "/" + c.getString(4).orEmpty())) continue
                    val id = c.getLong(0)
                    val time = c.getLong(1)
                    val source = c.getLong(2)
                    if (!inAlbumScope(scope, source, album)) continue
                    val revision = "1.$time.$source.${c.getLong(5)}.${c.getLong(6)}.${if (c.columnCount > 7) c.getLong(7) else 0}"
                    val cachedRaw = cache[id.toString()] as? String
                    val cached = cachedRaw?.let { cachedCandidate(id, revision, time, source, it) }
                    if (cached != null) {
                        index[id.toString()] = cached.encode()
                        if (cached.quality != -1) result.add(cached)
                        continue
                    }
                    pending.add(Candidate(id, revision, time, source, 0, 0, emptySet()))
                }
            }
            if (pending.isNotEmpty()) publish(SuggestionBatch(result.toList(), index.toMap(), false))
            for (row in pending) {
                ensureActive()
                if (!allow()) throw CancellationException()
                val (id, revision, time, source) = row
                val uri = ContentUris.withAppendedId(all, id)
                val thumb = try { thumbnail(context, uri) } catch (_: Exception) { null } ?: continue
                var hash = 0L
                var sharp = 0
                val labels = try {
                    val small = Bitmap.createScaledBitmap(thumb, 9, 8, true)
                    try {
                        for (y in 0..7) for (x in 0..7) {
                            val difference = (small.getPixel(x,y) shr 8 and 255) - (small.getPixel(x+1,y) shr 8 and 255)
                            hash = (hash shl 1) or if (difference > 0) 1L else 0L
                            sharp += kotlin.math.abs(difference)
                        }
                    } finally { if (small !== thumb) small.recycle() }
                    // ML Kit can still be reading the bitmap after the scan is cancelled.
                    withContext(NonCancellable) {
                        val ready = CompletableDeferred<Set<String>>()
                        labeler.value.process(InputImage.fromBitmap(thumb, 0)).addOnCompleteListener { task ->
                            ready.complete(if (task.isSuccessful) task.result.take(4).map { it.text }.toSet() else emptySet())
                        }
                        ready.await()
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    emptySet()
                } finally {
                    thumb.recycle()
                }
                ensureActive()
                val quality = if (sharp < 90 || labels.any { it in setOf("Text", "Document", "Receipt", "Screenshot") }) -1 else sharp
                val item = Candidate(id, revision, time, source, hash, quality, labels)
                index[id.toString()] = item.encode()
                if (quality >= 0) result.add(item)
                if (++sinceUpdate == 48) {
                    publish(SuggestionBatch(result.toList(), index.toMap(), false))
                    sinceUpdate = 0
                    delay(500)
                }
            }
        } finally { if (labeler.isInitialized()) labeler.value.close() }
        publish(SuggestionBatch(result, index, true))
    }

private fun thumbnail(context: Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 29) return resolver.loadThumbnail(uri, Size(224,224), null)
    val opts = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    opts.inJustDecodeBounds = false
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 320) opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}
