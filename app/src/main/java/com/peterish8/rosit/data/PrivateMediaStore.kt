package com.peterish8.rosit.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/** App-private, copy-first media storage. URI permission is never required after staging succeeds. */
class PrivateMediaStore(context: Context) {
    // Canonical, because Android's filesDir is a symlink and stored paths are relative to this root.
    private val root = File(context.filesDir, "rosit-media").apply { mkdirs() }.canonicalFile
    private val staging = File(root, "staging").apply { mkdirs() }
    private val media = File(root, "originals").apply { mkdirs() }
    private val books = File(root, "books")

    suspend fun stage(resolver: ContentResolver, uri: Uri, declaredMime: String? = null, maxBytes: Long = DEFAULT_MAX_BYTES): StagedMedia = withContext(Dispatchers.IO) {
        val trusted = if (uri.scheme == ContentResolver.SCHEME_FILE) declaredMime?.substringBefore(';')?.lowercase() else null
        copyIn(resolver, uri, maxBytes) { target, provider ->
            val sniffed = sniffMime(target) ?: provider ?: trusted ?: "application/octet-stream"
            // A video is never filed as sound or as a picture, whatever its container calls itself.
            val mime = if (MediaBytes.inside(target) == Inside.Moving) videoMime(target, provider) else sniffed
            require(mime.startsWith("image/") || mime.startsWith("audio/")) { "Unsupported media type" }
            mime
        }
    }

    /**
     * A clip the owner picked. It is copied once, in small pieces, and kept only if it really holds a video
     * this phone can read. Nothing is transcoded or cut short.
     */
    suspend fun stageVideo(resolver: ContentResolver, uri: Uri, facts: (File) -> VideoFacts? = ::videoFacts, maxBytes: Long = DEFAULT_MAX_BYTES): StagedMedia = withContext(Dispatchers.IO) {
        copyIn(resolver, uri, maxBytes) { target, provider ->
            require(MediaBytes.inside(target) == Inside.Moving) { "Unsupported video" }
            require(facts(target) != null) { "Unplayable video" }
            videoMime(target, provider)
        }
    }

    /** Sets a kept file aside, so taking it out of a memory can be undone. */
    internal suspend fun stageKept(file: File, mimeType: String, sha256: String): StagedMedia = withContext(Dispatchers.IO) {
        val id = newId()
        publishCopy(file, stagedFile(id))
        StagedMedia(id, mimeType, file.length(), sha256)
    }

    private fun copyIn(resolver: ContentResolver, uri: Uri, maxBytes: Long, accept: (File, String?) -> String): StagedMedia {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT || uri.scheme == ContentResolver.SCHEME_FILE) { "Only local content and file URIs are supported" }
        val providerMime = resolver.getType(uri)?.substringBefore(';')?.lowercase()
        val id = newId()
        val target = File(staging, "$id.part")
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        try {
            val input = if (uri.scheme == ContentResolver.SCHEME_FILE) FileInputStream(File(uri.path ?: error("Missing local path"))) else resolver.openInputStream(uri)
                ?: error("The selected item is no longer available")
            input.use { source -> FileOutputStream(target).use { sink ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = source.read(buffer)
                    if (n < 0) break
                    count += n
                    require(count <= maxBytes) { "Media exceeds the allowed size" }
                    digest.update(buffer, 0, n); sink.write(buffer, 0, n)
                }
                sink.fd.sync()
            } }
            require(count > 0) { "The selected item is empty" }
            return StagedMedia(id, accept(target, providerMime), count, digest.digest().toHex())
        } catch (e: Exception) { target.discard(); throw e }
    }

    /** Stills made from clips. See [poster]. */
    val posters: File get() = File(root, "posters")

    suspend fun promote(item: StagedMedia): File = promote(item, media)
    suspend fun promoteBook(item: StagedMedia): File = promote(item, books)
    private suspend fun promote(item: StagedMedia, folder: File): File = withContext(Dispatchers.IO) {
        val source = File(staging, "${item.stagingId}.part")
        val destination = File(folder, "${item.sha256}.${extension(item.mimeType)}")
        if (destination.exists()) {
            require(destination.length() == item.byteCount && sha256(destination) == item.sha256) { "Existing media file is corrupt" }
        } else {
            require(source.isFile && source.length() == item.byteCount && sha256(source) == item.sha256) { "Staged media is missing or corrupt" }
            publishCopy(source, destination)
        }
        destination
    }

    fun file(relativePath: String): File {
        val file = File(root, relativePath).canonicalFile
        require(file.path.startsWith(root.canonicalPath + File.separator)) { "Invalid media path" }
        return file
    }

    fun relativePath(file: File): String = root.toPath().relativize(file.canonicalFile.toPath()).toString().replace('\\', '/')
    fun discardStage(id: String) { File(staging, "$id.part").discard() }
    fun stagedFile(id: String): File = File(staging, "$id.part")
    internal fun restoreStage(id: String, source: File) {
        require(id.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid staging identifier" }
        publishCopy(source, stagedFile(id))
    }

    /** Publishes a complete file while leaving its source available to the caller. */
    internal fun publishCopy(source: File, destination: File) {
        val directory = checkNotNull(destination.parentFile)
        directory.mkdirs()
        val temporary = File(directory, ".${newId()}.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            check(temporary.length() == source.length()) { "Media copy is incomplete" }
            check(temporary.renameTo(destination)) { "Could not finalize media file" }
        } finally {
            temporary.discard()
        }
    }

    suspend fun reconcile(referencedPaths: Set<String>, retainedStageIds: Set<String>): Unit = withContext(Dispatchers.IO) {
        media.listFiles()?.filter { it.isFile && relativePath(it) !in referencedPaths }?.forEach { it.discard() }
        val kept = referencedPaths.mapTo(HashSet()) { File(it).nameWithoutExtension }
        posters.listFiles()?.filter { it.isFile && it.nameWithoutExtension !in kept }?.forEach { it.discard() }
        val staleBefore = System.currentTimeMillis() - STALE_STAGE_GRACE_MS
        staging.listFiles()?.filter { f -> f.isFile && f.nameWithoutExtension !in retainedStageIds && f.lastModified() < staleBefore }?.forEach { it.discard() }
    }

    fun tidyBooks(referencedPaths: Set<String>) {
        val before = System.currentTimeMillis() - STALE_STAGE_GRACE_MS
        books.listFiles()?.filter { it.isFile && it.lastModified() < before && relativePath(it) !in referencedPaths }?.forEach { it.discard() }
    }

    private fun extension(mime: String): String = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    companion object {
        internal val mediaWriteLock = Mutex()
        const val DEFAULT_MAX_BYTES = 100L * 1024 * 1024
        private const val STALE_STAGE_GRACE_MS = 24L * 60 * 60 * 1000
        internal fun sha256(file: File): String = FileInputStream(file).use { input ->
            val digest = MessageDigest.getInstance("SHA-256"); val bytes = ByteArray(64 * 1024)
            while (true) { val n = input.read(bytes); if (n < 0) break; digest.update(bytes, 0, n) }; digest.digest().toHex()
        }
        internal fun sniffMime(file: File): String? {
            val b = ByteArray(16)
            val n = FileInputStream(file).use { it.read(b) }
            fun ascii(offset: Int, value: String) = n >= offset + value.length && value.indices.all { b[offset + it].toInt().toChar() == value[it] }
            if (n >= 8 && b.take(8).map { it.toInt() and 0xff } == listOf(137, 80, 78, 71, 13, 10, 26, 10)) return "image/png"
            if (n >= 3 && b[0] == 0xff.toByte() && b[1] == 0xd8.toByte() && b[2] == 0xff.toByte()) return "image/jpeg"
            if (ascii(0, "GIF87a") || ascii(0, "GIF89a")) return "image/gif"
            if (ascii(0, "RIFF") && ascii(8, "WEBP")) return "image/webp"
            if (ascii(0, "RIFF") && ascii(8, "WAVE")) return "audio/wav"
            if (ascii(0, "OggS")) return "audio/ogg"
            if (ascii(0, "fLaC")) return "audio/flac"
            if (ascii(0, "ID3") || (n >= 2 && (b[0].toInt() and 0xff) == 0xff && (b[1].toInt() and 0xe0) == 0xe0)) return "audio/mpeg"
            if (ascii(4, "ftyp") && n >= 12) {
                val brand = String(b, 8, 4, Charsets.US_ASCII)
                if (brand.startsWith("hei") || brand == "mif1" || brand == "avif") return "image/heif"
                if (brand == "M4A " || brand == "isom" || brand == "mp42") return "audio/mp4"
            }
            return null
        }
        internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
