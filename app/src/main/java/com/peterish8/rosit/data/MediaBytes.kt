package com.peterish8.rosit.data

import java.io.File
import java.io.RandomAccessFile

/** What is really inside a file. A name, a declared type or a container brand never decides it. */
enum class Inside { Photo, Sound, Moving, Unsure }

/**
 * Reads the file itself. MP4, WebM and Ogg can each hold video while being called audio,
 * so their tracks are read; anything that cannot be read is [Inside.Unsure], never assumed safe.
 */
object MediaBytes {
    fun inside(file: File): Inside = runCatching {
        RandomAccessFile(file, "r").use { f ->
            val head = ByteArray(16)
            val n = f.read(head).coerceAtLeast(0)
            fun at(offset: Int, text: String) = n >= offset + text.length && text.indices.all { head[offset + it] == text[it].code.toByte() }
            fun byte(i: Int) = head[i].toInt() and 0xff
            when {
                n >= 3 && byte(0) == 0xff && byte(1) == 0xd8 && byte(2) == 0xff -> Inside.Photo
                byte(0) == 0x89 && at(1, "PNG\r\n\u001a\n") -> Inside.Photo
                at(0, "GIF87a") || at(0, "GIF89a") || at(0, "BM") -> Inside.Photo
                at(0, "RIFF") && at(8, "WEBP") -> Inside.Photo
                at(0, "RIFF") && at(8, "WAVE") -> Inside.Sound
                at(0, "RIFF") && at(8, "AVI ") -> Inside.Moving
                at(0, "FLV") -> Inside.Moving
                n >= 4 && byte(0) == 0 && byte(1) == 0 && byte(2) == 1 && (byte(3) == 0xba || byte(3) == 0xb3) -> Inside.Moving
                at(0, "fLaC") || at(0, "ID3") || at(0, "#!AMR") -> Inside.Sound
                // MPEG audio and AAC frames. JPEG also starts 0xFF, and was answered above.
                n >= 2 && byte(0) == 0xff && (byte(1) and 0xe0) == 0xe0 -> Inside.Sound
                at(4, "ftyp") -> iso(f, String(head, 8, 4, Charsets.US_ASCII))
                n >= 4 && byte(0) == 0x1a && byte(1) == 0x45 && byte(2) == 0xdf && byte(3) == 0xa3 -> webm(f)
                at(0, "OggS") -> ogg(f)
                else -> Inside.Unsure
            }
        }
    }.getOrDefault(Inside.Unsure)

    private val PICTURE_BRANDS = setOf("heic", "heix", "heim", "heis", "hevc", "hevx", "mif1", "msf1", "avif", "avis", "miaf")

    private class Box(val type: String, val start: Long, val body: Long, val end: Long)

    /** The boxes between [from] and [until]. A size that does not fit ends the reading with an error. */
    private fun boxes(f: RandomAccessFile, from: Long, until: Long): Sequence<Box> = sequence {
        var at = from
        var seen = 0
        while (at + 8 <= until) {
            check(++seen <= 4096) { "Too many boxes" }
            f.seek(at)
            var size = f.readInt().toLong() and 0xffffffffL
            val type = ByteArray(4).also(f::readFully).toString(Charsets.ISO_8859_1)
            var body = at + 8
            if (size == 1L) { size = f.readLong(); body += 8 } else if (size == 0L) size = until - at
            check(size >= body - at && at + size <= until) { "Broken box" }
            yield(Box(type, at, body, at + size))
            at += size
        }
    }

    private fun iso(f: RandomAccessFile, brand: String): Inside {
        val kinds = handlers(f).toSet()
        return when {
            "vide" in kinds -> Inside.Moving
            "soun" in kinds -> Inside.Sound
            // An animated HEIF carries a movie box of pictures ("pict") and no video track.
            brand in PICTURE_BRANDS -> Inside.Photo
            else -> Inside.Unsure
        }
    }

    /** What each track of an MP4 says it holds: moov, trak, mdia, hdlr. */
    private fun handlers(f: RandomAccessFile): Sequence<String> =
        boxes(f, 0, f.length()).within(f, "moov").within(f, "trak").within(f, "mdia")
            .filter { it.type == "hdlr" && it.end - it.body >= 12 }
            .map { f.seek(it.body + 8); ByteArray(4).also(f::readFully).toString(Charsets.ISO_8859_1) }

    private fun Sequence<Box>.within(f: RandomAccessFile, type: String): Sequence<Box> = filter { it.type == type }.flatMap { boxes(f, it.body, it.end) }

    /** Matroska: Segment, then Tracks, then each TrackEntry's TrackType (1 video, 2 audio). */
    private fun webm(f: RandomAccessFile): Inside {
        var video = false; var sound = false
        var end = f.length()
        var seen = 0
        f.seek(0)
        while (f.filePointer < end) {
            check(++seen <= 100_000)
            val id = number(f, true)
            val size = number(f, false)
            val body = f.filePointer
            when (id) {
                0x18538067L, 0x1654AE6BL, 0xAEL -> continue // Segment, Tracks, TrackEntry: read inside.
                0x83L -> { check(size in 1..8); var kind = 0L; repeat(size.toInt()) { kind = (kind shl 8) or f.read().toLong() }
                    if (kind == 1L) video = true; if (kind == 2L) sound = true; continue }
                // Media data with no stated length (a live recording): the tracks came before it, or it is not known.
                else -> if (size < 0 || id == 0x1F43B675L && (video || sound)) break else f.seek(body + size)
            }
        }
        return if (video) Inside.Moving else if (sound) Inside.Sound else Inside.Unsure
    }

    /** A Matroska number says its own length in its first byte. All ones means that the size is not known, given back as -1. */
    private fun number(f: RandomAccessFile, keepMarker: Boolean): Long {
        val first = f.read(); check(first > 0)
        var length = 1; var mask = 0x80
        while (first and mask == 0) { mask = mask shr 1; length++ }
        var value = (if (keepMarker) first else first and (mask - 1)).toLong()
        var allOnes = !keepMarker && (first and (mask - 1)) == mask - 1
        repeat(length - 1) { val b = f.read(); check(b >= 0); if (b != 0xff) allOnes = false; value = (value shl 8) or b.toLong() }
        return if (allOnes) -1L else value
    }

    /** Every stream announces itself in the first pages of an Ogg file. */
    private fun ogg(f: RandomAccessFile): Inside {
        f.seek(0)
        val start = ByteArray(minOf(f.length(), 8192L).toInt()).also(f::readFully).toString(Charsets.ISO_8859_1)
        return when {
            "\u0080theora" in start || "OVP80" in start || "BBCD" in start -> Inside.Moving
            "\u0001vorbis" in start || "OpusHead" in start || "\u007fFLAC" in start || "Speex   " in start -> Inside.Sound
            else -> Inside.Unsure
        }
    }

    /**
     * A "motion photo" is a still with a short video stored behind it. Only the still may leave the phone.
     * Gives back [bytes] untouched when there is nothing behind the picture.
     */
    fun stillOnly(bytes: ByteArray): ByteArray = when {
        bytes.size < 16 -> bytes
        bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() -> stillJpeg(bytes)
        bytes.has(4, "ftyp") -> stillHeif(bytes)
        else -> bytes
    }

    private fun ByteArray.has(at: Int, text: String) = at >= 0 && at + text.length <= size && text.indices.all { this[at + it] == text[it].code.toByte() }
    private fun ByteArray.number(at: Int) = (0..3).fold(0L) { sum, i -> (sum shl 8) or (this[at + i].toLong() and 0xff) }

    /** JPEG: an MP4 follows the picture's end marker. */
    private fun stillJpeg(bytes: ByteArray): ByteArray {
        for (at in 4..bytes.size - 8) {
            if (!startsClip(bytes, at)) continue
            var end = at - 6
            while (end >= 2 && !(bytes[end] == 0xff.toByte() && bytes[end + 1] == 0xd9.toByte())) end--
            if (end >= 2) return bytes.copyOf(end + 2)
        }
        return bytes
    }

    // Any brand: a list of known ones would let a phone's own brand carry its clip out.
    private fun startsClip(bytes: ByteArray, at: Int) = bytes.has(at, "ftyp") && bytes.number(at - 4) in 8..256 && (at + 4..at + 7).all { bytes[it] in 0x20..0x7e }

    /** HEIF: the video is its own box, "mpvd", after the picture. */
    private fun stillHeif(bytes: ByteArray): ByteArray {
        var at = 0L
        while (at + 8 <= bytes.size) {
            var size = bytes.number(at.toInt())
            if (size == 1L && at + 16 <= bytes.size) size = bytes.number(at.toInt() + 8) shl 32 or bytes.number(at.toInt() + 12)
            if (bytes.has(at.toInt() + 4, "mpvd")) return bytes.copyOf(at.toInt())
            if (size < 8 || at + size > bytes.size) return bytes
            at += size
        }
        return bytes
    }
}
